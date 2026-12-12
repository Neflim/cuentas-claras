package io.github.neflim.cuentasclaras

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import io.github.neflim.cuentasclaras.nucleo.Almacen
import io.github.neflim.cuentasclaras.nucleo.Aviso
import io.github.neflim.cuentasclaras.nucleo.Cuenta
import io.github.neflim.cuentasclaras.nucleo.DatosGasto
import io.github.neflim.cuentasclaras.nucleo.Libro
import io.github.neflim.cuentasclaras.nucleo.TipoIngreso
import io.github.neflim.cuentasclaras.nucleo.aJson
import io.github.neflim.cuentasclaras.nucleo.ahora
import io.github.neflim.cuentasclaras.nucleo.csv
import io.github.neflim.cuentasclaras.nucleo.formatear
import io.github.neflim.cuentasclaras.nucleo.paraEditar
import io.github.neflim.cuentasclaras.nucleo.parsearMonto
import io.github.neflim.cuentasclaras.widget.actualizarWidgets
import java.time.LocalDate
import java.time.LocalTime

enum class Pantalla { Anotar, Resumen, Plata, Deudas, Ajustes }

enum class Periodo { Semana, Mes }

/** Lo que se puede borrar. Borrar pide un segundo toque de confirmación. */
data class Borrable(val tipo: Tipo, val id: Long) {
    enum class Tipo { Gasto, Ingreso, Ajuste, Pago, Deuda, Pase }
}

/** Mensaje del último movimiento. `momento` distingue dos iguales seguidos. */
data class Mensaje(val texto: String, val error: Boolean, val momento: Long = System.nanoTime())

class FormGasto {
    var detalle by mutableStateOf("")
    var lugar by mutableStateOf("")
    /** Lo escrito para cada cuenta. */
    val montos = mutableStateMapOf<Cuenta, String>()
    fun monto(cuenta: Cuenta): String = montos[cuenta].orEmpty()

    var prestado by mutableStateOf("")
    var acreedor by mutableStateOf("")
    var vence by mutableStateOf<LocalDate?>(null)

    /** `null` significa hoy / ahora. */
    var fecha by mutableStateOf<LocalDate?>(null)
    var hora by mutableStateOf<LocalTime?>(null)

    /** Gasto que se está corrigiendo, si hay uno. */
    var editando by mutableStateOf<Long?>(null)

    fun limpiar() {
        detalle = ""
        lugar = ""
        montos.clear()
        prestado = ""
        acreedor = ""
        vence = null
        fecha = null
        hora = null
        editando = null
    }
}

class FormIngreso {
    var cuenta by mutableStateOf(Cuenta.Banco)
    var tipo by mutableStateOf(TipoIngreso.Sueldo)
    var monto by mutableStateOf("")
    var nota by mutableStateOf("")
    var fecha by mutableStateOf<LocalDate?>(null)
}

class FormContar {
    var cuenta by mutableStateOf(Cuenta.Efectivo)
    var contado by mutableStateOf("")
}

class FormDeuda {
    var acreedor by mutableStateOf("")
    var motivo by mutableStateOf("")
    var monto by mutableStateOf("")
    var vence by mutableStateOf<LocalDate?>(null)
    var entroA by mutableStateOf<Cuenta?>(null)
}

/** Pasar plata de una cuenta a otra. Arranca en el caso más común: el cajero. */
class FormPase {
    var de by mutableStateOf(Cuenta.Banco)
    var a by mutableStateOf(Cuenta.Efectivo)
    var monto by mutableStateOf("")
}

class FormPago {
    /** Deuda a la que se le está anotando un pago. */
    var deudaId by mutableStateOf<Long?>(null)
    var monto by mutableStateOf("")
    var de by mutableStateOf(Cuenta.Efectivo)
}

class CuentasViewModel(app: Application) : AndroidViewModel(app) {
    private val almacen = Almacen(app.filesDir)

    var libro by mutableStateOf(Libro())
        private set

    /** Si no se pudieron leer los datos no se escribe nada encima. */
    var errorDeCarga by mutableStateOf<String?>(null)
        private set

    var mensaje by mutableStateOf<Mensaje?>(null)
    var pantalla by mutableStateOf(Pantalla.Anotar)
        private set
    var hoy by mutableStateOf(LocalDate.now())
        private set
    var aConfirmar by mutableStateOf<Borrable?>(null)

    /** Pide abrir el teclado en «¿Qué compraste?». */
    var pedirFoco by mutableStateOf(false)

