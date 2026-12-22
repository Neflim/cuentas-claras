package io.github.neflim.cuentasclaras.nucleo

// El teclado grande de la pantalla «¿Cuánto?». Lo escrito se guarda sin
// puntos (`12500,5`) para que parsearMonto lo entienda tal cual.

const val TECLA_MILES = "000"
const val TECLA_COMA = ","
const val TECLA_BORRAR = "borrar"

/** Hasta 999.999.999.999: más que el tope por movimiento no hace falta. */
private const val MAX_CIFRAS = 12

/** Cómo queda [actual] después de tocar una tecla. Las que no tienen sentido no cambian nada. */
fun teclear(actual: String, tecla: String): String {
    if (tecla == TECLA_BORRAR) return actual.dropLast(1)
    if (tecla == TECLA_COMA) {
        return if (TECLA_COMA in actual) actual else actual.ifEmpty { "0" } + TECLA_COMA
    }
    if (tecla.isEmpty() || tecla.any { it !in '0'..'9' }) return actual
    if (TECLA_COMA in actual) {
        val centavos = actual.substringAfter(TECLA_COMA)
        return if (tecla.length + centavos.length > 2) actual else actual + tecla
    }
    val nuevo = (actual + tecla).trimStart('0')
    return if (nuevo.length > MAX_CIFRAS) actual else nuevo
}

/** Lo escrito con el teclado, como se muestra: `12500,5` → `$12.500,5`. */
fun montoEscrito(texto: String): String {
    val entero = texto.substringBefore(TECLA_COMA).ifEmpty { "0" }
    val conPuntos = entero.reversed().chunked(3).joinToString(".").reversed()
    val centavos = if (TECLA_COMA in texto) TECLA_COMA + texto.substringAfter(TECLA_COMA) else ""
    return "\$$conPuntos$centavos"
}

/** Un monto guardado, listo para seguir corrigiéndolo con el teclado. */
fun paraTeclado(centavos: Long): String = paraEditar(centavos).replace(".", "")
