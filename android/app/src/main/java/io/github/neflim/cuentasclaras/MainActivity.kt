package io.github.neflim.cuentasclaras

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import io.github.neflim.cuentasclaras.ui.App
import io.github.neflim.cuentasclaras.ui.Tema
import io.github.neflim.cuentasclaras.ui.esOscura

class MainActivity : ComponentActivity() {
    private val vm: CuentasViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) atender(intent)
        setContent {
            val oscuro = vm.apariencia.esOscura()
            // Los íconos de la barra de estado se tienen que leer sobre el fondo elegido.
            LaunchedEffect(oscuro) {
                val barras = if (oscuro) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = barras, navigationBarStyle = barras)
            }
            Tema(oscuro) { App(vm) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        atender(intent)
    }

    override fun onResume() {
        super.onResume()
        vm.alVolver()
    }

    private fun atender(intent: Intent?) {
        intent?.getStringExtra(EXTRA_PANTALLA)?.let(vm::abrir)
    }

    companion object {
        const val EXTRA_PANTALLA = "pantalla"
    }
}
