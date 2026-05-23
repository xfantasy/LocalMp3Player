package com.xi.mp3player

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import com.xi.mp3player.ui.AppViewModel
import com.xi.mp3player.ui.PlayerApp
import com.xi.mp3player.ui.theme.MP3PlayerTheme

class MainActivity : ComponentActivity() {
    private val viewModel: AppViewModel by viewModels {
        AppViewModel.factory(applicationContext)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MP3PlayerTheme {
                PlayerApp(viewModel)
            }
        }
    }
}
