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
        .put("version", 2)
        .put("ultimo_id", ultimoId)
        .put("nombre_ella", nombreElla)
        .put("nombre_yo", nombreYo)
        .put(
            "cuentas",
            lista(cuentas) {
                JSONObject()
                    .put("id", it.id)
                    .put("nombre", it.nombre)
                    .put("tipo", it.tipo.name)
                    .put("dueno", it.dueno.name)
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
    if (raiz.has("app")) throw Aviso("Esa copia es de Cuentas Claras Individual, no de esta app")
    if (!raiz.has("version") || !raiz.has("gastos")) {
        throw Aviso("Ese archivo no es una copia de Cuentas Claras")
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

    val ultimoGuardado = raiz.optLong("ultimo_id")

    // La versión 1 tenía un solo saldo por persona: pasa a ser una cuenta
    // «Efectivo» de cada uno, con ids nuevos después de los que ya había.
    val viejas = mapOf("Ella" to ultimoGuardado + 1, "Yo" to ultimoGuardado + 2)
    val cuentas = if (version == 1) {
        listOf(
            Cuenta(viejas.getValue("Ella"), "Efectivo", TipoCuenta.Efectivo, Persona.Ella),
            Cuenta(viejas.getValue("Yo"), "Efectivo", TipoCuenta.Efectivo, Persona.Yo),
        )
    } else {
        lista(raiz, "cuentas") {
            Cuenta(
                it.getLong("id"), it.getString("nombre"), TipoCuenta.valueOf(it.getString("tipo")),
                Persona.valueOf(it.getString("dueno")),
            )
        }
    }

    /** En la versión 1 se guardaba la persona; ahora, el id de la cuenta. */
    fun JSONObject.cuenta(claveV2: String, claveV1: String = claveV2): Long =
        if (version == 1) {
            viejas[getString(claveV1)] ?: throw Aviso("Persona desconocida")
        } else {
            getLong(claveV2)
        }

    fun JSONObject.cuentaONula(clave: String): Long? = if (!has(clave) || isNull(clave)) null else cuenta(clave)

    return Libro(
        version = 2,
        ultimoId = if (version == 1) ultimoGuardado + 2 else ultimoGuardado,
        nombreElla = raiz.optString("nombre_ella", "Ella"),
        nombreYo = raiz.optString("nombre_yo", "Yo"),
        cuentas = cuentas,
        gastos = lista(raiz, "gastos") { g ->
            val salio = if (version == 1) {
                mapOf(viejas.getValue("Ella") to g.getLong("de_ella"), viejas.getValue("Yo") to g.getLong("mio"))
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
                it.getLong("id"), it.fecha(), it.cuenta("cuenta", "persona"),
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
            Ajuste(it.getLong("id"), it.fecha(), it.cuenta("cuenta", "persona"), it.getLong("monto"))
        },
        pases = lista(raiz, "pases") {
            Pase(it.getLong("id"), it.fecha(), it.cuenta("de"), it.cuenta("a"), it.getLong("monto"))
        },
    )
}
