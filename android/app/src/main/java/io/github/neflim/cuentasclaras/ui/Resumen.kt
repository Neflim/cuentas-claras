package io.github.neflim.cuentasclaras.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.neflim.cuentasclaras.CuentasViewModel
import io.github.neflim.cuentasclaras.Periodo
import io.github.neflim.cuentasclaras.Variante
import io.github.neflim.cuentasclaras.nucleo.Persona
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

@Composable
fun PantallaResumen(vm: CuentasViewModel) {
    val libro = vm.libro
    val (desde, hasta) = remember(vm.periodo, vm.hoy, vm.atras) { rango(vm.periodo, vm.hoy, vm.atras) }
    val r = remember(libro, desde, hasta) { libro.resumen(desde, hasta) }
    val antes = remember(libro, vm.periodo, vm.hoy, vm.atras) {
        val (antesDesde, antesHasta) = rango(vm.periodo, vm.hoy, vm.atras + 1)
        libro.resumen(antesDesde, antesHasta).total
    }
    val compras = remember(libro, desde, hasta) {
        libro.gastos
            .filter { it.fecha.toLocalDate() in desde..hasta }
            .sortedByDescending { it.fecha }
            .map { libro.movimientoDe(it) }
    }
    val semanal = vm.periodo == Periodo.Semana
    val nombre = when {
        semanal && vm.atras == 0 -> "Esta semana"
        semanal && vm.atras == 1 -> "La semana pasada"
        semanal -> "Del ${corta(desde).drop(4)} al ${corta(hasta).drop(4)}"
        vm.atras == 0 -> "Este mes"
        else -> nombreMes(desde).replaceFirstChar { it.uppercase() }
    }
    val anterior = if (semanal) "la semana anterior" else "el mes anterior"
    val diferencia = r.total - antes
    val comparacion = when {
        antes == 0L -> ""
        diferencia == 0L -> "Igual que $anterior"
        diferencia > 0 -> "${formatear(diferencia)} más que $anterior"
        else -> "${formatear(-diferencia)} menos que $anterior"
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 20.dp, bottom = 96.dp)) {
        item {
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Opciones(listOf(Opcion(Periodo.Semana, "Por semana"), Opcion(Periodo.Mes, "Por mes")), vm.periodo, "periodo") {
                    vm.periodo = it
                    vm.atras = 0
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("$nombre ${segun("gastaste", "gastaron")}", fontSize = 18.sp)
                        Text(
                            formatear(r.total),
                            fontSize = 44.sp,
                            lineHeight = 50.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-1.2).sp,
                            maxLines = 1,
                        )
                        if (comparacion.isNotEmpty()) Nota(comparacion)
                    }
                }
                Grafico(r, semanal, vm.hoy)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Boton(if (semanal) "Semana anterior" else "Mes anterior", { vm.atras = minOf(vm.atras + 1, 600) }, Modifier.weight(1f))
                    if (vm.atras > 0) {
                        Boton(if (semanal) "Semana siguiente" else "Mes siguiente", { vm.atras -= 1 }, Modifier.weight(1f))
                    }
                }
                if (Variante.ES_PAREJA) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        DePersona(Persona.Ella, libro.nombreElla, r.deElla, Modifier.weight(1f))
                        DePersona(Persona.Yo, libro.nombreYo, r.mio, Modifier.weight(1f))
                    }
                }
                val deDonde = libro.cuentas.map { libro.etiqueta(it.id) to (r.porCuenta[it.id] ?: 0L) }
                    .plus("Plata prestada" to r.prestado)
                    .filter { it.second > 0 }
                    .sortedByDescending { it.second }
                if (deDonde.isNotEmpty()) {
                    Panel(espacio = 12.dp) {
                        Titulo("De dónde salió")
                        for ((cuenta, monto) in deDonde) Renglon(cuenta, formatear(monto))
                    }
                }
                Panel(espacio = 12.dp) {
                    if (Variante.ES_PAREJA) {
                        Renglon("Le entró a ${libro.nombreElla}", formatear(r.ingresosElla))
                        Renglon("Le entró a ${libro.nombreYo}", formatear(r.ingresosYo))
                    } else {
                        Renglon("Te entró", formatear(r.ingresos))
                    }
                    if (r.perdido > 0) Renglon("Plata que faltaba", formatear(r.perdido), alerta = true)
                }
                Titulo("En qué se fue", Modifier.padding(top = 8.dp))
                if (compras.isEmpty()) Parrafo("No hay gastos anotados.", color = paleta.suave)
            }
        }
        items(compras, key = { it.que.id }) { FilaMovimiento(vm, it) }
    }
}

@Composable
private fun Renglon(nombre: String, valor: String, alerta: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(nombre, Modifier.weight(1f), fontSize = 17.sp, lineHeight = 22.sp)
        Text(
            valor,
            color = if (alerta) paleta.alerta else paleta.texto,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.End,
        )
    }
}

@Composable
private fun DePersona(persona: Persona, nombre: String, monto: Long, modifier: Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(paleta.de(persona))
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(nombre, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        Text(formatear(monto), fontSize = 21.sp, fontWeight = FontWeight.Bold, maxLines = 1)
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
    val alto = 110f
    val maximo = maxOf(r.porDia.maxOfOrNull { it.second } ?: 0L, 1L)
    Panel {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(if (semanal) 8.dp else 2.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            for ((dia, monto) in r.porDia) {
                val altura = if (monto == 0L) 4f else maxOf(alto * (monto.toFloat() / maximo), 6f)
                val etiqueta = when {
                    semanal && dia == hoy -> "Hoy"
                    semanal -> corta(dia).take(3).replaceFirstChar { it.uppercase() }
                    dia.dayOfMonth == 1 || dia.dayOfMonth % 5 == 0 -> dia.dayOfMonth.toString()
                    else -> " "
                }
                Column(
                    Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (semanal) {
                        Text(if (monto > 0) compacto(monto) else " ", color = paleta.suave, fontSize = 14.sp, maxLines = 1, softWrap = false)
                    }
                    Box(
                        Modifier
                            .widthIn(max = 44.dp)
                            .fillMaxWidth()
                            .height(altura.dp)
                            .clip(RoundedCornerShape(if (semanal) 8.dp else 3.dp))
                            .background(
                                when {
                                    monto == 0L -> paleta.vacio
                                    dia == hoy -> paleta.barraHoy
                                    else -> paleta.barra
                                },
                            ),
                    )
                    Text(
                        etiqueta,
                        Modifier.wrapContentWidth(unbounded = true),
                        color = paleta.suave,
                        fontSize = 14.sp,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}
