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
import io.github.neflim.cuentasclaras.nucleo.Libro
import io.github.neflim.cuentasclaras.nucleo.Persona
import io.github.neflim.cuentasclaras.nucleo.TipoIngreso
import io.github.neflim.cuentasclaras.nucleo.corta
import io.github.neflim.cuentasclaras.nucleo.formatear
import io.github.neflim.cuentasclaras.nucleo.parsearMonto
import java.time.LocalDateTime

private data class Movimiento(
    val fecha: LocalDateTime,
    val que: Borrable,
    val persona: Persona,
    val nombre: String,
    val monto: Long,
)

/** Ingresos y diferencias de caja, del más nuevo al más viejo. */
private fun movimientos(libro: Libro): List<Movimiento> {
    val ingresos = libro.ingresos.map {
        val nombre = if (it.nota.isEmpty()) it.tipo.etiqueta else "${it.tipo.etiqueta} · ${it.nota}"
        Movimiento(it.fecha, Borrable(Borrable.Tipo.Ingreso, it.id), it.persona, nombre, it.monto)
    }
    val ajustes = libro.ajustes.map {
        val nombre = if (it.monto < 0) "Plata perdida" else "Sobrante"
        Movimiento(it.fecha, Borrable(Borrable.Tipo.Ajuste, it.id), it.persona, nombre, it.monto)
    }
    return (ingresos + ajustes).sortedByDescending { it.fecha }.take(60)
}

private fun diferencia(libro: Libro, persona: Persona, escrito: String): String {
    if (!libro.tienePlataCargada(persona)) return "La primera vez, lo que escribas queda como saldo inicial."
    val segunApp = libro.saldo(persona)
    if (escrito.isBlank()) return "Según la app tiene que haber ${formatear(segunApp)}"
    val contado = runCatching { parsearMonto(escrito) }.getOrElse { return it.message.orEmpty() }
    return when {
        contado == segunApp -> "Cuadra justo: ${formatear(contado)}"
        contado < segunApp -> "La app dice ${formatear(segunApp)}. Faltan ${formatear(segunApp - contado)}"
        else -> "La app dice ${formatear(segunApp)}. Sobran ${formatear(contado - segunApp)}"
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PantallaPlata(vm: CuentasViewModel) {
    val libro = vm.libro
    val f = vm.ingreso
    val c = vm.contar
    var eligiendoFecha by remember { mutableStateOf(false) }
    val personas = Persona.entries.map { it to libro.nombre(it) }
    val lista = movimientos(libro)

    Pagina {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (p in Persona.entries) {
                    val cargada = libro.tienePlataCargada(p)
                    val saldo = libro.saldo(p)
                    Tarjeta(Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Punto(colorDe(p))
                            Nota(libro.nombre(p))
                        }
                        Text(
                            if (cargada) formatear(saldo) else "—",
                            color = if (cargada && saldo < 0) Rojo else Texto,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
        item {
            Tarjeta {
                Titulo("Anotar plata que entró")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Selector(personas, f.persona) { f.persona = it }
                    Selector(TipoIngreso.entries.map { it to it.etiqueta }, f.tipo) { f.tipo = it }
                }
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
                Titulo("¿Cuadra la plata?")
                Nota("Contá lo que hay de verdad. Si falta, queda anotado como plata perdida.")
                Selector(personas, c.persona) { c.persona = it }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CampoMonto(c.contado, { c.contado = it }, "contado", Modifier.weight(1f), "Contá y escribí")
                    Boton("Guardar", { vm.contarPlata() })
                }
                Nota(diferencia(libro, c.persona, c.contado))
            }
        }
        item { Titulo("Movimientos", Modifier.padding(top = 8.dp)) }
        if (lista.isEmpty()) item { Nota("Todavía no hay ingresos anotados.") }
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
                Punto(colorDe(m.persona))
                Column(Modifier.weight(1f)) {
                    Text(m.nombre, fontSize = 14.sp)
                    Nota("${corta(m.fecha.toLocalDate())} · ${libro.nombre(m.persona)}")
                }
                Text(formatear(m.monto), color = if (m.monto < 0) Rojo else Verde, fontSize = 14.sp)
                BotonBorrar(vm.aConfirmar == m.que, { vm.aConfirmar = m.que }, { vm.borrar(m.que) })
            }
        }
    }

    if (eligiendoFecha) {
        ElegirFecha(f.fecha ?: vm.hoy, { f.fecha = it }, { eligiendoFecha = false }, "Hoy")
    }
}
