package io.github.neflim.cuentasclaras.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.neflim.cuentasclaras.Borrable
import io.github.neflim.cuentasclaras.CuentasViewModel
import io.github.neflim.cuentasclaras.Variante
import io.github.neflim.cuentasclaras.conSaldoO
import io.github.neflim.cuentasclaras.nucleo.Cuenta
import io.github.neflim.cuentasclaras.nucleo.Libro
import io.github.neflim.cuentasclaras.nucleo.Persona
import io.github.neflim.cuentasclaras.nucleo.TipoCuenta
import io.github.neflim.cuentasclaras.nucleo.TipoIngreso
import io.github.neflim.cuentasclaras.nucleo.corta
import io.github.neflim.cuentasclaras.nucleo.formatear
import io.github.neflim.cuentasclaras.nucleo.parsearMonto
import java.time.LocalDateTime

private data class Movimiento(
    val fecha: LocalDateTime,
    val que: Borrable,
    val color: Color,
    val nombre: String,
    val donde: String,
    val monto: Long,
    val colorMonto: Color,
)

/** Ingresos, pases y diferencias de caja, del más nuevo al más viejo. */
private fun movimientos(libro: Libro): List<Movimiento> {
    fun entraOFalta(monto: Long) = if (monto < 0) Rojo else Verde
    fun nombre(id: Long) = libro.etiqueta(id)
    fun color(id: Long) = libro.cuenta(id)?.let { colorDe(it) } ?: Gris
    val ingresos = libro.ingresos.map {
        val que = if (it.nota.isEmpty()) it.tipo.etiqueta else "${it.tipo.etiqueta} · ${it.nota}"
        Movimiento(
            it.fecha, Borrable(Borrable.Tipo.Ingreso, it.id), color(it.cuenta),
            que, nombre(it.cuenta), it.monto, entraOFalta(it.monto),
        )
    }
    val ajustes = libro.ajustes.map {
        val que = if (it.monto < 0) "Plata perdida" else "Sobrante"
        Movimiento(
            it.fecha, Borrable(Borrable.Tipo.Ajuste, it.id), color(it.cuenta),
            que, nombre(it.cuenta), it.monto, entraOFalta(it.monto),
        )
    }
    val pases = libro.pases.map {
        Movimiento(
            it.fecha, Borrable(Borrable.Tipo.Pase, it.id), color(it.a),
            "Pase", "${nombre(it.de)} → ${nombre(it.a)}", it.monto, Gris,
        )
    }
    return (ingresos + ajustes + pases).sortedByDescending { it.fecha }.take(60)
}

private fun diferencia(libro: Libro, cuenta: Long, segunApp: Long, escrito: String): Pair<String, Color> {
    val sinInicio = !libro.tienePuntoDePartida(cuenta)
    if (escrito.isBlank()) {
        val texto = if (sinInicio && !libro.tienePlataCargada(cuenta)) {
            "La primera vez, lo que escribas queda como saldo inicial."
        } else {
            "Según la app tiene que haber ${formatear(segunApp)}"
        }
        return texto to Gris
    }
    val contado = runCatching { parsearMonto(escrito) }.getOrElse {
        return it.message.orEmpty() to Rojo
    }
    return when {
        contado == segunApp -> "Cuadra justo: ${formatear(contado)}" to Verde
        contado > segunApp && sinInicio -> "Queda como saldo inicial: ahora hay ${formatear(contado)}" to Gris
        contado < segunApp -> "La app dice ${formatear(segunApp)}. Faltan ${formatear(segunApp - contado)}" to Rojo
        else -> "La app dice ${formatear(segunApp)}. Sobran ${formatear(contado - segunApp)}" to Gris
    }
}

