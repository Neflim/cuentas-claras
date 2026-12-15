package io.github.neflim.cuentasclaras.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.neflim.cuentasclaras.CuentasViewModel
import io.github.neflim.cuentasclaras.Pantalla
import io.github.neflim.cuentasclaras.nucleo.Libro
import io.github.neflim.cuentasclaras.nucleo.Urgencia
import io.github.neflim.cuentasclaras.nucleo.vencimiento
import java.time.LocalDate
import kotlinx.coroutines.delay

/** El esqueleto de cada pantalla: una columna que se desplaza. */
@Composable
fun Pagina(estado: LazyListState = rememberLazyListState(), contenido: LazyListScope.() -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize(),
        state = estado,
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = contenido,
    )
}

@OptIn(ExperimentalComposeUiApi::class, ExperimentalLayoutApi::class)
@Composable
fun App(vm: CuentasViewModel) {
    BackHandler(enabled = vm.pantalla != Pantalla.Anotar || vm.gasto.editando != null) {
        if (vm.gasto.editando != null) vm.cancelarEdicion()
        vm.ir(Pantalla.Anotar)
    }

    Surface(
        Modifier.fillMaxSize().semantics { testTagsAsResourceId = true },
        color = Fondo,
        contentColor = Texto,
    ) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                val error = vm.errorDeCarga
                if (error != null) {
                    SinDatos(vm, error)
                } else {
                    when (vm.pantalla) {
                        Pantalla.Anotar -> PantallaAnotar(vm)
                        Pantalla.Resumen -> PantallaResumen(vm)
                        Pantalla.Plata -> PantallaPlata(vm)
                        Pantalla.Deudas -> PantallaDeudas(vm)
                        Pantalla.Ajustes -> PantallaAjustes(vm)
                    }
                }
                Aviso(vm, Modifier.align(Alignment.BottomCenter))
            }
            // Con el teclado abierto la barra solo quitaría lugar.
            if (vm.errorDeCarga == null && !WindowInsets.isImeVisible) Barra(vm)
        }
    }
}

@Composable
private fun SinDatos(vm: CuentasViewModel, error: String) {
    val elegir = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.restaurarCopia(uri)
    }
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Titulo("No se pudieron abrir tus datos")
        Nota(error, color = Rojo, centrada = true)
        Boton("Restaurar una copia", { elegir.launch(arrayOf("*/*")) })
    }
}

@Composable
private fun Aviso(vm: CuentasViewModel, modifier: Modifier) {
    val mensaje = vm.mensaje ?: return
    LaunchedEffect(mensaje) {
        delay(if (mensaje.error) 6000 else 3500)
        vm.mensaje = null
    }
    val forma = RoundedCornerShape(14.dp)
    Text(
        mensaje.texto,
        modifier
            .padding(12.dp)
            .fillMaxWidth()
            .clip(forma)
            .background(if (mensaje.error) Color(0xFF241013) else Color(0xFF0E1F16))
            .border(1.dp, if (mensaje.error) Color(0xFF5C2028) else Color(0xFF1D4D34), forma)
            .clickable { vm.mensaje = null }
            .testTag("aviso")
            .padding(horizontal = 14.dp, vertical = 11.dp),
        color = if (mensaje.error) Rojo else Verde,
        fontSize = 13.sp,
    )
}

/** Punto de alerta en «Deudas»: rojo si hay vencidas, ámbar si vencen pronto. */
private fun alertaDeDeudas(libro: Libro, hoy: LocalDate): Color? {
    var pronto = false
    for (d in libro.deudas) {
        if (d.restante <= 0L) continue
        val vence = d.proximoVence ?: continue
        when (vencimiento(vence, hoy).second) {
            Urgencia.Vencida -> return Rojo
            Urgencia.Pronto -> pronto = true
            Urgencia.Tranqui -> {}
        }
    }
    return if (pronto) Ambar else null
}

@Composable
private fun Barra(vm: CuentasViewModel) {
    val alertaDeudas = remember(vm.libro, vm.hoy) { alertaDeDeudas(vm.libro, vm.hoy) }
    Row(
        Modifier.fillMaxWidth().background(Color(0xFF141414)).padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        val items: List<Triple<Pantalla, ImageVector, String>> = listOf(
            Triple(Pantalla.Anotar, Iconos.Mas, "Anotar"),
            Triple(Pantalla.Resumen, Iconos.Barras, "Resumen"),
            Triple(Pantalla.Plata, Iconos.Billetera, "Plata"),
            Triple(Pantalla.Deudas, Iconos.Calendario, "Deudas"),
            Triple(Pantalla.Ajustes, Iconos.Ajustes, "Ajustes"),
        )
        for ((destino, icono, nombre) in items) {
            val activo = vm.pantalla == destino
            val alerta = if (destino == Pantalla.Deudas) alertaDeudas else null
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (activo) Blanco else Color.Transparent)
                    .clickable { vm.ir(destino) }
                    .testTag("ir-${destino.name}")
                    .padding(vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(icono, null, Modifier.size(20.dp), tint = if (activo) Negro else Color(0xFFB0B0B0))
                    Text(
                        nombre,
                        color = if (activo) Negro else Gris,
                        fontSize = 11.sp,
                        fontWeight = if (activo) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                    )
                }
                if (alerta != null) {
                    Box(Modifier.align(Alignment.TopCenter).offset(x = 14.dp)) { Punto(alerta) }
                }
            }
        }
    }
}
