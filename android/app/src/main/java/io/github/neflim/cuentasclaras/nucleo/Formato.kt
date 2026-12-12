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

fun Libro.aJson(): String {
    fun base(id: Long, fecha: LocalDateTime) =
        JSONObject().put("id", id).put("fecha", fecha.format(FECHA_HORA))

    fun <T> lista(elementos: List<T>, convertir: (T) -> JSONObject) =
        JSONArray().also { a -> elementos.forEach { a.put(convertir(it)) } }

    fun oNulo(valor: Any?): Any = valor ?: JSONObject.NULL

    return JSONObject()
        .put("app", APP)
        .put("version", 2)
        .put("ultimo_id", ultimoId)
        .put(
            "cuentas",
            lista(cuentas) {
                JSONObject().put("id", it.id).put("nombre", it.nombre).put("tipo", it.tipo.name)
            },
        )
        .put(
            "gastos",
            lista(gastos) { g ->
                base(g.id, g.fecha)
                    .put("detalle", g.detalle)
                    .put("lugar", g.lugar)
                    .put(
                        "salio",
                        lista(g.salio.entries.toList()) { JSONObject().put("cuenta", it.key).put("monto", it.value) },
                    )
                    .put("prestado", g.prestado)
            },
        )
        .put(
            "ingresos",
            lista(ingresos) {
                base(it.id, it.fecha)
                    .put("cuenta", it.cuenta)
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
                    .put("entro_a", oNulo(d.entroA))
                    .put("tarjeta", oNulo(d.tarjeta))
                    .put("cuotas", d.cuotas)
                    .put("cuotas_previas", d.previas)
                    .put(
                        "pagos",
                        lista(d.pagos) {
                            base(it.id, it.fecha).put("monto", it.monto).put("de", it.de)
                        },
                    )
            },
        )
        .put(
            "ajustes",
            lista(ajustes) {
                base(it.id, it.fecha).put("cuenta", it.cuenta).put("monto", it.monto)
            },
        )
        .put(
            "pases",
            lista(pases) {
                base(it.id, it.fecha).put("de", it.de).put("a", it.a).put("monto", it.monto)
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
    val version = raiz.getInt("version")
    if (version > 2) throw Aviso("Esa copia es de una versión más nueva de la app: actualizala primero")

    fun <T> lista(de: JSONObject, clave: String, leer: (JSONObject) -> T): List<T> {
        val a = de.optJSONArray(clave) ?: return emptyList()
        return List(a.length()) { leer(a.getJSONObject(it)) }
    }

    fun JSONObject.fecha() = LocalDateTime.parse(getString("fecha"))
    fun JSONObject.texto(clave: String) = if (isNull(clave)) null else getString(clave)
    fun JSONObject.idONulo(clave: String) = if (!has(clave) || isNull(clave)) null else getLong(clave)

    var ultimoId = raiz.optLong("ultimo_id")

    // La versión 1 tenía tres lugares fijos: pasan a ser tres cuentas con esos nombres.
    val viejas = mutableMapOf<String, Long>()
    val cuentas = if (version == 1) {
        listOf(
            "Efectivo" to TipoCuenta.Efectivo,
            "Banco" to TipoCuenta.Banco,
            "Billetera" to TipoCuenta.Billetera,
        ).map { (clave, tipo) ->
            val id = ++ultimoId
            viejas[clave] = id
            Cuenta(id, tipo.etiqueta, tipo)
        }
    } else {
        lista(raiz, "cuentas") {
            Cuenta(it.getLong("id"), it.getString("nombre"), TipoCuenta.valueOf(it.getString("tipo")))
        }
    }

    /** En la versión 1 se guardaba el nombre del lugar; ahora, el id de la cuenta. */
    fun JSONObject.cuenta(clave: String): Long =
        if (version == 1) viejas[getString(clave)] ?: throw Aviso("Cuenta desconocida") else getLong(clave)

    fun JSONObject.cuentaONula(clave: String): Long? = if (!has(clave) || isNull(clave)) null else cuenta(clave)

    return Libro(
        version = 2,
        ultimoId = ultimoId,
        cuentas = cuentas,
        gastos = lista(raiz, "gastos") { g ->
            val salio = if (version == 1) {
                viejas.entries.associate { (clave, id) -> id to g.optLong(clave.lowercase()) }
            } else {
                lista(g, "salio") { it.getLong("cuenta") to it.getLong("monto") }.toMap()
            }
            Gasto(
                g.getLong("id"), g.fecha(), g.getString("detalle"), g.getString("lugar"),
                salio.filterValues { it != 0L }, g.getLong("prestado"),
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
                gastoId = d.idONulo("gasto_id"),
                entroA = d.cuentaONula("entro_a"),
                tarjeta = d.idONulo("tarjeta"),
                cuotas = d.optInt("cuotas", 1),
                previas = d.optInt("cuotas_previas", 0),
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
