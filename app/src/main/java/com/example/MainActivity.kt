package com.example

import android.os.Bundle
import androidx.activity.compose.setContent
import com.kizuna.agent.KizunaHostActivity
import com.kizuna.agent.ui.KizunaAppRoot

class MainActivity : KizunaHostActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            KizunaAppRoot(viewModel = kizunaViewModel)
        }
    }
}