@Composable
fun PantallaPlata(vm: CuentasViewModel) {
    val libro = vm.libro
    val f = vm.ingreso
    val c = vm.contar
    val p = vm.pase
    var eligiendoFecha by remember { mutableStateOf(false) }
    val saldos = remember(libro) { libro.saldos() }
    val cuentas = remember(libro) { libro.opcionesConSaldo() }
    val lista = remember(libro) { movimientos(libro) }

    Pagina {
        item { TusCuentas(vm, saldos) }
        item {
            Tarjeta {
                Titulo("Anotar plata que entró")
                Selector(TipoIngreso.entries.map { it to it.etiqueta }, f.tipo) { f.tipo = it }
                Nota("Entró a")
                Opciones(cuentas, libro.conSaldoO(f.cuenta), "ingreso-a") { f.cuenta = it }
                CampoMonto(f.monto, { f.monto = it }, "ingreso-monto", Modifier.fillMaxWidth(), "¿Cuánto?")
                VistaPrevia(f.monto)
                Campo(f.nota, { f.nota = it }, "Nota (opcional)", "ingreso-nota", Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Boton(f.fecha?.let { corta(it) } ?: "Hoy", { eligiendoFecha = true })
                    BotonPrincipal("Anotar ingreso", { vm.anotarIngreso() }, Modifier.weight(1f))
                }
            }
        }
        if (cuentas.size > 1) {
            item {
                Tarjeta {
                    Titulo("Pasar plata")
                    Nota(
                        if (Variante.ES_PAREJA) {
                            "Sacaron del cajero, cargaron la billetera, se pasaron plata entre ustedes… No cuenta como gasto."
                        } else {
                            "Sacaste del cajero, cargaste la billetera… No cuenta como gasto."
                        },
                    )
                    Nota("De")
                    Opciones(cuentas, libro.conSaldoO(p.de), "pase-de") { p.de = it }
                    Nota("A")
                    Opciones(cuentas, vm.paseA(libro, p), "pase-a") { p.a = it }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CampoMonto(p.monto, { p.monto = it }, "pase-monto", Modifier.weight(1f), "¿Cuánto?")
                        Boton("Pasar", { vm.pasarPlata() })
                    }
                    VistaPrevia(p.monto)
                }
            }
        }
        item {
            Tarjeta {
                val cuenta = libro.conSaldoO(c.cuenta)
                val segunApp = saldos[cuenta] ?: 0L
                val (textoDif, colorDif) = diferencia(libro, cuenta, segunApp, c.contado)
                Titulo("¿Cuadra la plata?")
                Nota("Contá lo que hay de verdad. Si falta, queda anotado como plata perdida.")
                Opciones(cuentas, cuenta, "contar") { c.cuenta = it }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CampoMonto(c.contado, { c.contado = it }, "contado", Modifier.weight(1f), "Contá y escribí")
                    Boton("Guardar", { vm.contarPlata() })
                }
                Nota(textoDif, color = colorDif)
            }
        }
        item { Titulo("Movimientos", Modifier.padding(top = 8.dp)) }
        if (lista.isEmpty()) item { Nota("Todavía no hay movimientos.") }
        items(lista, key = { "${it.que.tipo}-${it.que.id}" }) { m ->
            val forma = RoundedCornerShape(14.dp)
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(forma)
                    .background(Panel)
                    .border(1.dp, Color(0xFF222222), forma)
                    .padding(start = 14.dp, top = 8.dp, end = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Punto(m.color)
                Column(Modifier.weight(1f)) {
                    Text(m.nombre, fontSize = 14.sp)
                    Nota("${corta(m.fecha.toLocalDate())} · ${m.donde}")
                }
                Text(formatear(m.monto), color = m.colorMonto, fontSize = 14.sp)
                BotonBorrar(vm.aConfirmar == m.que, { vm.aConfirmar = m.que }, { vm.borrar(m.que) })
            }
        }
    }

    if (eligiendoFecha) {
        ElegirFecha(f.fecha ?: vm.hoy, { f.fecha = it }, { eligiendoFecha = false }, "Hoy")
    }
}

