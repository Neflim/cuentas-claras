package io.github.neflim.cuentasclaras.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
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

@OptIn(ExperimentalComposeUiApi::class, ExperimentalLayoutApi::class)
@Composable
fun App(vm: CuentasViewModel) {
    val enSeccion = vm.pantalla <= Pantalla.Ajustes
    BackHandler(enabled = vm.errorDeCarga == null && !vm.primeraVez && vm.pantalla != Pantalla.Inicio) { vm.volver() }

    Surface(
        Modifier.fillMaxSize().semantics { testTagsAsResourceId = true },
        color = paleta.fondo,
        contentColor = paleta.texto,
    ) {
        val error = vm.errorDeCarga
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    error != null -> SinDatos(vm, error)
                    vm.primeraVez -> PantallaPrimera(vm)
                    else -> when (vm.pantalla) {
                        Pantalla.Inicio -> PantallaInicio(vm)
                        Pantalla.Resumen -> PantallaResumen(vm)
                        Pantalla.Deudas -> PantallaDeudas(vm)
                        Pantalla.Ajustes -> PantallaAjustes(vm)
                        Pantalla.Monto -> PantallaMonto(vm)
                        Pantalla.Detalle -> PantallaDetalle(vm)
                        Pantalla.Cuenta -> PantallaCuenta(vm)
                        Pantalla.Contar -> PantallaContar(vm)
                        Pantalla.Movimiento -> PantallaMovimiento(vm)
                    }
                }
                // En las pantallas de adentro los errores van arriba del botón (QueFalta).
                if (!vm.primeraVez && (enSeccion || vm.mensaje?.error == false)) {
                    Aviso(vm, Modifier.align(Alignment.BottomCenter))
                }
            }
            // Con el teclado abierto la barra solo quitaría lugar.
            if (error == null && !vm.primeraVez && enSeccion && !WindowInsets.isImeVisible) Barra(vm)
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
        verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterVertically),
    ) {
        Encabezado("No se pudieron abrir tus datos")
        Parrafo(error)
        BotonPrincipal("Recuperar una copia", { elegir.launch(arrayOf("*/*")) })
    }
}

/** Lo que acaba de pasar, con la opción de volver atrás. */
@Composable
private fun Aviso(vm: CuentasViewModel, modifier: Modifier) {
    val mensaje = vm.mensaje ?: return
    LaunchedEffect(mensaje) {
        delay(if (mensaje.error || mensaje.seDeshace) 8000 else 4000)
        if (vm.mensaje == mensaje) vm.mensaje = null
    }
    Row(
        modifier
            .padding(14.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(paleta.aviso)
            .clickable(onClickLabel = "Cerrar") { vm.mensaje = null }
            .semantics { liveRegion = LiveRegionMode.Polite }
            .testTag("aviso")
            .heightIn(min = 60.dp)
            .padding(start = 18.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(mensaje.texto, Modifier.weight(1f), color = paleta.sobreAviso, fontSize = 16.sp, lineHeight = 21.sp)
        if (mensaje.seDeshace) {
            Box(
                Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(role = Role.Button) { vm.deshacer() }
                    .testTag("deshacer")
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("Deshacer", color = paleta.accionAviso, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** Si hay deudas vencidas (`true`) o que vencen pronto, para marcarlas en la barra. */
private fun hayDeudaUrgente(libro: Libro, hoy: LocalDate): Boolean = libro.deudas.any { d ->
    val vence = d.proximoVence
    d.restante > 0L && vence != null && vencimiento(vence, hoy).second != Urgencia.Tranqui
}

@Composable
private fun Barra(vm: CuentasViewModel) {
    val urgente = remember(vm.libro, vm.hoy) { hayDeudaUrgente(vm.libro, vm.hoy) }
    val secciones: List<Triple<Pantalla, ImageVector, String>> = listOf(
        Triple(Pantalla.Inicio, Iconos.Casa, "Inicio"),
        Triple(Pantalla.Resumen, Iconos.Columnas, segun("Mis gastos", "Gastos")),
        Triple(Pantalla.Deudas, Iconos.Calendario, segun("Lo que debo", "Deudas")),
        Triple(Pantalla.Ajustes, Iconos.Menu, "Más"),
    )
    // Con la letra del celular muy grande los nombres no entrarían: acá crece hasta un 15 %.
    val escala = LocalDensity.current.fontScale
    val letra = (14f * minOf(escala, 1.15f) / escala).sp
    Row(Modifier.fillMaxWidth().background(paleta.panel).padding(horizontal = 6.dp, vertical = 6.dp)) {
        for ((destino, icono, nombre) in secciones) {
            val activa = vm.pantalla == destino
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .selectable(selected = activa, role = Role.Tab) { vm.ir(destino) }
                    .testTag("ir-${destino.name}")
                    .heightIn(min = 60.dp)
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
            ) {
                Box(
                    Modifier
                        .clip(CircleShape)
                        .background(if (activa) paleta.cabecera else Color.Transparent)
                        .padding(horizontal = 18.dp, vertical = 4.dp),
                ) {
                    Icon(icono, null, Modifier.size(24.dp), tint = if (activa) paleta.sobreCabecera else paleta.texto)
                    if (destino == Pantalla.Deudas && urgente) {
                        Box(
                            Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = 6.dp)
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(paleta.alerta),
                        )
                    }
                }
                Text(
                    nombre,
                    fontSize = letra,
                    fontWeight = if (activa) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                )
            }
        }
    }
}
