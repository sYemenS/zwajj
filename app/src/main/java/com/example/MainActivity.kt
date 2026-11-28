package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.lifecycle.ViewModelProvider
import com.example.data.KhatabaRepository
import com.example.ui.KhatabaNativeApp
import com.example.ui.KhatabaViewModel

class MainActivity : ComponentActivity() {
    private lateinit var khatabaViewModel: KhatabaViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        KhatabaRepository.ensureDefaultFirebaseApp(this)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        khatabaViewModel = ViewModelProvider(this)[KhatabaViewModel::class.java]
        setContent {
            MaterialTheme {
                KhatabaNativeApp(viewModel = khatabaViewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (::khatabaViewModel.isInitialized) {
            khatabaViewModel.onAppResumed()
        }
    }
}
