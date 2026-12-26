package com.example.quizdemo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.example.quizdemo.ui.DemoQuizScreen

/** 独立答题演示 App：供答题助手在“其他 App”上验证读屏、解题、点击与悬浮窗。 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            Scaffold(containerColor = Color.White) { innerPadding ->
                DemoQuizScreen(
                    modifier = Modifier.padding(innerPadding),
                    onExit = { finish() },
                )
            }
        }
    }
}
