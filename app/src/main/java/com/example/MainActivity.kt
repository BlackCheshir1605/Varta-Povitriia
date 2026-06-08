package com.example

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.data.VartaDatabase
import com.example.data.VartaRepository
import com.example.ui.VartaDashboard
import com.example.ui.VartaViewModel
import com.example.ui.theme.MyApplicationTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // Edge-to-Edge full content bleeding
        enableEdgeToEdge()

        // Core architectures initialization (Database and Repository pattern)
        val baseContext = this
        val database = VartaDatabase.getDatabase(baseContext)
        val repository = VartaRepository(baseContext, database)

        // ViewModel creation via custom Constructor Factory
        val viewModel: VartaViewModel by viewModels {
            VartaViewModel.Factory(repository)
        }

        setContent {
            MyApplicationTheme {
                CompositionLocalProvider(LocalContext provides baseContext) {
                    Scaffold(
                        modifier = Modifier.fillMaxSize()
                    ) { innerPadding ->
                        VartaDashboard(
                            viewModel = viewModel,
                            modifier = Modifier.padding(innerPadding)
                        )
                    }
                }
            }
        }
    }
}
