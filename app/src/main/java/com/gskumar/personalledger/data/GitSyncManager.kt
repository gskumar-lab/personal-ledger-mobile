package com.gskumar.personalledger.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.eclipse.jgit.api.Git
import org.eclipse.jgit.api.MergeCommand
import org.eclipse.jgit.api.MergeResult
import org.eclipse.jgit.api.ResetCommand
import org.eclipse.jgit.dircache.DirCache
import org.eclipse.jgit.lib.Constants
import org.eclipse.jgit.lib.ObjectId
import org.eclipse.jgit.lib.PersonIdent
import org.eclipse.jgit.lib.Repository
import org.eclipse.jgit.revwalk.RevWalk
import org.eclipse.jgit.transport.CredentialsProvider
import org.eclipse.jgit.transport.URIish
import org.eclipse.jgit.transport.UsernamePasswordCredentialsProvider
import org.eclipse.jgit.treewalk.TreeWalk
import java.io.File
import java.nio.charset.StandardCharsets
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

enum class ConflictChoice {
    KEEP_LOCAL,
    KEEP_REMOTE,
    ABORT
}

data class GitSyncState(
    val syncing: Boolean = false,
    val hasRemote: Boolean = false,
    val remoteUrl: String = "",
    val branch: String = "main",
    val statusText: String = "",
    val logText: String = "",
    val conflict: Boolean = false,
    val syncError: Boolean = false
)

data class GitCredentials(
    val username: String = "",
    val token: String = "",
    val commitName: String = "Personal Ledger",
    val commitEmail: String = "ledger@localhost"
)

class GitSyncManager(private val repositoryDir: File) {

    private val _state = MutableStateFlow(GitSyncState())
    val state: StateFlow<GitSyncState> = _state.asStateFlow()

    suspend fun refresh() = withContext(Dispatchers.IO) {
        runCatching {
            openOrNull()?.use { git ->
                val remote = git.repository.config.getString("remote", "origin", "url").orEmpty()
                val branch = git.repository.branch?.takeIf { it.isNotEmpty() } ?: "main"
                _state.value = _state.value.copy(
                    hasRemote = remote.isNotEmpty(),
                    remoteUrl = remote,
                    branch = branch
                )
            }
        }
    }

