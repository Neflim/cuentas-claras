package io.github.neflim.cuentasclaras.nucleo

import io.github.neflim.cuentasclaras.Variante
import java.time.LocalDateTime

// Todos los movimientos en un CSV que Excel abre directo.

private val NUMERO_NEGATIVO = Regex("-[0-9]+(,[0-9]{1,2})?")

fun csv(libro: Libro): String {
    fun monto(c: Long) = if (c == 0L) "" else formatear(c).replace("$", "").replace(".", "")
    val cuentas = libro.cuentas

    /** Una columna por cuenta, con el monto solo en las que corresponde. */
    fun columnas(montos: Map<Long, Long>) = cuentas.map { monto(montos[it.id] ?: 0) }

    val deudasPorGasto = libro.deudasPorGasto()

    // Fecha, y después: movimiento, detalle, lugar, una por cuenta, prestado, total.
    val filas = mutableListOf<Pair<LocalDateTime, List<String>>>()
    for (g in libro.gastos) {
        val deuda = deudasPorGasto[g.id]
        val detalle = if (deuda != null && deuda.enCuotas) "${g.detalle} (${deuda.cuotas} cuotas)" else g.detalle
        filas += g.fecha to listOf("Gasto", detalle, g.lugar) +
            columnas(g.salio) + listOf(monto(g.prestado), monto(g.total))
    }
    for (i in libro.ingresos) {
        filas += i.fecha to listOf(i.tipo.etiqueta, i.nota, "") +
            columnas(mapOf(i.cuenta to i.monto)) + listOf("", monto(i.monto))
    }
    for (d in libro.deudas) {
        val entroA = d.entroA
        if (entroA != null) {
            filas += d.fecha to listOf("Préstamo", d.motivo, d.acreedor) +
                columnas(mapOf(entroA to d.monto)) + listOf("", monto(d.monto))
        }
        for (p in d.pagos) {
            filas += p.fecha to listOf("Pago de deuda", d.motivo, d.acreedor) +
                columnas(mapOf(p.de to p.monto)) + listOf("", monto(p.monto))
        }
    }
    for (a in libro.ajustes) {
        val que = if (a.monto < 0) "Plata perdida" else "Sobrante"
        filas += a.fecha to listOf(que, "", "") + columnas(mapOf(a.cuenta to a.monto)) + listOf("", monto(a.monto))
    }
    for (p in libro.pases) {
        // Resta en la cuenta de donde salió y suma en la otra.
        val de = libro.etiqueta(p.de)
        val a = libro.etiqueta(p.a)
        filas += p.fecha to listOf("Pase", "$de a $a", "") +
            columnas(mapOf(p.de to -p.monto, p.a to p.monto)) + listOf("", "")
    }

    // Un texto que empieza con = + - @ (o control) Excel lo tomaría como fórmula.
    fun celda(texto: String): String {
        val esFormula = texto.startsWith('=') ||
            texto.startsWith('+') ||
            texto.startsWith('@') ||
            texto.startsWith('\t') ||
            texto.startsWith('\r') ||
            (texto.startsWith('-') && !NUMERO_NEGATIVO.matches(texto))
        val prefijo = if (esFormula) "'" else ""
        return "\"$prefijo${texto.replace("\"", "\"\"")}\""
    }

    val encabezado = listOf("Fecha", "Hora", "Movimiento", "Detalle", "Dónde / a quién") +
        cuentas.map { c ->
            celda(if (Variante.ES_PAREJA) "${c.nombre} (${libro.nombre(c.dueno)})" else c.nombre)
        } + listOf("Prestado", "Total")
    // El primer carácter (BOM) le avisa a Excel que el archivo está en UTF-8.
    val salida = StringBuilder("\uFEFF").append(encabezado.joinToString(";")).append("\r\n")
    for ((fecha, fila) in filas.sortedBy { it.first }) {
        salida.append(completa(fecha.toLocalDate())).append(';').append(hora(fecha)).append(';')
        salida.append(fila.joinToString(";") { celda(it) }).append("\r\n")
    }
    return salida.toString()
}
