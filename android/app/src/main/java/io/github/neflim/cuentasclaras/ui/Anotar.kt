package io.github.neflim.cuentasclaras.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.neflim.cuentasclaras.CuentasViewModel
import io.github.neflim.cuentasclaras.Modo
import io.github.neflim.cuentasclaras.Origen
import io.github.neflim.cuentasclaras.Variante
import io.github.neflim.cuentasclaras.conSaldoO
import io.github.neflim.cuentasclaras.nucleo.Cuenta
import io.github.neflim.cuentasclaras.nucleo.Libro
import io.github.neflim.cuentasclaras.nucleo.MAXIMO
import io.github.neflim.cuentasclaras.nucleo.MAX_CUOTAS
import io.github.neflim.cuentasclaras.nucleo.PRESTADA
import io.github.neflim.cuentasclaras.nucleo.Persona
import io.github.neflim.cuentasclaras.nucleo.TECLA_BORRAR
import io.github.neflim.cuentasclaras.nucleo.TECLA_COMA
import io.github.neflim.cuentasclaras.nucleo.TECLA_MILES
import io.github.neflim.cuentasclaras.nucleo.completa
import io.github.neflim.cuentasclaras.nucleo.corta
import io.github.neflim.cuentasclaras.nucleo.formatear
import io.github.neflim.cuentasclaras.nucleo.montoEscrito
import io.github.neflim.cuentasclaras.nucleo.parsearMonto
import io.github.neflim.cuentasclaras.nucleo.teclear
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit

private val TECLAS = listOf(
    listOf("1", "2", "3"),
    listOf("4", "5", "6"),
    listOf("7", "8", "9"),
    listOf(TECLA_MILES, "0", TECLA_COMA),
)

/** Un monto escrito, o 0 si todavía no se entiende. */
private fun montoOCero(texto: String): Long = runCatching { parsearMonto(texto) }.getOrDefault(0L)

// ---- ¿Cuánto? ----

/** Lo primero que se pregunta siempre: el monto, con un teclado grande. */
@Composable
fun PantallaMonto(vm: CuentasViewModel) {
    val pregunta = when (vm.modo) {
        Modo.Gasto -> segun("¿Cuánto gastaste?", "¿Cuánto se gastó?")
        Modo.Ingreso -> "¿Cuánta plata entró?"
        Modo.Pase -> "¿Cuánta plata pasaste?"
        Modo.Deuda -> if (vm.deuda.enCuotas) "¿Cuánto es cada cuota?" else segun("¿Cuánto debés?", "¿Cuánto deben?")
        Modo.Pago -> "¿Cuánto pagaste?"
    }
    val escrito = montoEscrito(vm.monto)
    val hay = montoOCero(vm.monto) > 0
    Column(Modifier.fillMaxSize().padding(start = 20.dp, top = 12.dp, end = 20.dp, bottom = 16.dp)) {
        Volver({ vm.volver() })
        Encabezado(pregunta, Modifier.padding(start = 4.dp, top = 8.dp), tamano = 28)
        Row(
            Modifier.weight(1f).fillMaxWidth().padding(start = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                escrito,
                Modifier.weight(1f).testTag("monto"),
                color = if (vm.monto.isEmpty()) paleta.suave else paleta.texto,
                fontSize = when {
                    escrito.length > 13 -> 34.sp
                    escrito.length > 9 -> 44.sp
                    else -> 60.sp
                },
                fontWeight = FontWeight.Bold,
                letterSpacing = (-1.5).sp,
                maxLines = 1,
            )
            if (vm.monto.isNotEmpty()) {
                BotonIcono(Iconos.BorrarCifra, "Borrar el último número") { vm.monto = teclear(vm.monto, TECLA_BORRAR) }
            }
        }
        QueFalta(vm)
        Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (fila in TECLAS) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (tecla in fila) Tecla(tecla, Modifier.weight(1f)) { vm.monto = teclear(vm.monto, tecla) }
                }
            }
        }
        BotonPrincipal(
            if (hay) "Seguir" else "Escribí el monto", { vm.seguir() },
            Modifier.padding(top = 16.dp).testTag("seguir"), activo = hay,
        )
    }
}