    suspend fun addRemote(url: String): Result<Unit> = withContext(Dispatchers.IO) {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) {
            updateStatus("Enter a remote URL first.")
            return@withContext Result.failure(IllegalArgumentException("Enter a remote URL first."))
        }
        runCatching {
            ensureRepoInitialized(GitCredentials())
            Git.open(repositoryDir).use { git ->
                val config = git.repository.config
                config.setString("remote", "origin", "url", trimmed)
                config.setString("remote", "origin", "fetch", "+refs/heads/*:refs/remotes/origin/*")
                config.save()
            }
            refresh()
            val msg = "Remote set to $trimmed."
            appendLog(msg)
            updateStatus(msg)
        }.onFailure { err ->
            val msg = "Could not set the remote: ${err.message}"
            updateStatus(msg)
            appendLog(msg)
        }
    }

    suspend fun removeRemote(): Result<Unit> = withContext(Dispatchers.IO) {
        val cur = _state.value
        if (!cur.hasRemote) {
            updateStatus("No remote repository configured.")
            return@withContext Result.failure(IllegalStateException("No remote repository configured."))
        }
        if (cur.syncing) {
            updateStatus("Wait for the current sync to finish.")
            return@withContext Result.failure(IllegalStateException("Sync in progress."))
        }
        if (cur.conflict) {
            updateStatus("Resolve the conflict before removing the remote.")
            return@withContext Result.failure(IllegalStateException("Conflict pending."))
        }
        runCatching {
            Git.open(repositoryDir).use { git ->
                val config = git.repository.config
                config.unsetSection("remote", "origin")
                config.save()
            }
            refresh()
            val msg = "Remote removed. Auto sync is paused."
            updateStatus(msg)
            appendLog(msg)
        }
    }

    suspend fun sync(
        commitMessage: String = "",
        remoteUrlOverride: String = "",
        credentials: GitCredentials = GitCredentials(),
        onDataReloaded: () -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        if (_state.value.syncing) {
            return@withContext Result.failure(IllegalStateException("A sync is already running."))
        }

        _state.value = _state.value.copy(
            syncing = true,
            conflict = false,
            syncError = false,
            logText = "Starting sync…",
            statusText = "Preparing repository…"
        )

        try {
            ensureRepoInitialized(credentials)
            val trimmedOverride = remoteUrlOverride.trim()
            if (trimmedOverride.isNotEmpty() && trimmedOverride != _state.value.remoteUrl) {
                appendLog("Using remote $trimmedOverride")
                Git.open(repositoryDir).use { git ->
                    val cfg = git.repository.config
                    cfg.setString("remote", "origin", "url", trimmedOverride)
                    cfg.setString("remote", "origin", "fetch", "+refs/heads/*:refs/remotes/origin/*")
                    cfg.save()
                }
            }
            refresh()

            val remoteUrl = _state.value.remoteUrl
            if (remoteUrl.isEmpty()) {
                return@withContext finishSync(false, "No remote repository configured.")
            }

            val branch = _state.value.branch.ifEmpty { "main" }
            val credsProvider = buildCredentialsProvider(credentials)
            val ident = PersonIdent(credentials.commitName, credentials.commitEmail)

            Git.open(repositoryDir).use { git ->
                // 1. Commit local changes to data.json if any
                updateStatus("Committing local changes…")
                val status = git.status().addPath("data.json").call()
                if (!status.isClean) {
                    git.add().addFilepattern("data.json").call()
                    val msg = commitMessage.trim().ifEmpty { autoCommitMessage() }
                    git.commit().setMessage(msg).setAuthor(ident).setCommitter(ident).call()
                    appendLog("Committed local changes.")
                } else {
                    appendLog("No local changes to commit.")
                }

                // 2. Pull (fetch + merge)
                updateStatus("Pulling from $branch…")
                val pullResult = runCatching {
                    git.pull()
                        .setRemote("origin")
                        .setRemoteBranchName(branch)
                        .setRebase(false)
                        .setFastForward(MergeCommand.FastForwardMode.FF)
                        .apply { if (credsProvider != null) setCredentialsProvider(credsProvider) }
                        .call()
                }

                if (pullResult.isSuccess) {
                    val res = pullResult.getOrThrow()
                    val mergeStatus = res.mergeResult?.mergeStatus
                    if (mergeStatus == MergeResult.MergeStatus.CONFLICTING) {
                        appendLog("Conflict detected in data.json; attempting smart 3-way merge…")
                        val merged = trySmartMergeConflict(git, ident)
                        if (merged) {
                            appendLog("Smart 3-way merge resolved concurrent edits in data.json.")
                            onDataReloaded()
                        } else {
                            _state.value = _state.value.copy(
                                syncing = false,
                                conflict = true,
                                syncError = true,
                                statusText = "Merge conflict in data.json. Choose which side to keep."
                            )
                            appendLog("A merge conflict needs a decision.")
                            return@withContext Result.failure(IllegalStateException("Merge conflict in data.json."))
                        }
                    } else if (mergeStatus != null && mergeStatus != MergeResult.MergeStatus.ALREADY_UP_TO_DATE) {
                        appendLog("Pulled remote changes ($mergeStatus).")
                        onDataReloaded()
                    }
                } else {
                    val errMsg = pullResult.exceptionOrNull()?.message.orEmpty()
                    appendLog("Pull note: $errMsg; trying to push anyway.")
                }

                // 3. Push
                updateStatus("Pushing to $branch…")
                val pushResults = git.push()
                    .setRemote("origin")
                    .add(branch)
                    .apply { if (credsProvider != null) setCredentialsProvider(credsProvider) }
                    .call()

                val pushFailure = pushResults
                    .flatMap { it.remoteUpdates }
                    .firstOrNull { update ->
                        update.status != org.eclipse.jgit.transport.RemoteRefUpdate.Status.OK &&
                            update.status != org.eclipse.jgit.transport.RemoteRefUpdate.Status.UP_TO_DATE
                    }

                if (pushFailure != null) {
                    val msg = "Push failed: ${pushFailure.status} ${pushFailure.message.orEmpty()}".trim()
                    return@withContext finishSync(false, msg)
                }

                return@withContext finishSync(true, "Sync complete.")
            }
        } catch (e: Exception) {
            return@withContext finishSync(false, e.message ?: "Sync failed.")
        }
    }

    suspend fun resolveConflict(
        choice: ConflictChoice,
        credentials: GitCredentials = GitCredentials(),
        onDataReloaded: () -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        if (!_state.value.conflict) {
            return@withContext Result.failure(IllegalStateException("There is no conflict to resolve."))
        }
        _state.value = _state.value.copy(conflict = false, syncing = true)

        try {
            val ident = PersonIdent(credentials.commitName, credentials.commitEmail)
            val credsProvider = buildCredentialsProvider(credentials)
            val branch = _state.value.branch.ifEmpty { "main" }

            Git.open(repositoryDir).use { git ->
                if (choice == ConflictChoice.ABORT) {
                    git.reset().setMode(ResetCommand.ResetType.HARD).setRef(Constants.HEAD).call()
                    git.repository.writeMergeCommitMsg(null)
                    git.repository.writeMergeHeads(null)
                    onDataReloaded()
                    return@withContext finishSync(false, "Sync aborted. Data is safe but out of sync.")
                }

                updateStatus("Resolving conflict…")
                val stage = if (choice == ConflictChoice.KEEP_REMOTE) 3 else 2
                val stageText = readStageText(git.repository, "data.json", stage)
                    ?: return@withContext finishSync(false, "Could not read chosen side from conflict stages.")

                File(repositoryDir, "data.json").writeText(stageText, StandardCharsets.UTF_8)
                git.add().addFilepattern("data.json").call()
                val msg = if (choice == ConflictChoice.KEEP_REMOTE) {
                    "Conflict resolved: kept remote data"
                } else {
                    "Conflict resolved: kept local data"
                }
                git.commit().setMessage(msg).setAuthor(ident).setCommitter(ident).call()
                onDataReloaded()

                updateStatus("Pushing to $branch…")
                git.push()
                    .setRemote("origin")
                    .add(branch)
                    .apply { if (credsProvider != null) setCredentialsProvider(credsProvider) }
                    .call()

                return@withContext finishSync(true, "Sync complete.")
            }
        } catch (e: Exception) {
            return@withContext finishSync(false, e.message ?: "Could not resolve conflict.")
        }
    }

    suspend fun useRemoteData(
        credentials: GitCredentials = GitCredentials(),
        onDataReloaded: () -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        val cur = _state.value
        if (!cur.hasRemote) {
            return@withContext Result.failure(IllegalStateException("No remote repository configured."))
        }
        if (cur.syncing) {
            return@withContext Result.failure(IllegalStateException("Wait for the current sync to finish."))
        }
        if (cur.conflict) {
            return@withContext Result.failure(IllegalStateException("Resolve the conflict before adopting remote data."))
        }

        val dataFile = File(repositoryDir, "data.json")
        if (dataFile.exists()) {
            val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS"))
            val backup = File(repositoryDir, "data.json.local-$stamp")
            runCatching { dataFile.copyTo(backup, overwrite = true) }
                .onFailure {
                    return@withContext Result.failure(IllegalStateException("Could not back up the local data file."))
                }
        }

        _state.value = _state.value.copy(
            syncing = true,
            syncError = false,
            statusText = "Checking remote branch…"
        )
        appendLog("Fetching remote data…")

        try {
            val credsProvider = buildCredentialsProvider(credentials)
            Git.open(repositoryDir).use { git ->
                val refs = git.lsRemote()
                    .setRemote("origin")
                    .apply { if (credsProvider != null) setCredentialsProvider(credsProvider) }
                    .callAsMap()

                val headRef = refs[Constants.HEAD]
                val targetBranch = headRef?.target?.name?.removePrefix("refs/heads/")
                    ?.takeIf { it.isNotEmpty() }
                    ?: cur.branch.ifEmpty { "main" }

                updateStatus("Fetching $targetBranch…")
                git.fetch()
                    .setRemote("origin")
                    .setRefSpecs("+refs/heads/$targetBranch:refs/remotes/origin/$targetBranch")
                    .apply { if (credsProvider != null) setCredentialsProvider(credsProvider) }
                    .call()

                val remoteId: ObjectId = git.repository.resolve("refs/remotes/origin/$targetBranch")
                    ?: return@withContext finishSync(false, "Could not find remote branch $targetBranch.")

                val hasDataJson = RevWalk(git.repository).use { rw ->
                    val commit = rw.parseCommit(remoteId)
                    TreeWalk.forPath(git.repository, "data.json", commit.tree) != null
                }
                if (!hasDataJson) {
                    return@withContext finishSync(false, "The remote branch has no data.json.")
                }

                git.reset().setMode(ResetCommand.ResetType.HARD).call()
                git.checkout()
                    .setCreateBranch(true)
                    .setName(targetBranch)
                    .setStartPoint(remoteId.name)
                    .setForceRefUpdate(true)
                    .call()

                onDataReloaded()
                refresh()
                return@withContext finishSync(
                    true,
                    "Remote data adopted from $targetBranch. A local backup was kept."
                )
            }
        } catch (e: Exception) {
            return@withContext finishSync(false, "Could not adopt remote data: ${e.message}")
        }
    }

    private fun trySmartMergeConflict(git: Git, ident: PersonIdent): Boolean {
        val repo = git.repository
        val baseRaw = readStageText(repo, "data.json", 1) ?: return false
        val oursRaw = readStageText(repo, "data.json", 2) ?: return false
        val theirsRaw = readStageText(repo, "data.json", 3) ?: return false

        val mergedRaw = LedgerMerge.mergeRawDocuments(baseRaw, oursRaw, theirsRaw).getOrNull()
            ?: return false

        File(repositoryDir, "data.json").writeText(mergedRaw, StandardCharsets.UTF_8)
        git.add().addFilepattern("data.json").call()
        git.commit()
            .setMessage("Auto-merged remote and local ledger changes")
            .setAuthor(ident)
            .setCommitter(ident)
            .call()
        return true
    }

    private fun readStageText(repo: Repository, path: String, stage: Int): String? {
        val dc = DirCache.read(repo)
        val entry = (0 until dc.entryCount)
            .map { dc.getEntry(it) }
            .firstOrNull { it.pathString == path && it.stage == stage }
            ?: return null
        val loader = repo.open(entry.objectId)
        return String(loader.bytes, StandardCharsets.UTF_8)
    }

    private fun ensureRepoInitialized(credentials: GitCredentials) {
        if (!repositoryDir.exists()) repositoryDir.mkdirs()
        val gitDir = File(repositoryDir, ".git")
        if (!gitDir.exists()) {
            Git.init().setDirectory(repositoryDir).setInitialBranch("main").call().close()
        }
        Git.open(repositoryDir).use { git ->
            if (git.repository.resolve(Constants.HEAD) == null) {
                val dataFile = File(repositoryDir, "data.json")
                if (dataFile.exists()) {
                    git.add().addFilepattern("data.json").call()
                    val ident = PersonIdent(credentials.commitName, credentials.commitEmail)
                    git.commit()
                        .setMessage("Initial commit")
                        .setAuthor(ident)
                        .setCommitter(ident)
                        .call()
                }
            }
        }
    }

    private fun openOrNull(): Git? {
        val gitDir = File(repositoryDir, ".git")
        if (!gitDir.exists()) return null
        return runCatching { Git.open(repositoryDir) }.getOrNull()
    }

    private fun buildCredentialsProvider(credentials: GitCredentials): CredentialsProvider? {
        if (credentials.token.isEmpty()) return null
        val user = credentials.username.ifEmpty { "git" }
        return UsernamePasswordCredentialsProvider(user, credentials.token)
    }

    private fun autoCommitMessage(): String =
        "Autosync: ${LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))}"

    private fun updateStatus(text: String) {
        _state.value = _state.value.copy(statusText = text)
    }

    private fun appendLog(line: String) {
        if (line.isBlank()) return
        val existing = _state.value.logText
        val next = if (existing.isEmpty()) line else "$existing\n$line"
        _state.value = _state.value.copy(logText = next)
    }

    private fun finishSync(ok: Boolean, message: String): Result<String> {
        val existing = _state.value.logText
        val nextLog = if (existing.isEmpty()) message else "$existing\n$message"
        _state.value = _state.value.copy(
            syncing = false,
            conflict = false,
            syncError = !ok,
            statusText = message,
            logText = nextLog
        )
        return if (ok) Result.success(message) else Result.failure(IllegalStateException(message))
    }
}
