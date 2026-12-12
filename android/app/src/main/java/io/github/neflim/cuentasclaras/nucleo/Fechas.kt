package io.github.neflim.cuentasclaras.nucleo

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

// Fechas como se usan acá: día/mes/año y en español.

private val DIAS = listOf("lun", "mar", "mié", "jue", "vie", "sáb", "dom")
private val MESES = listOf(
    "enero", "febrero", "marzo", "abril", "mayo", "junio",
    "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre",
)

private fun dos(n: Int) = n.toString().padStart(2, '0')

/** Sin fracciones de segundo, como se guarda en el archivo. */
fun ahora(): LocalDateTime = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS)

/** `sáb 12/12` */
fun corta(f: LocalDate): String = "${DIAS[f.dayOfWeek.value - 1]} ${dos(f.dayOfMonth)}/${dos(f.monthValue)}"

/** `12/12/2026` */
fun completa(f: LocalDate): String = "${dos(f.dayOfMonth)}/${dos(f.monthValue)}/${f.year}"

/** `13:35` */
fun hora(f: LocalDateTime): String = "${dos(f.hour)}:${dos(f.minute)}"

fun nombreMes(f: LocalDate): String = "${MESES[f.monthValue - 1]} ${f.year}"

/** Semana de lunes a domingo que contiene `dia`. */
fun semana(dia: LocalDate): Pair<LocalDate, LocalDate> {
    val lunes = dia.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    return lunes to lunes.plusDays(6)
}

fun mes(dia: LocalDate): Pair<LocalDate, LocalDate> =
    dia.withDayOfMonth(1) to dia.withDayOfMonth(dia.lengthOfMonth())

enum class Urgencia { Vencida, Pronto, Tranqui }

/** Cuánto falta para pagar, y si ya es urgente. */
fun vencimiento(vence: LocalDate, hoy: LocalDate): Pair<String, Urgencia> {
    val dias = ChronoUnit.DAYS.between(hoy, vence)
    val fecha = corta(vence)
    return when {
        dias <= -2 -> "Venció hace ${-dias} días ($fecha)" to Urgencia.Vencida
        dias == -1L -> "Venció ayer ($fecha)" to Urgencia.Vencida
        dias == 0L -> "Vence hoy" to Urgencia.Pronto
        dias == 1L -> "Vence mañana ($fecha)" to Urgencia.Pronto
        dias <= 7 -> "Vence en $dias días ($fecha)" to Urgencia.Pronto
        else -> "Vence el ${completa(vence)}" to Urgencia.Tranqui
    }
}
