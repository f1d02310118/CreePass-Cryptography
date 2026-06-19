package com.razyntha.creepass

import android.content.BroadcastReceiver
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import com.razyntha.creepass.ui.navigation.CreePassApp
import com.razyntha.creepass.ui.theme.CreePassTheme

class MainActivity : ComponentActivity() {
    private lateinit var viewModel: AppViewModel

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) viewModel.onScreenOff()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge()
        viewModel = ViewModelProvider(
            this,
            AppViewModel.Factory(application)
        )[AppViewModel::class.java]

        ContextCompat.registerReceiver(
            this,
            screenReceiver,
            IntentFilter(Intent.ACTION_SCREEN_OFF),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        setContent {
            CreePassTheme {
                CreePassApp(viewModel)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.onForeground()
    }

    override fun onStop() {
        if (!isChangingConfigurations) viewModel.onBackground()
        super.onStop()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) viewModel.onBackground()
    }

    override fun onDestroy() {
        if (isFinishing) viewModel.lockNow()
        runCatching { unregisterReceiver(screenReceiver) }
        super.onDestroy()
    }
}
