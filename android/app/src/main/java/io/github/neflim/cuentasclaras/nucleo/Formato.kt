package io.github.neflim.cuentasclaras.nucleo

import io.github.neflim.cuentasclaras.Variante
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import org.json.JSONArray
import org.json.JSONObject

// El archivo de datos: un único JSON.
// En la variante pareja los nombres de los campos son los mismos que usa la versión de PC.

/** Distingue los archivos de la versión individual de los de la versión para dos personas. */
private const val APP_INDIVIDUAL = "cuentas-claras-individual"

private val FECHA_HORA = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")

fun Libro.aJson(): String {
    fun base(id: Long, fecha: LocalDateTime) =
        JSONObject().put("id", id).put("fecha", fecha.format(FECHA_HORA))

    fun <T> lista(elementos: List<T>, convertir: (T) -> JSONObject) =
        JSONArray().also { a -> elementos.forEach { a.put(convertir(it)) } }

    fun oNulo(valor: Any?): Any = valor ?: JSONObject.NULL

    val raiz = JSONObject()
    if (!Variante.ES_PAREJA) {
        raiz.put("app", APP_INDIVIDUAL)
    }
    raiz.put("version", 2)
    raiz.put("ultimo_id", ultimoId)
    if (Variante.ES_PAREJA) {
        raiz.put("nombre_ella", nombreElla)
        raiz.put("nombre_yo", nombreYo)
    }
    return raiz
        .put(
            "cuentas",
            lista(cuentas) { c ->
                JSONObject()
                    .put("id", c.id)
                    .put("nombre", c.nombre)
                    .put("tipo", c.tipo.name)
                    .apply { if (Variante.ES_PAREJA) put("dueno", c.dueno.name) }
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
    if (Variante.ES_PAREJA) {
        if (raiz.has("app")) throw Aviso("Esa copia es de Cuentas Claras Individual, no de esta app")
        if (!raiz.has("version") || !raiz.has("gastos")) {
            throw Aviso(Variante.ERROR_COPIA)
        }
    } else {
        if (raiz.optString("app") != APP_INDIVIDUAL || !raiz.has("version")) {
            throw Aviso(Variante.ERROR_COPIA)
        }
    }
    val version = raiz.getInt("version")
    if (version < 1) throw Aviso(Variante.ERROR_COPIA)
    if (version > 2) throw Aviso("Esa copia es de una versión más nueva de la app: actualizala primero")

    fun <T> lista(de: JSONObject, clave: String, leer: (JSONObject) -> T): List<T> {
        val a = de.optJSONArray(clave) ?: return emptyList()
        return List(a.length()) { leer(a.getJSONObject(it)) }
    }

    fun JSONObject.fecha() = LocalDateTime.parse(getString("fecha"))
    fun JSONObject.texto(clave: String) = if (isNull(clave)) null else getString(clave)
    fun JSONObject.idONulo(clave: String) = if (!has(clave) || isNull(clave)) null else getLong(clave)

    var ultimoId = raiz.optLong("ultimo_id")
    if (version == 1) {
        // Evita chocar con ids existentes aunque ultimo_id haya quedado bajo.
        val idsExistentes = listOf("gastos", "ingresos", "ajustes", "pases").flatMap { clave ->
            lista(raiz, clave) { it.optLong("id") }
        } + lista(raiz, "deudas") { d ->
            listOf(d.optLong("id")) + lista(d, "pagos") { it.optLong("id") }
        }.flatten()
        val maximo = idsExistentes.maxOrNull() ?: 0L
        if (maximo > ultimoId) ultimoId = maximo
    }

    val viejas = mutableMapOf<String, Long>()
    val cuentas = if (version == 1) {
        if (Variante.ES_PAREJA) {
            val idElla = ++ultimoId
            val idYo = ++ultimoId
            viejas["Ella"] = idElla
            viejas["Yo"] = idYo
            listOf(
                Cuenta(idElla, "Efectivo", TipoCuenta.Efectivo, Persona.Ella),
                Cuenta(idYo, "Efectivo", TipoCuenta.Efectivo, Persona.Yo),
            )
        } else {
            listOf(
                "Efectivo" to TipoCuenta.Efectivo,
                "Banco" to TipoCuenta.Banco,
                "Billetera" to TipoCuenta.Billetera,
            ).map { (clave, tipo) ->
                val id = ++ultimoId
                viejas[clave] = id
                Cuenta(id, tipo.etiqueta, tipo)
            }
        }
    } else {
        lista(raiz, "cuentas") {
            Cuenta(
                id = it.getLong("id"),
                nombre = it.getString("nombre"),
                tipo = TipoCuenta.valueOf(it.getString("tipo")),
                dueno = if (Variante.ES_PAREJA) Persona.valueOf(it.getString("dueno")) else Persona.Yo,
            )
        }
    }

    if (cuentas.none { !it.esTarjeta }) {
        throw Aviso("El archivo no tiene ninguna cuenta con saldo")
    }

    fun JSONObject.cuenta(claveV2: String, claveV1: String = claveV2): Long =
        if (version == 1) {
            val clave = if (Variante.ES_PAREJA) claveV1 else claveV2
            viejas[getString(clave)] ?: throw Aviso(
                if (Variante.ES_PAREJA) "Persona desconocida" else "Cuenta desconocida",
            )
        } else {
            getLong(claveV2)
        }

    fun JSONObject.cuentaONula(clave: String): Long? = if (!has(clave) || isNull(clave)) null else cuenta(clave)

    val gastos = lista(raiz, "gastos") { g ->
        val salio = if (version == 1) {
            if (Variante.ES_PAREJA) {
                mapOf(viejas.getValue("Ella") to g.getLong("de_ella"), viejas.getValue("Yo") to g.getLong("mio"))
            } else {
                viejas.entries.associate { (clave, id) -> id to g.optLong(clave.lowercase()) }
            }
        } else {
            lista(g, "salio") { it.getLong("cuenta") to it.getLong("monto") }.toMap()
        }
        Gasto(
            g.getLong("id"), g.fecha(), g.getString("detalle"), g.getString("lugar"),
            salio.filterValues { it != 0L }, g.getLong("prestado"),
        )
    }
    val ingresos = lista(raiz, "ingresos") {
        Ingreso(
            it.getLong("id"), it.fecha(), it.cuenta("cuenta", "persona"),
            TipoIngreso.valueOf(it.getString("tipo")), it.getLong("monto"), it.getString("nota"),
        )
    }
    val deudas = lista(raiz, "deudas") { d ->
        val cuotas = d.optInt("cuotas", 1).coerceAtLeast(1)
        val previas = d.optInt("cuotas_previas", 0).coerceIn(0, cuotas - 1)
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
            cuotas = cuotas,
            previas = previas,
            pagos = lista(d, "pagos") {
                Pago(it.getLong("id"), it.fecha(), it.getLong("monto"), it.cuenta("de"))
            },
        )
    }
    val ajustes = lista(raiz, "ajustes") {
        Ajuste(it.getLong("id"), it.fecha(), it.cuenta("cuenta", "persona"), it.getLong("monto"))
    }
    val pases = lista(raiz, "pases") {
        Pase(it.getLong("id"), it.fecha(), it.cuenta("de"), it.cuenta("a"), it.getLong("monto"))
    }

    val maxId = sequenceOf(
        cuentas.maxOfOrNull { it.id } ?: 0L,
        gastos.maxOfOrNull { it.id } ?: 0L,
        ingresos.maxOfOrNull { it.id } ?: 0L,
        deudas.maxOfOrNull { d -> maxOf(d.id, d.pagos.maxOfOrNull { it.id } ?: 0L) } ?: 0L,
        ajustes.maxOfOrNull { it.id } ?: 0L,
        pases.maxOfOrNull { it.id } ?: 0L,
    ).max()

    return Libro(
        version = 2,
        ultimoId = maxOf(ultimoId, maxId),
        nombreElla = if (Variante.ES_PAREJA) raiz.optString("nombre_ella", "Ella") else "Ella",
        nombreYo = if (Variante.ES_PAREJA) raiz.optString("nombre_yo", "Yo") else "Yo",
        cuentas = cuentas,
        gastos = gastos,
        ingresos = ingresos,
        deudas = deudas,
        ajustes = ajustes,
        pases = pases,
    )
}
