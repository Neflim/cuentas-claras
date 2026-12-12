package io.github.neflim.cuentasclaras.nucleo

import java.util.Locale
import kotlin.math.abs

// La plata se guarda en centavos (Long) para que las sumas den exactas.

/** Tope por movimiento: un billón de pesos. Evita errores de tipeo y desbordes. */
private const val MAXIMO = 100_000_000_000_000L

/**
 * Entiende lo que uno escribe a mano: `10000`, `10.000`, `10mil`, `10 mil`,
 * `10k`, `$ 6.500,50`, `10.50`, `1,5 mil`. Vacío vale cero.
 */
fun parsearMonto(texto: String): Long {
    var t = texto.trim().lowercase(Locale.ROOT).filterNot { it.isWhitespace() || it == '$' }
    if (t.isEmpty()) return 0

    var multiplicador = 1L
    for (sufijo in listOf("mil", "k")) {
        if (t.endsWith(sufijo)) {
            t = t.dropLast(sufijo.length)
            multiplicador = 1000
            break
        }
    }

    val noEntiendo = "No entiendo el monto «${texto.trim()}»"
    fun soloDigitos(s: String) = s.all { it in '0'..'9' }

    // Muchos teclados numéricos tienen punto y no coma: un solo punto con una o
    // dos cifras detrás son centavos (10.50). Con tres cifras son miles (10.500).
    // Con «mil» también vale: 1.5mil = 1500.
    val punto = t.indexOf('.')
    val cifrasDetras = t.length - punto - 1
    val decimal = if (multiplicador > 1) cifrasDetras in 0..2 else cifrasDetras in 1..2
    if (punto >= 0 && ',' !in t && t.count { it == '.' } == 1 && decimal) {
        t = t.replaceFirst('.', ',')
    }

    val enteroConPuntos = t.substringBefore(',')
    val decimales = t.substringAfter(',', "")

    // Los puntos separan miles: tienen que ir de a tres cifras.
    val grupos = enteroConPuntos.split('.')
    val milesBien = grupos.size == 1 ||
        (grupos[0].length in 1..3 && grupos.drop(1).all { it.length == 3 })
    if (!milesBien) throw Aviso("$noEntiendo. Para los centavos usá coma")

    val entero = grupos.joinToString("")
    if (entero.isEmpty() || !soloDigitos(entero) || decimales.length > 2 || !soloDigitos(decimales)) {
        throw Aviso(noEntiendo)
    }

    val pesos = entero.toLongOrNull() ?: throw Aviso(noEntiendo)
    val demasiado = "Ese monto es demasiado grande"
    if (pesos > MAXIMO / 100) throw Aviso(demasiado)
    val centavos = pesos * 100 + decimales.padEnd(2, '0').toLong()
    if (centavos > MAXIMO / multiplicador) throw Aviso(demasiado)
    return centavos * multiplicador
}

/** `1234550` → `$12.345,50`. Los centavos solo aparecen si no son cero. */
fun formatear(centavos: Long): String {
    val signo = if (centavos < 0) "-" else ""
    val valor = abs(centavos)
    val pesos = (valor / 100).toString().reversed().chunked(3).joinToString(".").reversed()
    val resto = valor % 100
    return if (resto == 0L) {
        "$signo\$$pesos"
    } else {
        "$signo\$$pesos,${resto.toString().padStart(2, '0')}"
    }
}

/** Para volver a cargar un monto en un campo de texto. */
fun paraEditar(centavos: Long): String =
    if (centavos == 0L) "" else formatear(centavos).replace("$", "")
