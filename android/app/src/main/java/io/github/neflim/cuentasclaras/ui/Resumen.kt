package io.github.neflim.cuentasclaras.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.neflim.cuentasclaras.CuentasViewModel
import io.github.neflim.cuentasclaras.Periodo
import io.github.neflim.cuentasclaras.Variante
import io.github.neflim.cuentasclaras.nucleo.Resumen
import io.github.neflim.cuentasclaras.nucleo.corta
import io.github.neflim.cuentasclaras.nucleo.formatear
import io.github.neflim.cuentasclaras.nucleo.mes
import io.github.neflim.cuentasclaras.nucleo.nombreMes
import io.github.neflim.cuentasclaras.nucleo.semana
import java.time.LocalDate

private fun rango(periodo: Periodo, hoy: LocalDate, atras: Int): Pair<LocalDate, LocalDate> =
    when (periodo) {
        Periodo.Semana -> semana(hoy.minusWeeks(atras.toLong()))
        Periodo.Mes -> mes(hoy.minusMonths(atras.toLong()))
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PantallaResumen(vm: CuentasViewModel) {
    val libro = vm.libro
    val (desde, hasta) = remember(vm.periodo, vm.hoy, vm.atras) { rango(vm.periodo, vm.hoy, vm.atras) }
    val r = remember(libro, desde, hasta) { libro.resumen(desde, hasta) }
    val antes = remember(libro, vm.periodo, vm.hoy, vm.atras) {
        val (antesDesde, antesHasta) = rango(vm.periodo, vm.hoy, vm.atras + 1)
        libro.resumen(antesDesde, antesHasta).total
    }
    val deudasPorGasto = remember(libro) { libro.deudasPorGasto() }

    val nombrePeriodo = when (vm.periodo) {
        Periodo.Semana -> "${corta(desde)} – ${corta(hasta)}"
        Periodo.Mes -> nombreMes(desde)
    }
    val anterior = if (vm.periodo == Periodo.Semana) "la semana anterior" else "el mes anterior"
    val diferencia = r.total - antes
    val comparacion = when {
        antes == 0L -> ""
        diferencia == 0L -> "Igual que $anterior"
        diferencia > 0 -> "${formatear(diferencia)} más que $anterior"
        else -> "${formatear(-diferencia)} menos que $anterior"
    }
    val compras = remember(libro, desde, hasta) {
        libro.gastos
            .filter { it.fecha.toLocalDate() in desde..hasta }
            .sortedByDescending { it.fecha }
    }

    Pagina {
        item {
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Selector(listOf(Periodo.Semana to "Semana", Periodo.Mes to "Mes"), vm.periodo) {
                    vm.periodo = it
                    vm.atras = 0
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BotonIcono(Iconos.Anterior, "Período anterior") { vm.atras = minOf(vm.atras + 1, 600) }
                    Text(nombrePeriodo, fontSize = 13.sp)
                    BotonIcono(Iconos.Siguiente, "Período siguiente") { vm.atras = maxOf(vm.atras - 1, 0) }
                }
                Nota("Gastaste")
                Text(formatear(r.total), fontSize = 34.sp, fontWeight = FontWeight.Bold)
                if (comparacion.isNotEmpty()) Nota(comparacion)
            }
        }
        item {
            if (Variante.ES_PAREJA) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Parte(Rosa, libro.nombreElla, r.deElla, Modifier.weight(1f))
                        Parte(Celeste, libro.nombreYo, r.mio, Modifier.weight(1f))
                        Parte(Ambar, "Prestada", r.prestado, Modifier.weight(1f))
                    }
                    val porCuenta = libro.cuentas.mapNotNull { c ->
                        val monto = r.porCuenta[c.id] ?: 0L
                        if (monto > 0L) Triple(colorDe(c), libro.etiqueta(c.id), monto) else null
                    }
                    if (porCuenta.isNotEmpty()) {
                        FlowRow(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            for ((color, nombre, monto) in porCuenta) {
                                Chip(color, "$nombre ${formatear(monto)}")
                            }
                        }
                    }
                }
            } else {
                val partes = libro.cuentas.filter { (r.porCuenta[it.id] ?: 0L) > 0 }
                    .map { Triple(colorDe(it), it.nombre, r.porCuenta.getValue(it.id)) } +
                    listOfNotNull(if (r.prestado > 0) Triple(Ambar, "Prestada", r.prestado) else null)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (fila in partes.chunked(2)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for ((color, nombre, monto) in fila) {
                                Parte(color, nombre, monto, Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
        item { Grafico(r, vm.periodo == Periodo.Semana, vm.hoy) }
        item {
            Tarjeta {
                if (Variante.ES_PAREJA) {
                    Nota(
                        "Entró: ${libro.nombreElla} ${formatear(r.ingresosElla)} · " +
                            "${libro.nombreYo} ${formatear(r.ingresosYo)}",
                    )
                } else {
                    Nota("Entró: ${formatear(r.ingresos)}")
                }
                Nota("Plata perdida: ${formatear(r.perdido)}", color = if (r.perdido > 0) Rojo else Gris)
            }
        }
        if (compras.isEmpty()) item { Nota("No hay compras anotadas en este período.") }
        items(compras, key = { it.id }) { FilaGasto(vm, it, deudasPorGasto[it.id]) }
    }
}

@Composable
private fun Parte(color: Color, nombre: String, monto: Long, modifier: Modifier) {
    Tarjeta(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Punto(color)
            Nota(nombre)
        }
        Titulo(formatear(monto))
    }
}

/** Montos cortos para que entren arriba de una barra: `950`, `16k`, `1,2M`. */
private fun compacto(centavos: Long): String {
    val pesos = centavos / 100.0
    fun corto(v: Double) = "%.1f".format(java.util.Locale.ROOT, v).removeSuffix(".0").replace('.', ',')
    return when {
        pesos >= 1_000_000 -> corto(pesos / 1_000_000) + "M"
        pesos >= 1_000 -> corto(pesos / 1_000) + "k"
        else -> corto(pesos)
    }
}

/** Una barra por día. */
@Composable
private fun Grafico(r: Resumen, semanal: Boolean, hoy: LocalDate) {
    val alto = 90f
    val maximo = maxOf(r.porDia.maxOfOrNull { it.second } ?: 0L, 1L)
    Tarjeta {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(if (semanal) 6.dp else 2.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            for ((dia, monto) in r.porDia) {
                val altura = if (monto == 0L) 2f else maxOf(alto * (monto.toFloat() / maximo), 4f)
                val etiqueta = when {
                    semanal -> corta(dia).take(3)
                    dia.dayOfMonth == 1 || dia.dayOfMonth % 5 == 0 -> dia.dayOfMonth.toString()
                    else -> " "
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (semanal) {
                        Text(if (monto > 0) compacto(monto) else " ", color = Gris, fontSize = 11.sp, maxLines = 1)
                    }
                    Box(
                        Modifier
                            .widthIn(max = 34.dp)
                            .fillMaxWidth()
                            .height(altura.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(
                                when {
                                    monto == 0L -> Borde
                                    dia == hoy -> Ambar
                                    else -> Violeta
                                },
                            ),
                    )
                    Text(
                        etiqueta,
                        Modifier.wrapContentWidth(unbounded = true),
                        color = Gris,
                        fontSize = 10.sp,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}
