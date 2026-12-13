package com.wallmeasure

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.wallmeasure.data.FileSavedScansStore
import com.wallmeasure.ui.measure.ArMeasureScreen
import com.wallmeasure.ui.measure.ArMeasureViewModel
import com.wallmeasure.ui.theme.WallMeasureTheme
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val scansFile = File(filesDir, "saved_scans.json")
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return ArMeasureViewModel(
                    scansStore = FileSavedScansStore(scansFile)
                ) as T
            }
        }

        setContent {
            WallMeasureTheme {
                val vm: ArMeasureViewModel = viewModel(factory = factory)
                ArMeasureScreen(viewModel = vm)
            }
        }
    }
}
