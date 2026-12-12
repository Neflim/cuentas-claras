package io.github.neflim.cuentasclaras.nucleo

import java.time.LocalDateTime

// Todos los movimientos en un CSV que Excel abre directo.

private val NUMERO = Regex("-[0-9]+(\\.[0-9]+)?")

fun csv(libro: Libro): String {
    fun monto(c: Long) = if (c == 0L) "" else formatear(c).replace("$", "").replace(".", "")
    fun en(persona: Persona, propia: Persona, c: Long) = if (persona == propia) monto(c) else ""

    // Fecha, y después: movimiento, detalle, lugar, de ella, mío, prestado, total.
    val filas = mutableListOf<Pair<LocalDateTime, List<String>>>()
    for (g in libro.gastos) {
        filas += g.fecha to listOf(
            "Gasto", g.detalle, g.lugar, monto(g.deElla), monto(g.mio), monto(g.prestado), monto(g.total),
        )
    }
    for (i in libro.ingresos) {
        filas += i.fecha to listOf(
            i.tipo.etiqueta, i.nota, "",
            en(i.persona, Persona.Ella, i.monto), en(i.persona, Persona.Yo, i.monto), "", monto(i.monto),
        )
    }
    for (d in libro.deudas) {
        for (p in d.pagos) {
            filas += p.fecha to listOf(
                "Pago de deuda", d.motivo, d.acreedor,
                en(p.de, Persona.Ella, p.monto), en(p.de, Persona.Yo, p.monto), "", monto(p.monto),
            )
        }
    }
    for (a in libro.ajustes) {
        filas += a.fecha to listOf(
            if (a.monto < 0) "Plata perdida" else "Sobrante", "", "",
            en(a.persona, Persona.Ella, a.monto), en(a.persona, Persona.Yo, a.monto), "", monto(a.monto),
        )
    }

    // Un texto que empieza con = + - @ Excel lo tomaría como fórmula.
    fun celda(texto: String): String {
        val esFormula = texto.startsWith('=') || texto.startsWith('+') || texto.startsWith('@') ||
            (texto.startsWith('-') && !NUMERO.matches(texto) && ',' !in texto)
        val prefijo = if (esFormula) "'" else ""
        return "\"$prefijo${texto.replace("\"", "\"\"")}\""
    }

    val salida = StringBuilder(
        "﻿Fecha;Hora;Movimiento;Detalle;Dónde / a quién;" +
            "${libro.nombreElla};${libro.nombreYo};Prestado;Total\r\n",
    )
    for ((fecha, columnas) in filas.sortedBy { it.first }) {
        salida.append(completa(fecha.toLocalDate())).append(';').append(hora(fecha)).append(';')
        salida.append(columnas.joinToString(";") { celda(it) }).append("\r\n")
    }
    return salida.toString()
}
