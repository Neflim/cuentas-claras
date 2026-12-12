package io.github.neflim.cuentasclaras.nucleo

import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.LocalDate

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
            throw Aviso("Ese archivo no es una copia de Cuentas Claras")
        }
        if (archivo.exists()) {
            respaldos.mkdirs()
            archivo.copyTo(File(respaldos, "antes-de-restaurar-${System.currentTimeMillis()}.json"), true)
        }
        escribir(libro)
        return libro
    }

    /** Una copia por día, tomada antes del primer cambio de ese día. */
    private fun respaldarDelDia() {
        if (!archivo.exists()) return
        respaldos.mkdirs()
        val copia = File(respaldos, "datos-${LocalDate.now()}.json")
        if (!copia.exists()) archivo.copyTo(copia)
    }

    /** Escribe aparte y recién ahí reemplaza, así un corte no deja los datos por la mitad. */
    private fun escribir(libro: Libro) {
        carpeta.mkdirs()
        val temporal = File(carpeta, "datos.json.tmp")
        FileOutputStream(temporal).use {
            it.write(libro.aJson().toByteArray())
            it.fd.sync()
        }
        Files.move(
            temporal.toPath(),
            archivo.toPath(),
            StandardCopyOption.REPLACE_EXISTING,
            StandardCopyOption.ATOMIC_MOVE,
        )
    }
}