/** Las cuentas (por persona en pareja, o todas juntas en individual) y el formulario de edición. */
@Composable
private fun TusCuentas(vm: CuentasViewModel, saldos: Map<Long, Long>) {
    val libro = vm.libro
    val f = vm.cuenta
    if (Variante.ES_PAREJA) {
        Column {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (p in Persona.entries) {
                    val cuentasPersona = libro.cuentas.filter { it.dueno == p }.sortedBy { it.esTarjeta }
                    val conPlata = cuentasPersona.filter { !it.esTarjeta && libro.tienePlataCargada(it.id) }
                    val cargada = conPlata.isNotEmpty()
                    val saldo = conPlata.sumOf { saldos[it.id] ?: 0L }
                    Tarjeta(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Punto(colorDe(p))
                            Nota(libro.nombre(p))
                        }
                        Text(
                            if (cargada) formatear(saldo) else "—",
                            color = if (cargada && saldo < 0) Rojo else Texto,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        for (cuenta in cuentasPersona) {
                            FilaCuenta(vm, cuenta, saldos)
                        }
                    }
                }
            }
            if (!f.abierto) {
                Boton("+ Agregar cuenta", { vm.nuevaCuenta() }, Modifier.fillMaxWidth().padding(top = 8.dp))
            } else {
                Tarjeta(Modifier.padding(top = 8.dp)) {
                    FormularioCuenta(vm)
                }
            }
        }
    } else {
        val conPlata = libro.cuentasConSaldo.filter { libro.tienePlataCargada(it.id) }
        val cargadas = conPlata.isNotEmpty()
        val total = conPlata.sumOf { saldos[it.id] ?: 0L }
        Tarjeta {
            Nota("Tenés en total")
            Text(
                if (cargadas) formatear(total) else "—",
                color = if (cargadas && total < 0) Rojo else Texto,
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
            )
            for (cuenta in libro.cuentasConSaldo + libro.tarjetas) {
                FilaCuenta(vm, cuenta, saldos)
            }
            if (!f.abierto) {
                Boton("+ Agregar cuenta", { vm.nuevaCuenta() }, Modifier.fillMaxWidth())
            } else {
                FormularioCuenta(vm)
            }
        }
    }
}

@Composable
private fun FormularioCuenta(vm: CuentasViewModel) {
    val libro = vm.libro
    val f = vm.cuenta
    Titulo(
        if (f.editando == null) "Nueva cuenta" else "Cambiar cuenta",
        if (Variante.ES_PAREJA) Modifier else Modifier.padding(top = 6.dp),
    )
    Campo(
        f.nombre, { f.nombre = it }, "Nombre (ej. Mercado Pago, Ualá, Visa)", "cuenta-nombre",
        Modifier.fillMaxWidth(), mayusculas = KeyboardCapitalization.Words,
    )
    if (Variante.ES_PAREJA) {
        Nota("¿De quién es?")
        Opciones(Persona.entries.map { Opcion(it, libro.nombre(it), colorDe(it)) }, f.dueno, "cuenta-dueno") {
            f.dueno = it
        }
    }
    Opciones(
        TipoCuenta.entries.map { Opcion(it, it.etiqueta, if (Variante.ES_PAREJA) null else colorDe(it)) },
        f.tipo,
        "cuenta-tipo",
    ) { f.tipo = it }
    if (f.tipo == TipoCuenta.Tarjeta) {
        Nota(
            if (Variante.ES_PAREJA) {
                "Lo que se compre con la tarjeta queda en Deudas, en las cuotas que elijan."
            } else {
                "Lo que compres con la tarjeta queda en Deudas, en las cuotas que elijas."
            },
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Boton("Cancelar", { f.cerrar() })
        val editando = f.editando
        if (editando != null) {
            val que = Borrable(Borrable.Tipo.Cuenta, editando)
            BotonBorrar(vm.aConfirmar == que, { vm.aConfirmar = que }, { vm.borrar(que) })
        }
        BotonPrincipal("Guardar", { vm.guardarCuenta() }, Modifier.weight(1f))
    }
}

@Composable
private fun FilaCuenta(vm: CuentasViewModel, cuenta: Cuenta, saldos: Map<Long, Long>) {
    val libro = vm.libro
    val (texto, color) = if (cuenta.esTarjeta) {
        val debe = libro.deudaDeTarjeta(cuenta.id)
        val verbo = if (Variante.ES_PAREJA) "Deben" else "Debés"
        (if (debe > 0) "$verbo ${formatear(debe)}" else "Sin deuda") to (if (debe > 0) Ambar else Gris)
    } else {
        val cargada = libro.tienePlataCargada(cuenta.id)
        val saldo = saldos[cuenta.id] ?: 0L
        (if (cargada) formatear(saldo) else "sin cargar") to when {
            !cargada -> Gris
            saldo < 0 -> Rojo
            else -> Texto
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (Variante.ES_PAREJA) {
            Column(Modifier.weight(1f)) {
                Text(cuenta.nombre, fontSize = 13.sp, maxLines = 1)
                Text(texto, color = color, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        } else {
            Punto(colorDe(cuenta))
            Text(cuenta.nombre, Modifier.weight(1f), fontSize = 14.sp, maxLines = 1)
            Text(texto, color = color, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
        BotonIcono(Iconos.Lapiz, "Cambiar ${cuenta.nombre}") { vm.editarCuenta(cuenta.id) }
    }
}
