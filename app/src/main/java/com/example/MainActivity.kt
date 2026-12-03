package com.example

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.KhatabaRepository
import com.example.notifications.KhatabaNotificationManager
import com.example.ui.KhatabaNativeApp
import com.example.ui.KhatabaViewModel

class MainActivity : ComponentActivity() {
    private lateinit var khatabaViewModel: KhatabaViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        KhatabaRepository.ensureDefaultFirebaseApp(this)
        super.onCreate(savedInstanceState)
        applyModernEdgeToEdge(isDarkMode = true)
        khatabaViewModel = ViewModelProvider(this)[KhatabaViewModel::class.java]
        handleNotificationIntent(intent)
        setContent {
            val isDarkMode by khatabaViewModel.isDarkMode.collectAsStateWithLifecycle()
            LaunchedEffect(isDarkMode) {
                applyModernEdgeToEdge(isDarkMode = isDarkMode)
            }
            MaterialTheme {
                KhatabaNativeApp(viewModel = khatabaViewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (::khatabaViewModel.isInitialized) {
            handleNotificationIntent(intent)
        }
    }

    private fun handleNotificationIntent(targetIntent: Intent?) {
        val type = targetIntent?.getStringExtra(KhatabaNotificationManager.EXTRA_NOTIFICATION_TYPE)
            ?.trim()
            .orEmpty()
        if (type.isBlank()) return
        val conversationId = targetIntent?.getStringExtra(KhatabaNotificationManager.EXTRA_CONVERSATION_ID)
            ?.trim()
            .orEmpty()
        khatabaViewModel.handleNotificationTap(
            notificationType = type,
            conversationId = conversationId.ifBlank { null }
        )
        targetIntent?.removeExtra(KhatabaNotificationManager.EXTRA_NOTIFICATION_TYPE)
        targetIntent?.removeExtra(KhatabaNotificationManager.EXTRA_CONVERSATION_ID)
    }

    private fun applyModernEdgeToEdge(isDarkMode: Boolean) {
        val systemBarStyle = if (isDarkMode) {
            SystemBarStyle.dark(Color.TRANSPARENT)
        } else {
            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        }
        enableEdgeToEdge(
            statusBarStyle = systemBarStyle,
            navigationBarStyle = systemBarStyle
        )
    }

    override fun onResume() {
        super.onResume()
        if (::khatabaViewModel.isInitialized) {
            khatabaViewModel.onAppResumed()
        }
    }

    override fun onStop() {
        super.onStop()
        if (::khatabaViewModel.isInitialized) {
            khatabaViewModel.onAppBackgrounded()
        }
    }
}