@Composable
private fun Tecla(tecla: String, modifier: Modifier, alTocar: () -> Unit) {
    val voz = when (tecla) {
        TECLA_MILES -> "Agregar tres ceros"
        TECLA_COMA -> "Coma, para los centavos"
        else -> tecla
    }
    val especial = tecla == TECLA_MILES || tecla == TECLA_COMA
    Box(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(if (especial) paleta.nota else paleta.panel)
            .clickable(role = Role.Button, onClick = alTocar)
            .testTag("tecla-$tecla")
            .semantics { contentDescription = voz }
            .heightIn(min = 66.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(tecla, fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
    }
}

// ---- El resto de los datos ----

private enum class Calendario { Dia, Hora, Vence }

/** Después del monto: en qué, con qué y cuándo. Lo que casi nunca hace falta queda plegado. */
@Composable
fun PantallaDetalle(vm: CuentasViewModel) {
    var calendario by remember { mutableStateOf<Calendario?>(null) }
    val monto = formatear(montoOCero(vm.monto))
    val frase = when (vm.modo) {
        Modo.Gasto -> segun("Gastaste $monto", "Se gastaron $monto")
        Modo.Ingreso -> "Entraron $monto"
        Modo.Pase -> "Pasaste $monto"
        Modo.Deuda -> if (vm.deuda.enCuotas) "Cuotas de $monto" else segun("Debés $monto", "Deben $monto")
        Modo.Pago -> "Pagaste $monto"
    }
    val boton = when {
        vm.modo == Modo.Gasto && vm.gasto.editando != null -> "Guardar cambios"
        vm.modo == Modo.Gasto -> "Guardar gasto"
        vm.modo == Modo.Pago -> "Guardar pago"
        else -> "Guardar"
    }
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, top = 12.dp, end = 20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            if (vm.arrancaEnDetalle) {
                Volver({ vm.volver() })
                BotonChico("Cambiar el monto", { vm.cambiarMonto() }, Modifier.testTag("cambiar-monto"))
            } else {
                Volver({ vm.volver() }, "Cambiar el monto")
            }
        }
        Hoja(
            pie = {
                QueFalta(vm)
                BotonPrincipal(boton, { vm.guardar() }, Modifier.testTag("guardar"))
            },
        ) {
            item { Encabezado(frase, Modifier.padding(top = 8.dp)) }
            when (vm.modo) {
                Modo.Gasto -> detalleGasto(vm) { calendario = it }
                Modo.Ingreso -> detalleIngreso(vm) { calendario = it }
                Modo.Pase -> detallePase(vm) { calendario = it }
                Modo.Deuda -> detalleDeuda(vm) { calendario = it }
                Modo.Pago -> item {
                    Seccion(segun("¿Con qué la pagaste?", "¿Con qué la pagaron?")) {
                        ElegirCuenta(vm.libro, vm.libro.cuentasConSaldo, vm.pago.de, "cuenta") { vm.pago.de = it }
                    }
                }
            }
        }
    }
    Calendarios(vm, calendario) { calendario = null }
}

private fun LazyListScope.dia(vm: CuentasViewModel, fecha: LocalDate?, alElegir: (LocalDate?) -> Unit, abrir: () -> Unit) {
    item { Seccion("¿Cuándo?") { ElegirDia(fecha, vm.hoy, "dia", { corta(it) }, alElegir, abrir) } }
}

