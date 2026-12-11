package com.gskumar.personalledger

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gskumar.personalledger.ui.LedgerViewModel
import com.gskumar.personalledger.ui.MainScreen
import com.gskumar.personalledger.ui.theme.PersonalLedgerTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: LedgerViewModel = viewModel()
            val state by vm.uiState.collectAsState()
            PersonalLedgerTheme(textSizePercent = state.textSizePercent) {
                MainScreen(viewModel = vm)
            }
        }
    }
}
