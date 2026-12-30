package com.kalevalagladiators

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.remember
import com.kalevalagladiators.ui.ArenaBattleScreen
import com.kalevalagladiators.ui.SkirmishSetupScreen
import com.kalevalagladiators.ui.theme.KalevalaTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            KalevalaTheme {
                val controller = remember { BattleController(applicationContext) }
                when (controller.currentScreen) {
                    AppScreen.SKIRMISH_SETUP -> SkirmishSetupScreen(controller)
                    AppScreen.ARENA_BATTLE -> ArenaBattleScreen(controller)
                }
            }
        }
    }
}
