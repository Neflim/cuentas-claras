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
import io.github.neflim.cuentasclaras.nucleo.Libro
import io.github.neflim.cuentasclaras.nucleo.PRESTADA
import io.github.neflim.cuentasclaras.nucleo.Persona
import io.github.neflim.cuentasclaras.nucleo.completa
import io.github.neflim.cuentasclaras.nucleo.corta
import io.github.neflim.cuentasclaras.nucleo.formatear
import io.github.neflim.cuentasclaras.nucleo.hora
import io.github.neflim.cuentasclaras.nucleo.parsearMonto
import java.time.LocalTime
import kotlinx.coroutines.delay

private enum class Dialogo { Fecha, Hora, Vence }

/** Todas las cuentas (tarjetas incluidas) y «Prestada». */
private fun fuentes(libro: Libro): List<Opcion<Long?>> =
    libro.cuentas.map { Opcion<Long?>(it.id, libro.etiqueta(it.id), colorDe(it)) } +
        Opcion<Long?>(PRESTADA, "Prestada", Ambar)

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

    val total = f.partes.sumOf { runCatching { parsearMonto(it.monto) }.getOrDefault(0L) }
    val deHoy = libro.gastos.filter { it.fecha.toLocalDate() == vm.hoy }.sortedByDescending { it.fecha }
    val tarjeta = f.partes.mapNotNull { p -> p.fuente?.let { libro.cuenta(it) } }.firstOrNull { it.esTarjeta }
    val prestada = f.partes.any { it.fuente == PRESTADA }
    val cargada = Persona.entries.any { libro.personaCargada(it) }

    Pagina(lista) {
        item {
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (p in Persona.entries) {
                    val tiene = libro.personaCargada(p)
                    val saldo = libro.saldoDe(p)
                    val cuanto = if (tiene) formatear(saldo) else "sin cargar"
                    Chip(colorDe(p), "${libro.nombre(p)}: $cuanto", if (tiene && saldo < 0) Rojo else Texto)
                }
                if (libro.deudaTotal > 0) Chip(Ambar, "Deben ${formatear(libro.deudaTotal)}")
            }
        }
        if (!cargada) {
            item {
                Nota(
                    "Para ver cuánto les queda, carguen en «Plata» cuánto tienen hoy y agreguen sus cuentas " +
                        "(Mercado Pago, banco, tarjeta…).",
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
                f.partes.forEachIndexed { i, parte ->
                    if (i > 0) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Nota("Y otra parte de", Modifier.weight(1f))
                            BotonIcono(Iconos.Tacho, "Quitar") { vm.quitarParte(i) }
                        }
                    }
                    Opciones(fuentes(libro), parte.fuente, "fuente-$i") { parte.fuente = it }
                    CampoMonto(parte.monto, { parte.monto = it }, "monto-$i", Modifier.fillMaxWidth(), "¿Cuánto?")
                    VistaPrevia(parte.monto)
                }
                Boton("+ Pagué una parte con otra cuenta", { vm.agregarParte() }, Modifier.fillMaxWidth())

                if (tarjeta != null || prestada) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Titulo(if (tarjeta != null) "Con ${tarjeta.nombre}" else "Plata prestada")
                        if (prestada && tarjeta == null) {
                            Campo(
                                f.acreedor, { f.acreedor = it }, "¿Quién te prestó?", "acreedor",
                                Modifier.fillMaxWidth(), mayusculas = KeyboardCapitalization.Words,
                            )
                        }
                        val comunes = listOf("1", "3", "6", "12")
                        val otra = f.cuotas.trim() !in comunes
                        Nota("¿En cuántas cuotas?")
                        Opciones(
                            comunes.map { Opcion(it, it) } + Opcion("otra", "Otra"),
                            if (otra) "otra" else f.cuotas.trim(),
                            "cuotas",
                        ) { f.cuotas = if (it == "otra") "" else it }
                        if (otra) {
                            Campo(
                                f.cuotas, { f.cuotas = it }, "¿Cuántas?", "cuotas-otra",
                                Modifier.fillMaxWidth(), numerico = true,
                            )
                        }
                        Boton(
                            f.vence?.let { "Primera cuota: ${completa(it)}" }
                                ?: if (tarjeta != null) "¿Cuándo vence la primera cuota?" else "¿Cuándo hay que devolver?",
                            { dialogo = Dialogo.Vence },
                            Modifier.fillMaxWidth(),
                        )
                    }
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
            f.vence ?: vm.hoy.plusMonths(1),
            { f.vence = it },
            { dialogo = null },
            "Sin fecha",
        )
        null -> {}
    }
}

/** Una compra en una lista, con sus botones de corregir y borrar. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FilaGasto(vm: CuentasViewModel, g: Gasto) {
    val libro = vm.libro
    val deuda = libro.deudas.firstOrNull { it.gastoId == g.id }
    val enCuotas = if (deuda != null && deuda.enCuotas) " · ${deuda.cuotas} cuotas" else ""
    val cuando = "${corta(g.fecha.toLocalDate())} ${hora(g.fecha)}" +
        if (g.lugar.isEmpty()) "" else " · ${g.lugar}"
    val partes = g.salio.map { (id, monto) ->
        val c = libro.cuenta(id)
        val extra = if (c?.esTarjeta == true) enCuotas else ""
        Triple(monto, c?.let { colorDe(it) } ?: Gris, "${libro.etiqueta(id)} ${formatear(monto)}$extra")
    } + listOfNotNull(
        if (g.prestado > 0) {
            Triple(g.prestado, Ambar, "Prestada (${deuda?.acreedor.orEmpty()}) ${formatear(g.prestado)}$enCuotas")
        } else {
            null
        },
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
            for ((_, color, texto) in partes) Chip(color, texto)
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
