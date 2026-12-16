package io.github.neflim.cuentasclaras

/** Configuración de la variante para dos personas. */
object Variante {
    const val ES_PAREJA = true
    const val CLAVE_ACTUALIZACION = "pareja"
    const val PREFIJO_ARCHIVO = "cuentas-claras"
    const val TITULO_ACERCA = "Cuentas Claras"
    const val DESCRIPCION_ACERCA =
        "Hecha en Kotlin con Jetpack Compose. Usa el mismo formato de datos que la versión de PC."
    const val AVISO_RESTAURAR =
        "Lo que está anotado en este teléfono se reemplaza por lo de la copia. " +
            "Sirve también con el datos.json de la versión de PC."
    const val ERROR_COPIA = "Ese archivo no es una copia de Cuentas Claras"
}
