package com.godrill.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.godrill.app.core.datastore.AppSettings
import com.godrill.app.core.datastore.SettingsDataSource
import com.godrill.app.core.designsystem.GoDrillAppTheme
import com.godrill.app.navigation.GoDrillApp
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var settingsDataSource: SettingsDataSource

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settings by settingsDataSource.settingsFlow.collectAsStateWithLifecycle(initialValue = AppSettings())
            GoDrillAppTheme(
                themeMode = settings.themeModeEnum,
                dynamicColor = settings.dynamicColor,
                fontScale = settings.fontScaleEnum,
            ) {
                GoDrillApp()
            }
        }
    }
}
