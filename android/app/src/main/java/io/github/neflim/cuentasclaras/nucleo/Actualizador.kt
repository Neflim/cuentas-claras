package io.github.neflim.cuentasclaras.nucleo

import org.json.JSONException
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

const val URL_PAGINA = "https://cuentas-claras-f2x.pages.dev"
private const val URL_VERSIONES = "$URL_PAGINA/versiones.json"
private const val PREFIJO_RELEASE = "https://github.com/Neflim/cuentas-claras/releases/download/"

/** Una versión más nueva disponible para esta variante («pareja» o «individual»). */
data class ActualizacionDisponible(val version: String, val url: String)

/** `0.2.2-build.18` → `0.2.2`. */
fun versionCorta(version: String): String =
    version.trim().trimStart('v', 'V').substringBefore('-').substringBefore('+').trim()

/** Compara versiones tipo `0.2.2` o `v0.2.2-build.18`. */
fun esVersionMasNueva(remota: String, local: String): Boolean {
    val r = parsearPartes(remota) ?: return false
    val l = parsearPartes(local) ?: return false
    val largo = maxOf(r.size, l.size)
    for (i in 0 until largo) {
        val vr = r.getOrElse(i) { 0 }
        val vl = l.getOrElse(i) { 0 }
        if (vr != vl) return vr > vl
    }
    return false
}

private fun parsearPartes(version: String): List<Int>? {
    val limpia = versionCorta(version)
    if (limpia.isEmpty()) return null
    val partes = limpia.split('.').map { it.toIntOrNull() ?: return null }
    return partes.takeIf { it.isNotEmpty() }
}

/** Lee `versiones.json` para la variante elegida («pareja» o «individual»). */
fun leerActualizacion(json: String, clave: String, versionActual: String): ActualizacionDisponible? {
    val raiz = try {
        JSONObject(json)
    } catch (_: JSONException) {
        return null
    }
    val entrada = raiz.optJSONObject(clave) ?: return null
    val version = versionCorta(entrada.optString("version"))
    if (version.isEmpty() || !esVersionMasNueva(version, versionActual)) return null

    val archivo = entrada.optString("archivo").trim()
    val urlDirecta = entrada.optString("url_directa").trim()
    val url = when {
        archivo.startsWith("descargas/") && archivo.endsWith(".apk") -> "$URL_PAGINA/$archivo"
        urlDirecta.startsWith(PREFIJO_RELEASE) && urlDirecta.endsWith(".apk") -> urlDirecta
        else -> URL_PAGINA
    }
    return ActualizacionDisponible(version, url)
}

/** Consulta `versiones.json` por HTTPS (solo cuando el usuario toca «Buscar actualizaciones»). */
fun consultarActualizacion(clave: String, versionActual: String): Result<ActualizacionDisponible?> = runCatching {
    val conexion = (URL(URL_VERSIONES).openConnection() as HttpURLConnection).apply {
        connectTimeout = 8000
        readTimeout = 8000
        requestMethod = "GET"
    }
    try {
        if (conexion.responseCode !in 200..299) {
            error("HTTP ${conexion.responseCode}")
        }
        val texto = conexion.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        leerActualizacion(texto, clave, versionActual)
    } finally {
        conexion.disconnect()
    }
}
