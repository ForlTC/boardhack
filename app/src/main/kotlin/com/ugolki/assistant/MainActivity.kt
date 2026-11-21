package com.ugolki.assistant

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ugolki.assistant.ui.GameScreen
import com.ugolki.assistant.ui.GameViewModel
import com.ugolki.assistant.ui.theme.UgolkiTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // За физической доской экран не должен гаснуть во время партии.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        setContent {
            UgolkiTheme {
                val viewModel: GameViewModel = viewModel()
                val state by viewModel.state.collectAsState()

                GameScreen(
                    state = state,
                    onSquareTap = viewModel::onSquareTap,
                    onInputChange = viewModel::onInputChange,
                    onSubmitInput = viewModel::onSubmitInput,
                    onUndo = viewModel::onUndo,
                    onNewGame = viewModel::onNewGame,
                )
            }
        }
    }
}
