package io.github.neflim.cuentasclaras.nucleo

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import org.json.JSONArray
import org.json.JSONObject

// El archivo de datos: un único JSON.

/** Distingue estos archivos de los de la versión para dos personas. */
private const val APP = "cuentas-claras-individual"

private val FECHA_HORA = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")

private val Cuenta.clave: String get() = name.lowercase()

fun Libro.aJson(): String {
    fun base(id: Long, fecha: LocalDateTime) =
        JSONObject().put("id", id).put("fecha", fecha.format(FECHA_HORA))

    fun <T> lista(elementos: List<T>, convertir: (T) -> JSONObject) =
        JSONArray().also { a -> elementos.forEach { a.put(convertir(it)) } }

    fun oNulo(valor: Any?): Any = valor ?: JSONObject.NULL

    return JSONObject()
        .put("app", APP)
        .put("version", version)
        .put("ultimo_id", ultimoId)
        .put(
            "gastos",
            lista(gastos) { g ->
                base(g.id, g.fecha)
                    .put("detalle", g.detalle)
                    .put("lugar", g.lugar)
                    .also { o -> Cuenta.entries.forEach { o.put(it.clave, g.de(it)) } }
                    .put("prestado", g.prestado)
            },
        )
        .put(
            "ingresos",
            lista(ingresos) {
                base(it.id, it.fecha)
                    .put("cuenta", it.cuenta.name)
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
                base(it.id, it.fecha).put("cuenta", it.cuenta.name).put("monto", it.monto)
            },
        )
        .put(
            "pases",
            lista(pases) {
                base(it.id, it.fecha).put("de", it.de.name).put("a", it.a.name).put("monto", it.monto)
            },
        )
        .toString(2)
}

/** Lanza una excepción si el texto no es un archivo de datos válido. */
fun libroDesdeJson(texto: String): Libro {
    val raiz = JSONObject(texto)
    if (raiz.optString("app") != APP || !raiz.has("version")) {
        throw Aviso("Ese archivo no es una copia de esta app")
    }

    fun <T> lista(de: JSONObject, clave: String, leer: (JSONObject) -> T): List<T> {
        val a = de.optJSONArray(clave) ?: return emptyList()
        return List(a.length()) { leer(a.getJSONObject(it)) }
    }

    fun JSONObject.fecha() = LocalDateTime.parse(getString("fecha"))
    fun JSONObject.texto(clave: String) = if (isNull(clave)) null else getString(clave)
    fun JSONObject.cuenta(clave: String) = Cuenta.valueOf(getString(clave))

    return Libro(
        version = raiz.getInt("version"),
        ultimoId = raiz.optLong("ultimo_id"),
        gastos = lista(raiz, "gastos") { g ->
            Gasto(
                g.getLong("id"), g.fecha(), g.getString("detalle"), g.getString("lugar"),
                Cuenta.entries.associateWith { g.optLong(it.clave) }.filterValues { it > 0 },
                g.getLong("prestado"),
            )
        },
        ingresos = lista(raiz, "ingresos") {
            Ingreso(
                it.getLong("id"), it.fecha(), it.cuenta("cuenta"),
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
                entroA = d.texto("entro_a")?.let(Cuenta::valueOf),
                pagos = lista(d, "pagos") {
                    Pago(it.getLong("id"), it.fecha(), it.getLong("monto"), it.cuenta("de"))
                },
            )
        },
        ajustes = lista(raiz, "ajustes") {
            Ajuste(it.getLong("id"), it.fecha(), it.cuenta("cuenta"), it.getLong("monto"))
        },
        pases = lista(raiz, "pases") {
            Pase(it.getLong("id"), it.fecha(), it.cuenta("de"), it.cuenta("a"), it.getLong("monto"))
        },
    )
}
