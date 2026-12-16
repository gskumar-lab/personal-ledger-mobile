package com.gskumar.personalledger

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gskumar.personalledger.notifications.LedgerNotifier
import com.gskumar.personalledger.ui.AppLockScreen
import com.gskumar.personalledger.ui.LedgerViewModel
import com.gskumar.personalledger.ui.MainScreen
import com.gskumar.personalledger.ui.NotificationLaunchTarget
import com.gskumar.personalledger.ui.theme.PersonalLedgerTheme

class MainActivity : ComponentActivity() {
    private var launchTarget by mutableStateOf<NotificationLaunchTarget?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntent(intent)
        setContent {
            val vm: LedgerViewModel = viewModel()
            val state by vm.uiState.collectAsState()
            PersonalLedgerTheme(textSizePercent = state.textSizePercent) {
                if (state.isAppLocked) {
                    AppLockScreen(
                        lockType = state.appLockType,
                        onVerify = { secret -> vm.verifyAppLockSecret(secret) }
                    )
                } else {
                    MainScreen(
                        viewModel = vm,
                        launchTarget = launchTarget,
                        onLaunchTargetConsumed = { launchTarget = null }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        val accountId = intent.getStringExtra(LedgerNotifier.EXTRA_ACCOUNT_ID)
        launchTarget = when {
            !accountId.isNullOrEmpty() -> NotificationLaunchTarget.AccountPassbook(accountId)
            intent.getBooleanExtra(LedgerNotifier.EXTRA_OPEN_SYNC, false) -> NotificationLaunchTarget.Sync
            intent.getBooleanExtra(LedgerNotifier.EXTRA_OPEN_REMINDERS, false) -> NotificationLaunchTarget.Reminders
            else -> null
        }
    }
}
