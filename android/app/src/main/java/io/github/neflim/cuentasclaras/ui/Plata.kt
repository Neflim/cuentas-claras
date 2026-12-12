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

private fun diferencia(libro: Libro, cuenta: Long, escrito: String): String {
    if (!libro.tienePlataCargada(cuenta)) return "La primera vez, lo que escribas queda como saldo inicial."
    val segunApp = libro.saldo(cuenta)
    if (escrito.isBlank()) return "Según la app tiene que haber ${formatear(segunApp)}"
    val contado = runCatching { parsearMonto(escrito) }.getOrElse { return it.message.orEmpty() }
    return when {
        contado == segunApp -> "Cuadra justo: ${formatear(contado)}"
        contado < segunApp -> "La app dice ${formatear(segunApp)}. Faltan ${formatear(segunApp - contado)}"
        else -> "La app dice ${formatear(segunApp)}. Sobran ${formatear(contado - segunApp)}"
    }
}

@Composable
fun PantallaPlata(vm: CuentasViewModel) {
    val libro = vm.libro
    val f = vm.ingreso
    val c = vm.contar
    val p = vm.pase
    var eligiendoFecha by remember { mutableStateOf(false) }
    val cuentas = libro.opcionesConSaldo()
    val lista = movimientos(libro)

    Pagina {
        item { TusCuentas(vm) }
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
                    Nota("Sacaron del cajero, cargaron la billetera, se pasaron plata entre ustedes… No cuenta como gasto.")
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
                Nota(diferencia(libro, cuenta, c.contado))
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

/** Lo de cada uno con sus cuentas, y el formulario para agregar o cambiar cuentas. */
@Composable
private fun TusCuentas(vm: CuentasViewModel) {
    val libro = vm.libro
    val f = vm.cuenta
    Column {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (p in Persona.entries) {
                val cargada = libro.personaCargada(p)
                val saldo = libro.saldoDe(p)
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
                    // Primero las que tienen saldo; las tarjetas al final.
                    for (cuenta in libro.cuentas.filter { it.dueno == p }.sortedBy { it.esTarjeta }) {
                        FilaCuenta(vm, cuenta)
                    }
                }
            }
        }
        if (!f.abierto) {
            Boton("+ Agregar cuenta", { vm.nuevaCuenta() }, Modifier.fillMaxWidth().padding(top = 8.dp))
        } else {
            Tarjeta(Modifier.padding(top = 8.dp)) {
                Titulo(if (f.editando == null) "Nueva cuenta" else "Cambiar cuenta")
                Campo(
                    f.nombre, { f.nombre = it }, "Nombre (ej. Mercado Pago, Ualá, Visa)", "cuenta-nombre",
                    Modifier.fillMaxWidth(), mayusculas = KeyboardCapitalization.Words,
                )
                Nota("¿De quién es?")
                Opciones(Persona.entries.map { Opcion(it, libro.nombre(it), colorDe(it)) }, f.dueno, "cuenta-dueno") {
                    f.dueno = it
                }
                Opciones(
                    TipoCuenta.entries.map { Opcion(it, it.etiqueta) },
                    f.tipo,
                    "cuenta-tipo",
                ) { f.tipo = it }
                if (f.tipo == TipoCuenta.Tarjeta) {
                    Nota("Lo que se compre con la tarjeta queda en Deudas, en las cuotas que elijan.")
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
        }
    }
}

@Composable
private fun FilaCuenta(vm: CuentasViewModel, cuenta: Cuenta) {
    val libro = vm.libro
    val (texto, color) = if (cuenta.esTarjeta) {
        val debe = libro.deudaDeTarjeta(cuenta.id)
        (if (debe > 0) "Deben ${formatear(debe)}" else "Sin deuda") to (if (debe > 0) Ambar else Gris)
    } else {
        val cargada = libro.tienePlataCargada(cuenta.id)
        val saldo = libro.saldo(cuenta.id)
        (if (cargada) formatear(saldo) else "sin cargar") to when {
            !cargada -> Gris
            saldo < 0 -> Rojo
            else -> Texto
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            Text(cuenta.nombre, fontSize = 13.sp, maxLines = 1)
            Text(texto, color = color, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
        BotonIcono(Iconos.Lapiz, "Cambiar ${cuenta.nombre}") { vm.editarCuenta(cuenta.id) }
    }
}
