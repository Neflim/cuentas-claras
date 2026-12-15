package io.github.neflim.cuentasclaras.nucleo

import io.github.neflim.cuentasclaras.Variante
import java.io.File
import java.io.FileOutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.LocalDate

private const val MAX_RESPALDOS_DIARIOS = 60
private const val MAX_RESPALDOS_RESTAURAR = 10

/** Guarda todo en un único archivo JSON dentro de la carpeta privada de la app. */
class Almacen(private val carpeta: File) {
    private val archivo = File(carpeta, "datos.json")
    private val respaldos = File(carpeta, "respaldos")

    /** Si el archivo está dañado lanza [Aviso] y no lo toca. */
    fun cargar(): Libro {
        if (!archivo.exists()) return Libro()
        return try {
            libroDesdeJson(archivo.readText())
        } catch (e: Exception) {
            throw Aviso("El archivo de datos está dañado. No se modificó.")
        }
    }

    fun guardar(libro: Libro) {
        respaldarDelDia()
        escribir(libro)
    }

    /** Reemplaza todo por una copia elegida por la persona, guardando antes lo que había. */
    fun restaurar(texto: String): Libro {
        val libro = try {
            libroDesdeJson(texto)
        } catch (e: Aviso) {
            throw e
        } catch (e: Exception) {
            throw Aviso(Variante.ERROR_COPIA)
        }
        if (archivo.exists()) {
            respaldos.mkdirs()
            archivo.copyTo(File(respaldos, "antes-de-restaurar-${System.currentTimeMillis()}.json"), true)
            podarRespaldos("antes-de-restaurar-", MAX_RESPALDOS_RESTAURAR)
        }
        escribir(libro)
        return libro
    }

    /** Una copia por día, tomada antes del primer cambio de ese día. */
    private fun respaldarDelDia() {
        if (!archivo.exists()) return
        respaldos.mkdirs()
        val copia = File(respaldos, "datos-${LocalDate.now()}.json")
        if (!copia.exists()) {
            archivo.copyTo(copia)
            podarRespaldos("datos-", MAX_RESPALDOS_DIARIOS)
        }
    }

    internal fun podarRespaldos(prefijo: String, maximo: Int) {
        val archivos = respaldos.listFiles { f ->
            f.isFile && f.name.startsWith(prefijo) && f.name.endsWith(".json")
        } ?: return
        if (archivos.size <= maximo) return
        archivos.sortBy { it.name }
        for (i in 0 until archivos.size - maximo) {
            archivos[i].delete()
        }
    }

    /** Escribe aparte y recién ahí reemplaza, así un corte no deja los datos por la mitad. */
    private fun escribir(libro: Libro) {
        carpeta.mkdirs()
        val temporal = File(carpeta, "datos.json.tmp")
        FileOutputStream(temporal).use {
            it.write(libro.aJson().toByteArray())
            it.fd.sync()
        }
        try {
            Files.move(
                temporal.toPath(),
                archivo.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(temporal.toPath(), archivo.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }
}