private fun LazyListScope.detalleGasto(vm: CuentasViewModel, abrir: (Calendario) -> Unit) {
    val f = vm.gasto
    val libro = vm.libro
    val fuentes = f.otras.map { it.fuente } + f.fuente
    val tarjeta = fuentes.mapNotNull { id -> id?.let { libro.cuenta(it) } }.firstOrNull { it.esTarjeta }
    val prestada = PRESTADA in fuentes
    item { Campo("¿En qué?", f.detalle, { f.detalle = it }, "Ej.: supermercado", "detalle") }
    item {
        Seccion(segun("¿Con qué pagaste?", "¿De dónde salió?")) {
            ElegirCuenta(libro, libro.cuentas, f.fuente, "fuente", conPrestada = true) { f.fuente = it }
        }
    }
    if (tarjeta != null || prestada) {
        if (tarjeta == null) {
            item {
                Campo(
                    "¿Quién prestó la plata?", f.acreedor, { f.acreedor = it }, "Ej.: Juan", "acreedor",
                    mayusculas = KeyboardCapitalization.Words,
                )
            }
        }
        item { Cuotas(vm, tarjeta != null, abrir) }
    }
    // Siempre el día elegido: al corregir, «sin elegir» sería el día original.
    dia(vm, f.fecha, { f.fecha = it ?: vm.hoy }) { abrir(Calendario.Dia) }
    if (!f.masDetalles) {
        item { Boton("Agregar más detalles", { f.masDetalles = true }, Modifier.testTag("mas-detalles"), icono = Iconos.Mas) }
        return
    }
    item { Campo("¿Dónde?", f.lugar, { f.lugar = it }, "Ej.: el chino de la esquina", "lugar") }
    item {
        Seccion("¿A qué hora?") {
            Boton(f.hora?.let { "%02d:%02d".format(it.hour, it.minute) } ?: "Ahora", { abrir(Calendario.Hora) })
        }
    }
    item {
        Seccion("¿Una parte salió de otro lado?") {
            val total = montoOCero(f.monto)
            val resto = total - f.otras.sumOf { montoOCero(it.monto) }
            f.otras.forEachIndexed { i, parte ->
                Panel(espacio = 14.dp) {
                    ElegirCuenta(libro, libro.cuentas, parte.fuente, "otra-$i", conPrestada = true) { parte.fuente = it }
                    CampoMonto("¿Cuánto salió de acá?", parte.monto, { parte.monto = it }, "otra-monto-$i")
                    Boton("Sacar esta parte", { f.otras.remove(parte) })
                }
            }
            if (f.otras.isNotEmpty() && resto > 0) {
                val nombre = if (f.fuente == PRESTADA) "la plata prestada" else f.fuente?.let { libro.etiqueta(it) }.orEmpty()
                Nota("Los otros ${formatear(resto)} salen de $nombre.")
            }
            Boton("Dividir el gasto", { vm.dividirGasto() }, Modifier.testTag("dividir"), icono = Iconos.Mas)
        }
    }
}

/** Cuántas cuotas y cuándo vence, para lo que se paga después. */
@Composable
private fun Cuotas(vm: CuentasViewModel, conTarjeta: Boolean, abrir: (Calendario) -> Unit) {
    val f = vm.gasto
    val comunes = listOf("1", "3", "6", "12")
    val otra = f.cuotas.trim() !in comunes
    val cuotas = f.cuotas.trim().toIntOrNull()?.takeIf { it in 1..MAX_CUOTAS }
    Seccion("¿En cuántas cuotas?") {
        Opciones(
            comunes.map { Opcion(it, it) } + Opcion("otra", "Otra"), if (otra) "otra" else f.cuotas.trim(), "cuotas", columnas = 5,
        ) { f.cuotas = if (it == "otra") "" else it }
        if (otra) Campo("¿Cuántas?", f.cuotas, { f.cuotas = it }, "Ej.: 18", "cuotas-otra", numerico = true)
        // Solo lo que se paga después: si se dividió, no es el total.
        val financiado = financiado(vm)
        if (cuotas != null && financiado > 0) {
            Nota(
                if (cuotas == 1) {
                    "Un solo pago de ${formatear(financiado)}."
                } else {
                    "$cuotas cuotas de ${formatear((financiado + cuotas - 1) / cuotas)}, sin contar intereses."
                },
            )
        }
        val enCuotas = conTarjeta || (cuotas ?: 1) > 1
        val vence = f.vence
        Boton(
            when {
                vence != null && enCuotas -> "La primera vence el ${completa(vence)}"
                vence != null -> "Hay que devolverla el ${completa(vence)}"
                enCuotas -> "¿Cuándo vence la primera?"
                else -> "¿Cuándo hay que devolverla?"
            },
            { abrir(Calendario.Vence) },
            Modifier.testTag("vence"),
            icono = Iconos.Calendario,
        )
    }
}

