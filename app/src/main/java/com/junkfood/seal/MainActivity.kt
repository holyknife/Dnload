package com.junkfood.seal

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.junkfood.seal.App.Companion.context
import com.junkfood.seal.ui.common.SettingsProvider
import com.junkfood.seal.ui.dnload.DnloadRootScreen
import com.junkfood.seal.ui.dnload.DnloadViewModel
import com.junkfood.seal.ui.theme.SealTheme
import com.junkfood.seal.util.PreferenceUtil
import com.junkfood.seal.util.setLanguage
import kotlinx.coroutines.runBlocking
import org.koin.androidx.viewmodel.ext.android.viewModel
import org.koin.compose.KoinContext

class MainActivity : AppCompatActivity() {
    private val dnloadViewModel: DnloadViewModel by viewModel()

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT < 33) {
            runBlocking { setLanguage(PreferenceUtil.getLocaleFromPreference()) }
        }
        enableEdgeToEdge()

        context = this.baseContext
        if (savedInstanceState == null) {
            handleIncomingShareIntent(intent)
        }

        setContent {
            KoinContext {
                val windowSizeClass = calculateWindowSizeClass(this)
                val uiState by dnloadViewModel.uiState.collectAsStateWithLifecycle()
                val systemDark = isSystemInDarkTheme()
                val isDark =
                    when (uiState.themeMode) {
                        2 -> true
                        1 -> false
                        else -> systemDark
                    }
                SettingsProvider(windowWidthSizeClass = windowSizeClass.widthSizeClass) {
                    SealTheme(
                        darkTheme = isDark,
                        isHighContrastModeEnabled = true,
                    ) {
                        DnloadRootScreen(viewModel = dnloadViewModel)
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        dnloadViewModel.refreshFolderStatus()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingShareIntent(intent)
    }

    private fun handleIncomingShareIntent(intent: Intent?) {
        if (intent == null) return
        val sharedText =
            when (intent.action) {
                Intent.ACTION_VIEW -> intent.dataString
                Intent.ACTION_SEND -> {
                    intent.getStringExtra(Intent.EXTRA_TEXT).also {
                        intent.removeExtra(Intent.EXTRA_TEXT)
                    }
                }
                else -> null
            }
        if (!sharedText.isNullOrBlank()) {
            // Populate link field without auto-fetching or auto-downloading
            dnloadViewModel.onSharedInput(sharedText)
        }
    }
}
