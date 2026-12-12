package io.github.neflim.cuentasclaras.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.neflim.cuentasclaras.Borrable
import io.github.neflim.cuentasclaras.CuentasViewModel
import io.github.neflim.cuentasclaras.nucleo.Gasto
import io.github.neflim.cuentasclaras.nucleo.Persona
import io.github.neflim.cuentasclaras.nucleo.completa
import io.github.neflim.cuentasclaras.nucleo.corta
import io.github.neflim.cuentasclaras.nucleo.formatear
import io.github.neflim.cuentasclaras.nucleo.hora
import io.github.neflim.cuentasclaras.nucleo.parsearMonto
import java.time.LocalTime
import kotlinx.coroutines.delay

private enum class Dialogo { Fecha, Hora, Vence }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PantallaAnotar(vm: CuentasViewModel) {
    val libro = vm.libro
    val f = vm.gasto
    val lista = rememberLazyListState()
    val foco = remember { FocusRequester() }
    val teclado = LocalSoftwareKeyboardController.current
    var dialogo by remember { mutableStateOf<Dialogo?>(null) }

    LaunchedEffect(vm.pedirFoco) {
        if (vm.pedirFoco) {
            lista.scrollToItem(0)
            // Al abrir desde el widget la ventana tarda un instante en tener el foco.
            delay(300)
            runCatching { foco.requestFocus() }
            teclado?.show()
            vm.pedirFoco = false
        }
    }
    // Al empezar a corregir una compra, el formulario queda a la vista.
    LaunchedEffect(f.editando) {
        if (f.editando != null) lista.scrollToItem(0)
    }

    val total = listOf(f.deElla, f.mio, f.prestado).sumOf { runCatching { parsearMonto(it) }.getOrDefault(0L) }
    val deHoy = libro.gastos.filter { it.fecha.toLocalDate() == vm.hoy }.sortedByDescending { it.fecha }

    Pagina(lista) {
        item {
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (p in Persona.entries) {
                    val cargada = libro.tienePlataCargada(p)
                    val saldo = libro.saldo(p)
                    val cuanto = if (cargada) formatear(saldo) else "sin cargar"
                    Chip(colorDe(p), "${libro.nombre(p)}: $cuanto", if (cargada && saldo < 0) Rojo else Texto)
                }
                if (libro.deudaTotal > 0) Chip(Ambar, "Debés ${formatear(libro.deudaTotal)}")
            }
        }
        if (!libro.tienePlataCargada(Persona.Ella)) {
            item {
                Nota(
                    "Para ver cuánto les queda, cargá en «Plata» cuánto tienen hoy.",
                    Modifier.fillMaxWidth(),
                    centrada = true,
                )
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Campo(
                    f.detalle, { f.detalle = it }, "¿Qué compraste?", "detalle",
                    Modifier.fillMaxWidth().focusRequester(foco),
                    icono = Iconos.Carrito, destacado = true,
                )
                Campo(
                    f.lugar, { f.lugar = it }, "¿Dónde?", "lugar", Modifier.fillMaxWidth(),
                    icono = Iconos.Lugar,
                )
            }
        }
        item {
            Tarjeta {
                Titulo("¿De dónde salió la plata?")
                FilaMonto(libro.nombreElla, Rosa, f.deElla, { f.deElla = it }, "monto-ella")
                FilaMonto(libro.nombreYo, Celeste, f.mio, { f.mio = it }, "monto-yo")
                FilaMonto("Prestada", Ambar, f.prestado, { f.prestado = it }, "monto-prestado")
                if (f.prestado.isNotBlank()) {
                    Campo(
                        f.acreedor, { f.acreedor = it }, "¿Quién te prestó?", "acreedor",
                        Modifier.fillMaxWidth(), mayusculas = KeyboardCapitalization.Words,
                    )
                    Boton(
                        f.vence?.let { "Devolver el ${completa(it)}" } ?: "¿Cuándo hay que devolver?",
                        { dialogo = Dialogo.Vence },
                        Modifier.fillMaxWidth(),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Boton(
                        f.fecha?.let { corta(it) } ?: "Hoy",
                        { dialogo = Dialogo.Fecha },
                        Modifier.weight(1f),
                    )
                    Boton(
                        f.hora?.let { "%02d:%02d".format(it.hour, it.minute) } ?: "Ahora",
                        { dialogo = Dialogo.Hora },
                        Modifier.weight(1f),
                    )
                }
                Text("Total ${formatear(total)}", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (f.editando != null) Boton("Cancelar", { vm.cancelarEdicion() })
                    BotonPrincipal(
                        if (f.editando != null) "Guardar cambios" else "Anotar gasto",
                        { vm.anotarGasto() },
                        Modifier.weight(1f),
                    )
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Titulo("Hoy, ${corta(vm.hoy)}")
                Titulo(formatear(deHoy.sumOf { it.total }))
            }
        }
        if (deHoy.isEmpty()) item { Nota("Todavía no anotaste nada hoy.") }
        items(deHoy, key = { it.id }) { FilaGasto(vm, it) }
    }

    when (dialogo) {
        Dialogo.Fecha -> ElegirFecha(f.fecha ?: vm.hoy, { f.fecha = it }, { dialogo = null }, "Hoy")
        Dialogo.Hora -> ElegirHora(f.hora ?: LocalTime.now(), { f.hora = it }, { dialogo = null })
        Dialogo.Vence -> ElegirFecha(
            f.vence ?: vm.hoy.plusWeeks(1),
            { f.vence = it },
            { dialogo = null },
            "Sin fecha",
        )
        null -> {}
    }
}

@Composable
private fun FilaMonto(
    nombre: String,
    color: Color,
    valor: String,
    alCambiar: (String) -> Unit,
    etiqueta: String,
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.width(92.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Punto(color)
                Text(nombre, fontSize = 13.sp, maxLines = 1)
            }
            CampoMonto(valor, alCambiar, etiqueta, Modifier.weight(1f))
        }
        VistaPrevia(valor, Modifier.padding(start = 100.dp, top = 3.dp))
    }
}

/** Una compra en una lista, con sus botones de corregir y borrar. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FilaGasto(vm: CuentasViewModel, g: Gasto) {
    val libro = vm.libro
    val acreedor = libro.deudas.firstOrNull { it.gastoId == g.id }?.acreedor?.let { " ($it)" }.orEmpty()
    val cuando = "${corta(g.fecha.toLocalDate())} ${hora(g.fecha)}" +
        if (g.lugar.isEmpty()) "" else " · ${g.lugar}"
    val partes = listOf(
        Triple(g.deElla, Rosa, libro.nombreElla),
        Triple(g.mio, Celeste, libro.nombreYo),
        Triple(g.prestado, Ambar, "Prestada$acreedor"),
    )
    val forma = RoundedCornerShape(16.dp)
    val que = Borrable(Borrable.Tipo.Gasto, g.id)

    Column(
        Modifier
            .fillMaxWidth()
            .clip(forma)
            .background(Panel)
            .border(1.dp, Color(0xFF222222), forma)
            .padding(start = 14.dp, top = 12.dp, end = 8.dp, bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(Modifier.padding(end = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(g.detalle, fontSize = 15.sp)
                Nota(cuando)
            }
            Titulo(formatear(g.total))
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for ((monto, color, nombre) in partes) {
                if (monto > 0) Chip(color, "$nombre ${formatear(monto)}")
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BotonIcono(Iconos.Lapiz, "Corregir") { vm.editarGasto(g.id) }
            BotonBorrar(vm.aConfirmar == que, { vm.aConfirmar = que }, { vm.borrar(que) })
        }
    }
}