    var periodo by mutableStateOf(Periodo.Semana)

    /** 0 es el período actual, 1 el anterior, y así. */
    var atras by mutableStateOf(0)

    val gasto = FormGasto()
    val ingreso = FormIngreso()
    val contar = FormContar()
    val pase = FormPase()
    val deuda = FormDeuda()
    val pago = FormPago()

    init {
        try {
            libro = almacen.cargar()
        } catch (e: Exception) {
            errorDeCarga = e.message ?: "No se pudieron leer los datos"
        }
    }

    fun alVolver() {
        hoy = LocalDate.now()
        actualizarWidgets(getApplication())
    }

    fun ir(destino: Pantalla) {
        pantalla = destino
        mensaje = null
        aConfirmar = null
    }

    /** Lo que piden los widgets al abrir la app. */
    fun abrir(destino: String) {
        if (destino == "anotar") {
            if (gasto.editando != null) gasto.limpiar()
            ir(Pantalla.Anotar)
            pedirFoco = true
        } else {
            ir(Pantalla.entries.firstOrNull { it.name.equals(destino, true) } ?: Pantalla.Anotar)
        }
    }

    private fun error(texto: String) {
        mensaje = Mensaje(texto, true)
    }

    /** Aplica un cambio y lo guarda. Si algo falla, no cambia nada. */
    private fun modificar(cambio: (Libro) -> Pair<Libro, String>): Boolean {
        aConfirmar = null
        if (errorDeCarga != null) return false
        return try {
            val (nuevo, texto) = cambio(libro)
            almacen.guardar(nuevo)
            libro = nuevo
            mensaje = Mensaje(texto, false)
            actualizarWidgets(getApplication())
            true
        } catch (e: Aviso) {
            error(e.message.orEmpty())
            false
        } catch (e: java.io.IOException) {
            error("No se pudo guardar: ${e.message}")
            false
        }
    }

    // ---- Gastos ----

    fun anotarGasto() {
        val f = gasto
        val editando = f.editando
        val anotado = modificar { l ->
            val base = l.gastos.firstOrNull { it.id == editando }?.fecha ?: ahora()
            val prestado = parsearMonto(f.prestado)
            val salio = Cuenta.entries.associateWith { parsearMonto(f.monto(it)) }
            val datos = DatosGasto(
                fecha = (f.fecha ?: base.toLocalDate()).atTime(f.hora ?: base.toLocalTime()),
                detalle = f.detalle,
                lugar = f.lugar,
                salio = salio,
                prestado = prestado,
                acreedor = f.acreedor,
                vence = if (prestado > 0) f.vence else null,
            )
            val nuevo = l.guardarGasto(editando, datos)
            val total = formatear(salio.values.sum() + prestado)
            var texto = if (editando != null) "Cambios guardados ($total)" else "Anotado: $total"
            // Solo se avisa si hay plata cargada: sin eso el saldo no dice nada.
            for (cuenta in Cuenta.entries) {
                texto += enRojo(nuevo, cuenta)
            }
            nuevo to texto
        }
        if (anotado) f.limpiar()
    }

    private fun enRojo(l: Libro, cuenta: Cuenta): String {
        val saldo = l.saldo(cuenta)
        if (saldo >= 0 || !l.tienePlataCargada(cuenta)) return ""
        return ". Ojo, saldo en rojo (${cuenta.etiqueta}: ${formatear(saldo)})"
    }

    fun editarGasto(id: Long) {
        val g = libro.gastos.firstOrNull { it.id == id } ?: return
        val d = libro.deudas.firstOrNull { it.gastoId == id }
        gasto.detalle = g.detalle
        gasto.lugar = g.lugar
        gasto.montos.clear()
        g.salio.forEach { (cuenta, monto) -> gasto.montos[cuenta] = paraEditar(monto) }
        gasto.prestado = paraEditar(g.prestado)
        gasto.acreedor = d?.acreedor.orEmpty()
        gasto.vence = d?.vence
        gasto.fecha = g.fecha.toLocalDate()
        gasto.hora = g.fecha.toLocalTime()
        gasto.editando = id
        ir(Pantalla.Anotar)
    }

    fun cancelarEdicion() {
        gasto.limpiar()
        mensaje = null
    }

    // ---- Plata ----

