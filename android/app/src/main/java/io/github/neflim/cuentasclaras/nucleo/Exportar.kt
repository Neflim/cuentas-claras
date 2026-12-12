package io.github.neflim.cuentasclaras.nucleo

import java.time.LocalDateTime

// Todos los movimientos en un CSV que Excel abre directo.

private val NUMERO = Regex("-[0-9]+(\\.[0-9]+)?")

fun csv(libro: Libro): String {
    fun monto(c: Long) = if (c == 0L) "" else formatear(c).replace("$", "").replace(".", "")

    /** Una columna por cuenta, con el monto solo en la que corresponde. */
    fun en(cuenta: Cuenta, c: Long) = Cuenta.entries.map { if (it == cuenta) monto(c) else "" }

    // Fecha, y después: movimiento, detalle, lugar, una por cuenta, prestado, total.
    val filas = mutableListOf<Pair<LocalDateTime, List<String>>>()
    for (g in libro.gastos) {
        filas += g.fecha to listOf("Gasto", g.detalle, g.lugar) +
            Cuenta.entries.map { monto(g.de(it)) } + listOf(monto(g.prestado), monto(g.total))
    }
    for (i in libro.ingresos) {
        filas += i.fecha to listOf(i.tipo.etiqueta, i.nota, "") + en(i.cuenta, i.monto) + listOf("", monto(i.monto))
    }
    for (d in libro.deudas) {
        for (p in d.pagos) {
            filas += p.fecha to listOf("Pago de deuda", d.motivo, d.acreedor) +
                en(p.de, p.monto) + listOf("", monto(p.monto))
        }
    }
    for (a in libro.ajustes) {
        val que = if (a.monto < 0) "Plata perdida" else "Sobrante"
        filas += a.fecha to listOf(que, "", "") + en(a.cuenta, a.monto) + listOf("", monto(a.monto))
    }
    for (p in libro.pases) {
        // Resta en la cuenta de donde salió y suma en la otra.
        filas += p.fecha to listOf("Pase", "${p.de.etiqueta} a ${p.a.etiqueta}", "") +
            Cuenta.entries.map {
                when (it) {
                    p.de -> monto(-p.monto)
                    p.a -> monto(p.monto)
                    else -> ""
                }
            } + listOf("", "")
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
            "${Cuenta.entries.joinToString(";") { it.etiqueta }};Prestado;Total\r\n",
    )
    for ((fecha, columnas) in filas.sortedBy { it.first }) {
        salida.append(completa(fecha.toLocalDate())).append(';').append(hora(fecha)).append(';')
        salida.append(columnas.joinToString(";") { celda(it) }).append("\r\n")
    }
    return salida.toString()
}