private fun financiado(vm: CuentasViewModel): Long {
    val f = vm.gasto
    fun sePagaDespues(fuente: Long?) = fuente == PRESTADA || fuente?.let { vm.libro.cuenta(it) }?.esTarjeta == true
    val deOtras = f.otras.sumOf { montoOCero(it.monto) }
    val propia = if (sePagaDespues(f.fuente)) montoOCero(f.monto) - deOtras else 0L
    return propia + f.otras.filter { sePagaDespues(it.fuente) }.sumOf { montoOCero(it.monto) }
}

private fun LazyListScope.detalleIngreso(vm: CuentasViewModel, abrir: (Calendario) -> Unit) {
    val f = vm.ingreso
    item {
        Seccion("¿De qué es?") {
            Opciones(Origen.entries.map { Opcion(it, it.etiqueta) }, f.origen, "origen") { f.origen = it }
        }
    }
    if (f.origen == Origen.Otra) item { Campo("¿Qué es?", f.nota, { f.nota = it }, "Ej.: me devolvieron plata", "ingreso-nota") }
    item {
        Seccion("¿Dónde entró?") {
            ElegirCuenta(vm.libro, vm.libro.cuentasConSaldo, vm.libro.conSaldoO(f.cuenta), "cuenta") { f.cuenta = it }
        }
    }
    dia(vm, f.fecha, { f.fecha = it }) { abrir(Calendario.Dia) }
}

private fun LazyListScope.detallePase(vm: CuentasViewModel, abrir: (Calendario) -> Unit) {
    val f = vm.pase
    val libro = vm.libro
    item { Nota("Sacar del cajero, cargar la billetera… No cuenta como gasto.") }
    item {
        Seccion("¿De dónde salió?") {
            ElegirCuenta(libro, libro.cuentasConSaldo, libro.conSaldoO(f.de), "de") { f.de = it }
        }
    }
    item {
        Seccion("¿A dónde fue?") {
            ElegirCuenta(libro, libro.cuentasConSaldo, vm.paseA(libro, f), "a") { f.a = it }
        }
    }
    dia(vm, f.fecha, { f.fecha = it }) { abrir(Calendario.Dia) }
}

private fun LazyListScope.detalleDeuda(vm: CuentasViewModel, abrir: (Calendario) -> Unit) {
    val f = vm.deuda
    item {
        Campo(
            segun("¿A quién le debés?", "¿A quién le deben?"), f.acreedor, { f.acreedor = it }, "Ej.: Juan", "deuda-acreedor",
            mayusculas = KeyboardCapitalization.Words,
        )
    }
    item { Campo("¿Por qué? (si querés)", f.motivo, { f.motivo = it }, "Ej.: el arreglo de la moto", "deuda-motivo") }
    item {
        Seccion("¿Cómo se paga?") {
            Opciones(listOf(Opcion(false, "Un solo pago"), Opcion(true, "En cuotas")), f.enCuotas, "deuda-en") { f.enCuotas = it }
        }
    }
    if (f.enCuotas) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Campo("¿Cuántas cuotas son?", f.cuotas, { f.cuotas = it }, "Ej.: 12", "deuda-cuotas", numerico = true)
                Campo(
                    segun("¿Cuál pagás ahora?", "¿Cuál pagan ahora?"), f.cuotaActual, { f.cuotaActual = it }, "1",
                    "deuda-cuota-actual", numerico = true,
                )
                val cuotas = f.cuotas.trim().toIntOrNull()
                val valor = montoOCero(f.monto)
                val total = if (cuotas != null && cuotas in 1..MAX_CUOTAS && valor in 1..MAXIMO / cuotas) valor * cuotas else null
                Nota(
                    segun("Si recién empieza, es la 1. Si ya pagaste 3, es la 4.", "Si recién empieza, es la 1. Si ya pagaron 3, es la 4.") +
                        if (total != null) " Todas las cuotas suman ${formatear(total)}." else "",
                )
            }
        }
    }
    item {
        val vence = f.vence
        Boton(
            when {
                vence != null -> "Vence el ${completa(vence)}"
                f.enCuotas -> "¿Cuándo vence esa cuota?"
                else -> "¿Cuándo hay que pagar?"
            },
            { abrir(Calendario.Vence) },
            icono = Iconos.Calendario,
        )
    }
    if (!f.enCuotas) {
        item {
            Seccion(segun("¿Te dieron esa plata?", "¿Les dieron esa plata?")) {
                Opciones(listOf(Opcion(false, "No"), Opcion(true, "Sí")), f.entroA != null, "deuda-entro") {
                    f.entroA = if (it) vm.libro.conSaldoO(null) else null
                }
                if (f.entroA != null) {
                    ElegirCuenta(vm.libro, vm.libro.cuentasConSaldo, f.entroA, "deuda-cuenta") { f.entroA = it }
                }
            }
        }
    }
}

