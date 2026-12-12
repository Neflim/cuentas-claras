package io.github.neflim.cuentasclaras.nucleo

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import org.json.JSONArray
import org.json.JSONObject

// El archivo de datos. Los nombres de los campos son los mismos que usa la
// versión de PC, así un datos.json de una se puede abrir en la otra.

private val FECHA_HORA = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")

fun Libro.aJson(): String {
    fun base(id: Long, fecha: LocalDateTime) =
        JSONObject().put("id", id).put("fecha", fecha.format(FECHA_HORA))

    fun <T> lista(elementos: List<T>, convertir: (T) -> JSONObject) =
        JSONArray().also { a -> elementos.forEach { a.put(convertir(it)) } }

    fun oNulo(valor: Any?): Any = valor ?: JSONObject.NULL

    return JSONObject()
        .put("version", version)
        .put("ultimo_id", ultimoId)
        .put("nombre_ella", nombreElla)
        .put("nombre_yo", nombreYo)
        .put(
            "gastos",
            lista(gastos) {
                base(it.id, it.fecha)
                    .put("detalle", it.detalle)
                    .put("lugar", it.lugar)
                    .put("de_ella", it.deElla)
                    .put("mio", it.mio)
                    .put("prestado", it.prestado)
            },
        )
        .put(
            "ingresos",
            lista(ingresos) {
                base(it.id, it.fecha)
                    .put("persona", it.persona.name)
                    .put("tipo", it.tipo.name)
                    .put("monto", it.monto)
                    .put("nota", it.nota)
            },
        )
        .put(
            "deudas",
            lista(deudas) { d ->
                base(d.id, d.fecha)
                    .put("acreedor", d.acreedor)
                    .put("motivo", d.motivo)
                    .put("monto", d.monto)
                    .put("vence", oNulo(d.vence?.toString()))
                    .put("gasto_id", oNulo(d.gastoId))
                    .put("entro_a", oNulo(d.entroA?.name))
                    .put(
                        "pagos",
                        lista(d.pagos) {
                            base(it.id, it.fecha).put("monto", it.monto).put("de", it.de.name)
                        },
                    )
            },
        )
        .put(
            "ajustes",
            lista(ajustes) {
                base(it.id, it.fecha).put("persona", it.persona.name).put("monto", it.monto)
            },
        )
        .toString(2)
}

/** Lanza una excepción si el texto no es un archivo de datos válido. */
fun libroDesdeJson(texto: String): Libro {
    val raiz = JSONObject(texto)
    if (!raiz.has("version") || !raiz.has("gastos")) {
        throw Aviso("Ese archivo no es una copia de Cuentas Claras")
    }

    fun <T> lista(de: JSONObject, clave: String, leer: (JSONObject) -> T): List<T> {
        val a = de.optJSONArray(clave) ?: return emptyList()
        return List(a.length()) { leer(a.getJSONObject(it)) }
    }

    fun JSONObject.fecha() = LocalDateTime.parse(getString("fecha"))
    fun JSONObject.texto(clave: String) = if (isNull(clave)) null else getString(clave)
    fun JSONObject.persona(clave: String) = Persona.valueOf(getString(clave))

    return Libro(
        version = raiz.getInt("version"),
        ultimoId = raiz.optLong("ultimo_id"),
        nombreElla = raiz.optString("nombre_ella", "Ella"),
        nombreYo = raiz.optString("nombre_yo", "Yo"),
        gastos = lista(raiz, "gastos") {
            Gasto(
                it.getLong("id"), it.fecha(), it.getString("detalle"), it.getString("lugar"),
                it.getLong("de_ella"), it.getLong("mio"), it.getLong("prestado"),
            )
        },
        ingresos = lista(raiz, "ingresos") {
            Ingreso(
                it.getLong("id"), it.fecha(), it.persona("persona"),
                TipoIngreso.valueOf(it.getString("tipo")), it.getLong("monto"), it.getString("nota"),
            )
        },
        deudas = lista(raiz, "deudas") { d ->
            Deuda(
                id = d.getLong("id"),
                fecha = d.fecha(),
                acreedor = d.getString("acreedor"),
                motivo = d.getString("motivo"),
                monto = d.getLong("monto"),
                vence = d.texto("vence")?.let(LocalDate::parse),
                gastoId = if (d.isNull("gasto_id")) null else d.getLong("gasto_id"),
                entroA = d.texto("entro_a")?.let(Persona::valueOf),
                pagos = lista(d, "pagos") {
                    Pago(it.getLong("id"), it.fecha(), it.getLong("monto"), it.persona("de"))
                },
            )
        },
        ajustes = lista(raiz, "ajustes") {
            Ajuste(it.getLong("id"), it.fecha(), it.persona("persona"), it.getLong("monto"))
        },
    )
}