    fun anotarIngreso() {
        val f = ingreso
        val anotado = modificar { l ->
            val monto = parsearMonto(f.monto)
            val momento = ahora()
            val fecha = (f.fecha ?: momento.toLocalDate()).atTime(momento.toLocalTime())
            l.agregarIngreso(fecha, f.cuenta, f.tipo, monto, f.nota) to
                "Anotado: ${formatear(monto)} (${f.cuenta.etiqueta})"
        }
        if (anotado) {
            f.monto = ""
            f.nota = ""
            f.fecha = null
        }
    }

    fun contarPlata() {
        val f = contar
        if (f.contado.isBlank()) return error("Escribí cuánta plata hay")
        val anotado = modificar { l -> l.contarPlata(ahora(), f.cuenta, parsearMonto(f.contado)) }
        if (anotado) f.contado = ""
    }

    fun pasarPlata() {
        val f = pase
        val anotado = modificar { l ->
            val monto = parsearMonto(f.monto)
            val nuevo = l.pasarPlata(ahora(), f.de, f.a, monto)
            nuevo to "Pasaste ${formatear(monto)} de ${f.de.etiqueta} a ${f.a.etiqueta}${enRojo(nuevo, f.de)}"
        }
        if (anotado) f.monto = ""
    }

    // ---- Deudas ----

    fun anotarDeuda() {
        val f = deuda
        val anotada = modificar { l ->
            val monto = parsearMonto(f.monto)
            l.agregarDeuda(ahora(), f.acreedor, f.motivo, monto, f.vence, f.entroA) to
                "Deuda anotada: ${formatear(monto)} a ${f.acreedor.trim()}"
        }
        if (anotada) {
            f.acreedor = ""
            f.motivo = ""
            f.monto = ""
            f.vence = null
            f.entroA = null
        }
    }

    fun empezarPago(deudaId: Long) {
        val d = libro.deudas.firstOrNull { it.id == deudaId } ?: return
        pago.deudaId = deudaId
        pago.monto = paraEditar(d.restante)
        mensaje = null
    }

    fun confirmarPago() {
        val id = pago.deudaId ?: return
        val anotado = modificar { l ->
            val monto = parsearMonto(pago.monto)
            l.pagarDeuda(id, ahora(), monto, pago.de) to "Pago anotado: ${formatear(monto)}"
        }
        if (anotado) {
            pago.deudaId = null
            pago.monto = ""
        }
    }

    // ---- Borrar y ajustes ----

    fun borrar(que: Borrable) {
        modificar { l ->
            when (que.tipo) {
                Borrable.Tipo.Gasto -> l.borrarGasto(que.id)
                Borrable.Tipo.Ingreso -> l.borrarIngreso(que.id)
                Borrable.Tipo.Ajuste -> l.borrarAjuste(que.id)
                Borrable.Tipo.Pago -> l.borrarPago(que.id)
                Borrable.Tipo.Deuda -> l.borrarDeuda(que.id)
                Borrable.Tipo.Pase -> l.borrarPase(que.id)
            } to "Borrado"
        }
        if (que.tipo == Borrable.Tipo.Gasto && gasto.editando == que.id) gasto.limpiar()
    }

    // ---- Archivos ----

    private fun escribirEn(uri: Uri, texto: String, listo: String) {
        try {
            val salida = getApplication<Application>().contentResolver.openOutputStream(uri, "wt")
                ?: return error("No se pudo abrir el archivo")
            salida.use { it.write(texto.toByteArray()) }
            mensaje = Mensaje(listo, false)
        } catch (e: Exception) {
            error("No se pudo guardar el archivo: ${e.message}")
        }
    }

    fun guardarCopia(uri: Uri) {
        escribirEn(uri, libro.aJson(), "Copia guardada")
    }

    fun exportarCsv(uri: Uri) {
        escribirEn(uri, csv(libro), "Exportado para Excel")
    }

    fun restaurarCopia(uri: Uri) {
        try {
            val entrada = getApplication<Application>().contentResolver.openInputStream(uri)
                ?: return error("No se pudo abrir el archivo")
            val texto = entrada.use { it.readBytes().decodeToString() }.removePrefix("﻿")
            libro = almacen.restaurar(texto)
            errorDeCarga = null
            gasto.limpiar()
            pago.deudaId = null
            mensaje = Mensaje("Copia restaurada", false)
            actualizarWidgets(getApplication())
        } catch (e: Aviso) {
            error(e.message.orEmpty())
        } catch (e: Exception) {
            error("No se pudo restaurar: ${e.message}")
        }
    }
}