@Composable
private fun Calendarios(vm: CuentasViewModel, abierto: Calendario?, cerrar: () -> Unit) {
    when (abierto) {
        Calendario.Dia -> {
            val actual = when (vm.modo) {
                Modo.Ingreso -> vm.ingreso.fecha
                Modo.Pase -> vm.pase.fecha
                else -> vm.gasto.fecha
            }
            ElegirFecha(
                actual ?: vm.hoy,
                { elegida ->
                    val fecha = elegida.takeIf { it != vm.hoy }
                    when (vm.modo) {
                        Modo.Ingreso -> vm.ingreso.fecha = fecha
                        Modo.Pase -> vm.pase.fecha = fecha
                        else -> vm.gasto.fecha = elegida ?: vm.hoy
                    }
                },
                cerrar, "Hoy",
            )
        }
        Calendario.Hora -> ElegirHora(
            vm.gasto.hora ?: LocalTime.now(),
            { vm.gasto.hora = it ?: LocalTime.now().truncatedTo(ChronoUnit.SECONDS) },
            cerrar,
        )
        Calendario.Vence -> {
            val deuda = vm.modo == Modo.Deuda
            ElegirFecha(
                (if (deuda) vm.deuda.vence else vm.gasto.vence) ?: vm.hoy.plusMonths(1),
                { if (deuda) vm.deuda.vence = it else vm.gasto.vence = it },
                cerrar, "Sin fecha",
            )
        }
        null -> {}
    }
}

// ---- Elegir una cuenta ----

/** Las cuentas para tocar, con lo que hay en cada una. En pareja, separadas por persona. */
@Composable
fun ElegirCuenta(
    libro: Libro,
    cuentas: List<Cuenta>,
    elegida: Long?,
    etiqueta: String,
    conPrestada: Boolean = false,
    alElegir: (Long) -> Unit,
) {
    val saldos = remember(libro) { libro.saldos() }
    fun opcion(c: Cuenta) = Opcion<Long?>(
        c.id,
        c.nombre,
        when {
            c.esTarjeta -> "Se paga después"
            !libro.tienePlataCargada(c.id) -> "Sin cargar"
            else -> "Hay ${formatear(saldos[c.id] ?: 0L)}"
        },
    )
    val prestada = if (conPrestada) listOf(Opcion<Long?>(PRESTADA, "Plata prestada", "Hay que devolverla")) else emptyList()
    val elegir = { id: Long? -> if (id != null) alElegir(id) }
    if (!Variante.ES_PAREJA) {
        Opciones(cuentas.sortedBy { it.esTarjeta }.map(::opcion) + prestada, elegida, etiqueta, alto = 72.dp, alElegir = elegir)
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (p in Persona.entries) {
            val suyas = cuentas.filter { it.dueno == p }.sortedBy { it.esTarjeta }
            if (suyas.isEmpty()) continue
            EtiquetaPersona(p, libro.nombre(p))
            Opciones(suyas.map(::opcion), elegida, "$etiqueta-${p.name}", alto = 72.dp, alElegir = elegir)
        }
        if (conPrestada) {
            Box(Modifier.padding(top = 6.dp)) { Opciones(prestada, elegida, etiqueta, columnas = 1, alto = 72.dp, alElegir = elegir) }
        }
    }
}
