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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.neflim.cuentasclaras.Borrable
import io.github.neflim.cuentasclaras.CuentasViewModel
import io.github.neflim.cuentasclaras.nucleo.Cuenta
import io.github.neflim.cuentasclaras.nucleo.Libro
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
    val ingresos = libro.ingresos.map {
        val nombre = if (it.nota.isEmpty()) it.tipo.etiqueta else "${it.tipo.etiqueta} · ${it.nota}"
        Movimiento(
            it.fecha, Borrable(Borrable.Tipo.Ingreso, it.id), colorDe(it.cuenta),
            nombre, it.cuenta.etiqueta, it.monto, entraOFalta(it.monto),
        )
    }
    val ajustes = libro.ajustes.map {
        val nombre = if (it.monto < 0) "Plata perdida" else "Sobrante"
        Movimiento(
            it.fecha, Borrable(Borrable.Tipo.Ajuste, it.id), colorDe(it.cuenta),
            nombre, it.cuenta.etiqueta, it.monto, entraOFalta(it.monto),
        )
    }
    val pases = libro.pases.map {
        Movimiento(
            it.fecha, Borrable(Borrable.Tipo.Pase, it.id), colorDe(it.a),
            "Pase", "${it.de.corta} → ${it.a.corta}", it.monto, Gris,
        )
    }
    return (ingresos + ajustes + pases).sortedByDescending { it.fecha }.take(60)
}

private fun diferencia(libro: Libro, cuenta: Cuenta, escrito: String): String {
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
    val cuentas = Cuenta.entries.map { it to it.corta }
    val lista = movimientos(libro)

    Pagina {
        item {
            Tarjeta {
                Nota("Tenés en total")
                val cargadas = Cuenta.entries.any { libro.tienePlataCargada(it) }
                Text(
                    if (cargadas) formatear(libro.total) else "—",
                    color = if (cargadas && libro.total < 0) Rojo else Texto,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                )
                for (cuenta in Cuenta.entries) {
                    val cargada = libro.tienePlataCargada(cuenta)
                    val saldo = libro.saldo(cuenta)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Punto(colorDe(cuenta))
                        Text(cuenta.etiqueta, Modifier.weight(1f), fontSize = 14.sp)
                        Text(
                            if (cargada) formatear(saldo) else "sin cargar",
                            color = when {
                                !cargada -> Gris
                                saldo < 0 -> Rojo
                                else -> Texto
                            },
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
        item {
            Tarjeta {
                Titulo("Anotar plata que entró")
                Selector(TipoIngreso.entries.map { it to it.etiqueta }, f.tipo) { f.tipo = it }
                Nota("Entró a")
                Selector(cuentas, f.cuenta) { f.cuenta = it }
                CampoMonto(f.monto, { f.monto = it }, "ingreso-monto", Modifier.fillMaxWidth(), "¿Cuánto?")
                VistaPrevia(f.monto)
                Campo(f.nota, { f.nota = it }, "Nota (opcional)", "ingreso-nota", Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Boton(f.fecha?.let { corta(it) } ?: "Hoy", { eligiendoFecha = true })
                    BotonPrincipal("Anotar ingreso", { vm.anotarIngreso() }, Modifier.weight(1f))
                }
            }
        }
        item {
            Tarjeta {
                Titulo("Pasar plata")
                Nota("Sacaste del cajero, cargaste la billetera… No cuenta como gasto.")
                Nota("De")
                Selector(cuentas, p.de) { p.de = it }
                Nota("A")
                Selector(cuentas, p.a) { p.a = it }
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
        item {
            Tarjeta {
                Titulo("¿Cuadra la plata?")
                Nota("Contá lo que hay de verdad. Si falta, queda anotado como plata perdida.")
                Selector(cuentas, c.cuenta) { c.cuenta = it }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CampoMonto(c.contado, { c.contado = it }, "contado", Modifier.weight(1f), "Contá y escribí")
                    Boton("Guardar", { vm.contarPlata() })
                }
                Nota(diferencia(libro, c.cuenta, c.contado))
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
