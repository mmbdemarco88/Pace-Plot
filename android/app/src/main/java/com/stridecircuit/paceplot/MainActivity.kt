package com.stridecircuit.paceplot

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.stridecircuit.paceplot.ui.PacePlotApp
import com.stridecircuit.paceplot.ui.theme.PacePlotTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PacePlotTheme {
                PacePlotApp()
            }
        }
    }
}
