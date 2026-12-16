package io.github.neflim.cuentasclaras

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import io.github.neflim.cuentasclaras.nucleo.ActualizacionDisponible
import io.github.neflim.cuentasclaras.nucleo.Almacen
import io.github.neflim.cuentasclaras.nucleo.Aviso
import io.github.neflim.cuentasclaras.nucleo.DatosGasto
import io.github.neflim.cuentasclaras.nucleo.Libro
import io.github.neflim.cuentasclaras.nucleo.MAXIMO
import io.github.neflim.cuentasclaras.nucleo.MAX_CUOTAS
import io.github.neflim.cuentasclaras.nucleo.PRESTADA
import io.github.neflim.cuentasclaras.nucleo.Persona
import io.github.neflim.cuentasclaras.nucleo.TipoCuenta
import io.github.neflim.cuentasclaras.nucleo.TipoIngreso
import io.github.neflim.cuentasclaras.nucleo.aJson
import io.github.neflim.cuentasclaras.nucleo.ahora
import io.github.neflim.cuentasclaras.nucleo.consultarActualizacion
import io.github.neflim.cuentasclaras.nucleo.csv
import io.github.neflim.cuentasclaras.nucleo.formatear
import io.github.neflim.cuentasclaras.nucleo.paraEditar
import io.github.neflim.cuentasclaras.nucleo.parsearMonto
import io.github.neflim.cuentasclaras.nucleo.versionCorta
import io.github.neflim.cuentasclaras.widget.actualizarWidgets
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Pantalla { Anotar, Resumen, Plata, Deudas, Ajustes }

enum class Periodo { Semana, Mes }

/** Lo que se puede borrar. Borrar pide un segundo toque de confirmación. */
data class Borrable(val tipo: Tipo, val id: Long) {
    enum class Tipo { Gasto, Ingreso, Ajuste, Pago, Deuda, Pase, Cuenta }
}

/** Mensaje del último movimiento. `momento` distingue dos iguales seguidos. */
data class Mensaje(val texto: String, val error: Boolean, val momento: Long = System.nanoTime())

/** Una parte de lo que se pagó: de qué cuenta (o [PRESTADA]) y cuánto. */
class Parte(fuente: Long?, monto: String = "") {
    var fuente by mutableStateOf(fuente)
    var monto by mutableStateOf(monto)
}

class FormGasto {
    var detalle by mutableStateOf("")
    var lugar by mutableStateOf("")

    /** Casi siempre una sola; «+ Otra» suma más para las compras que se pagan con dos. */
    val partes = mutableStateListOf(Parte(null))

    /** Para la parte con tarjeta o con plata prestada. */
    var cuotas by mutableStateOf("1")
    var acreedor by mutableStateOf("")
    var vence by mutableStateOf<LocalDate?>(null)

    /** `null` significa hoy / ahora. */
    var fecha by mutableStateOf<LocalDate?>(null)
    var hora by mutableStateOf<LocalTime?>(null)

    /** Gasto que se está corrigiendo, si hay uno. */
    var editando by mutableStateOf<Long?>(null)

    fun limpiar(fuente: Long?) {
        detalle = ""
        lugar = ""
        partes.clear()
        partes.add(Parte(fuente))
        cuotas = "1"
        acreedor = ""
        vence = null
        fecha = null
        hora = null
        editando = null
    }
}

class FormIngreso {
    var cuenta by mutableStateOf<Long?>(null)
    var tipo by mutableStateOf(TipoIngreso.Sueldo)
    var monto by mutableStateOf("")
    var nota by mutableStateOf("")
    var fecha by mutableStateOf<LocalDate?>(null)
}

class FormContar {
    var cuenta by mutableStateOf<Long?>(null)
    var contado by mutableStateOf("")
}

class FormDeuda {
    var acreedor by mutableStateOf("")
    var motivo by mutableStateOf("")
    var monto by mutableStateOf("")
    var vence by mutableStateOf<LocalDate?>(null)
    var entroA by mutableStateOf<Long?>(null)
    var enCuotas by mutableStateOf(false)
    var cuotas by mutableStateOf("")

    /** La cuota que toca pagar ahora: 1 si recién empieza. */
    var cuotaActual by mutableStateOf("1")
}

/** Pasar plata de una cuenta a otra. */
class FormPase {
    var de by mutableStateOf<Long?>(null)
    var a by mutableStateOf<Long?>(null)
    var monto by mutableStateOf("")
}

class FormPago {
    /** Deuda a la que se le está anotando un pago. */
    var deudaId by mutableStateOf<Long?>(null)
    var monto by mutableStateOf("")
    var de by mutableStateOf<Long?>(null)
}

/** Agregar una cuenta o cambiarle el nombre. */
class FormCuenta {
    var abierto by mutableStateOf(false)
    var editando by mutableStateOf<Long?>(null)
    var nombre by mutableStateOf("")
    var tipo by mutableStateOf(TipoCuenta.Billetera)
    var dueno by mutableStateOf(Persona.Yo)

    fun cerrar() {
        abierto = false
        editando = null
        nombre = ""
        tipo = TipoCuenta.Billetera
    }
}

/** Una cuenta con saldo: la elegida si sigue existiendo, si no la primera. */
fun Libro.conSaldoO(elegida: Long?): Long =
    elegida?.takeIf { id -> cuentasConSaldo.any { it.id == id } } ?: cuentasConSaldo.first().id

/** Cuántas cuotas: vacío es 1. */
private fun leerCuotas(texto: String): Int =
    if (texto.isBlank()) 1 else texto.trim().toIntOrNull() ?: throw Aviso("Escribí cuántas cuotas son, en números")

/** Tope de lectura al restaurar una copia (20 MiB): evita agotar memoria si eligen otro archivo. */
private const val MAX_BYTES_COPIA = 20 * 1024 * 1024

private fun leerConTope(entrada: InputStream, maximo: Int): ByteArray {
    val salida = ByteArrayOutputStream()
    val buffer = ByteArray(16 * 1024)
    var total = 0
    while (true) {
        val leidos = entrada.read(buffer)
        if (leidos < 0) break
        total += leidos
        if (total > maximo) throw Aviso("Ese archivo es demasiado grande para ser una copia de la app")
        salida.write(buffer, 0, leidos)
    }
    return salida.toByteArray()
}

class CuentasViewModel(app: Application) : AndroidViewModel(app) {
    private val almacen = Almacen(app.filesDir)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var archivoEnCurso = false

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

    val versionActual: String = try {
        @Suppress("DEPRECATION")
        versionCorta(app.packageManager.getPackageInfo(app.packageName, 0).versionName ?: "0.0.0")
    } catch (_: Exception) {
        "0.0.0"
    }
    var actualizacion by mutableStateOf<ActualizacionDisponible?>(null)
        private set
    var buscandoActualizacion by mutableStateOf(false)
        private set
    var estadoActualizacion by mutableStateOf<String?>(null)
        private set
    var errorActualizacion by mutableStateOf(false)
        private set

    val gasto = FormGasto()
    val ingreso = FormIngreso()
    val contar = FormContar()
    val deuda = FormDeuda()
    val pase = FormPase()
    val pago = FormPago()
    val cuenta = FormCuenta()

    init {
        try {
            libro = almacen.cargar()
        } catch (e: Exception) {
            errorDeCarga = e.message ?: "No se pudieron leer los datos"
        }
        gasto.limpiar(fuenteHabitual())
    }

    override fun onCleared() {
        scope.cancel()
        super.onCleared()
    }

    /** La cuenta de la última compra: suele ser la de siempre. */
    private fun fuenteHabitual(): Long {
        val ultima = libro.gastos.maxByOrNull { it.id }
        return ultima?.salio?.keys?.firstOrNull { libro.cuenta(it) != null }
            ?: if (ultima != null && ultima.prestado > 0) PRESTADA else libro.cuentasConSaldo.first().id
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
            if (gasto.editando != null) gasto.limpiar(fuenteHabitual())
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

    private fun enRojo(l: Libro, cuenta: Long): String {
        val saldo = l.saldo(cuenta)
        if (saldo >= 0 || !l.tienePlataCargada(cuenta)) return ""
        return ". Ojo, saldo en rojo (${l.etiqueta(cuenta)}: ${formatear(saldo)})"
    }

    // ---- Gastos ----

    fun agregarParte() {
        // La segunda parte arranca en otra cuenta, que es lo más probable.
        val usadas = gasto.partes.map { it.fuente }
        gasto.partes.add(Parte(libro.cuentasConSaldo.firstOrNull { it.id !in usadas }?.id ?: PRESTADA))
    }

    fun quitarParte(indice: Int) {
        if (gasto.partes.size > 1) gasto.partes.removeAt(indice)
    }

    fun anotarGasto() {
        val f = gasto
        val editando = f.editando
        val anotado = modificar { l ->
            val base = l.gastos.firstOrNull { it.id == editando }?.fecha ?: ahora()
            if (f.partes.any { it.fuente == null }) throw Aviso("Elegí de dónde salió la plata")
            val salio = mutableMapOf<Long, Long>()
            var prestado = 0L
            for (p in f.partes) {
                val monto = parsearMonto(p.monto)
                if (p.fuente == PRESTADA) {
                    if (monto > MAXIMO - prestado) throw Aviso("Ese monto es demasiado grande")
                    prestado += monto
                } else {
                    val actual = salio[p.fuente!!] ?: 0L
                    if (monto > MAXIMO - actual) throw Aviso("Ese monto es demasiado grande")
                    salio[p.fuente!!] = actual + monto
                }
            }
            val salioConMonto = salio.filterValues { it > 0L }
            val tarjeta = salioConMonto.keys.mapNotNull { l.cuenta(it) }.firstOrNull { it.esTarjeta }
            val financia = tarjeta != null || prestado > 0
            val cuotas = if (financia) leerCuotas(f.cuotas) else 1
            val datos = DatosGasto(
                fecha = (f.fecha ?: base.toLocalDate()).atTime(f.hora ?: base.toLocalTime()),
                detalle = f.detalle,
                lugar = f.lugar,
                salio = salioConMonto,
                prestado = prestado,
                acreedor = if (tarjeta != null) "" else f.acreedor,
                vence = if (financia) f.vence else null,
                cuotas = cuotas,
            )
            val nuevo = l.guardarGasto(editando, datos)
            val total = formatear(salioConMonto.values.sum() + prestado)
            var texto = if (editando != null) "Cambios guardados ($total)" else "Anotado: $total"
            val deuda = nuevo.deudas.firstOrNull { it.gastoId == (editando ?: nuevo.gastos.last().id) }
            if (deuda != null && deuda.enCuotas) {
                texto += ", en ${deuda.cuotas} cuotas de ${formatear(deuda.valorCuota)}"
            }
            for (c in salioConMonto.keys) texto += enRojo(nuevo, c)
            nuevo to texto
        }
        if (anotado) f.limpiar(f.partes.first().fuente)
    }

    fun editarGasto(id: Long) {
        val g = libro.gastos.firstOrNull { it.id == id } ?: return
        val d = libro.deudas.firstOrNull { it.gastoId == id }
        gasto.detalle = g.detalle
        gasto.lugar = g.lugar
        gasto.partes.clear()
        g.salio.forEach { (cuenta, monto) -> gasto.partes.add(Parte(cuenta, paraEditar(monto))) }
        if (g.prestado > 0) gasto.partes.add(Parte(PRESTADA, paraEditar(g.prestado)))
        if (gasto.partes.isEmpty()) gasto.partes.add(Parte(fuenteHabitual()))
        gasto.acreedor = if (d?.tarjeta == null) d?.acreedor.orEmpty() else ""
        gasto.cuotas = (d?.cuotas ?: 1).toString()
        gasto.vence = d?.vence
        gasto.fecha = g.fecha.toLocalDate()
        gasto.hora = g.fecha.toLocalTime()
        gasto.editando = id
        ir(Pantalla.Anotar)
    }

    fun cancelarEdicion() {
        gasto.limpiar(fuenteHabitual())
        mensaje = null
    }

    // ---- Cuentas ----

    fun nuevaCuenta() {
        cuenta.cerrar()
        cuenta.abierto = true
        mensaje = null
    }

    fun editarCuenta(id: Long) {
        val c = libro.cuenta(id) ?: return
        cuenta.abierto = true
        cuenta.editando = id
        cuenta.nombre = c.nombre
        cuenta.tipo = c.tipo
        cuenta.dueno = c.dueno
        mensaje = null
    }

    fun guardarCuenta() {
        val f = cuenta
        val id = f.editando
        val listo = modificar { l ->
            if (id == null) {
                l.agregarCuenta(f.nombre, f.tipo, f.dueno) to "Cuenta agregada: ${f.nombre.trim()}"
            } else {
                l.cambiarCuenta(id, f.nombre, f.tipo, f.dueno) to "Cuenta guardada"
            }
        }
        if (listo) f.cerrar()
    }

    // ---- Plata ----

    fun anotarIngreso() {
        val f = ingreso
        val anotado = modificar { l ->
            val monto = parsearMonto(f.monto)
            val momento = ahora()
            val fecha = (f.fecha ?: momento.toLocalDate()).atTime(momento.toLocalTime())
            val cuenta = l.conSaldoO(f.cuenta)
            l.agregarIngreso(fecha, cuenta, f.tipo, monto, f.nota) to
                "Anotado: ${formatear(monto)} (${l.etiqueta(cuenta)})"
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
        val anotado = modificar { l -> l.contarPlata(ahora(), l.conSaldoO(f.cuenta), parsearMonto(f.contado)) }
        if (anotado) f.contado = ""
    }

    fun pasarPlata() {
        val f = pase
        val anotado = modificar { l ->
            val monto = parsearMonto(f.monto)
            val de = l.conSaldoO(f.de)
            val a = paseA(l, f)
            val nuevo = l.pasarPlata(ahora(), de, a, monto)
            nuevo to "Pasaste ${formatear(monto)} de ${l.etiqueta(de)} a ${l.etiqueta(a)}${enRojo(nuevo, de)}"
        }
        if (anotado) f.monto = ""
    }

    /** Adónde va un pase: la elegida, o la primera distinta de la de origen. */
    fun paseA(l: Libro, f: FormPase): Long {
        val de = l.conSaldoO(f.de)
        return f.a?.takeIf { id -> l.cuentasConSaldo.any { it.id == id } }
            ?: l.cuentasConSaldo.firstOrNull { it.id != de }?.id ?: de
    }

    // ---- Deudas ----

    fun anotarDeuda() {
        val f = deuda
        val anotada = modificar { l ->
            val nuevo = if (f.enCuotas) {
                val cuotasTexto = f.cuotas.trim()
                if (cuotasTexto.isEmpty()) throw Aviso("Escribí cuántas cuotas son")
                val cuotas = cuotasTexto.toIntOrNull() ?: throw Aviso("Escribí cuántas cuotas son, en números")
                if (cuotas !in 1..MAX_CUOTAS) throw Aviso("Las cuotas van de 1 a $MAX_CUOTAS")
                val valor = parsearMonto(f.monto)
                if (valor <= 0L) throw Aviso("Poné cuánto es cada cuota")
                if (valor > MAXIMO / cuotas) throw Aviso("Ese monto es demasiado grande")
                val actual = if (f.cuotaActual.isBlank()) {
                    1
                } else {
                    f.cuotaActual.trim().toIntOrNull() ?: throw Aviso("Escribí en qué cuota vas, en números")
                }
                if (actual !in 1..cuotas) throw Aviso("La cuota en la que vas tiene que ser de 1 a $cuotas")
                l.agregarDeuda(ahora(), f.acreedor, f.motivo, valor * cuotas, f.vence, null, cuotas, actual - 1)
            } else {
                l.agregarDeuda(ahora(), f.acreedor, f.motivo, parsearMonto(f.monto), f.vence, f.entroA)
            }
            nuevo to "Deuda anotada: ${formatear(nuevo.deudas.last().restante)} a ${f.acreedor.trim()}"
        }
        if (anotada) {
            f.acreedor = ""
            f.motivo = ""
            f.monto = ""
            f.vence = null
            f.entroA = null
            f.enCuotas = false
            f.cuotas = ""
            f.cuotaActual = "1"
        }
    }

    fun empezarPago(deudaId: Long) {
        val d = libro.deudas.firstOrNull { it.id == deudaId } ?: return
        pago.deudaId = deudaId
        pago.monto = paraEditar(d.aPagarAhora)
        if (Variante.ES_PAREJA) {
            val duenoTarjeta = d.tarjeta?.let { libro.cuenta(it) }?.dueno
            if (duenoTarjeta != null) {
                libro.cuentasConSaldo.firstOrNull { it.dueno == duenoTarjeta }?.let { pago.de = it.id }
            }
        }
        mensaje = null
    }

    fun confirmarPago() {
        val id = pago.deudaId ?: return
        val anotado = modificar { l ->
            val monto = parsearMonto(pago.monto)
            val nuevo = l.pagarDeuda(id, ahora(), monto, l.conSaldoO(pago.de))
            val d = nuevo.deudas.first { it.id == id }
            val verbo = if (Variante.ES_PAREJA) "van" else "vas"
            val texto = when {
                d.restante == 0L -> "Pago anotado: ${formatear(monto)}. ¡Deuda saldada!"
                d.enCuotas -> "Pago anotado: ${formatear(monto)}. Ahora $verbo por la cuota ${d.cuotaActual} de ${d.cuotas}"
                else -> "Pago anotado: ${formatear(monto)}"
            }
            nuevo to texto
        }
        if (anotado) {
            pago.deudaId = null
            pago.monto = ""
        }
    }

    fun guardarNombres(ella: String, yo: String) {
        modificar { l -> l.conNombres(ella, yo) to "Nombres guardados" }
    }

    // ---- Borrar ----

    fun borrar(que: Borrable) {
        val borrado = modificar { l ->
            when (que.tipo) {
                Borrable.Tipo.Gasto -> l.borrarGasto(que.id)
                Borrable.Tipo.Ingreso -> l.borrarIngreso(que.id)
                Borrable.Tipo.Ajuste -> l.borrarAjuste(que.id)
                Borrable.Tipo.Pago -> l.borrarPago(que.id)
                Borrable.Tipo.Deuda -> l.borrarDeuda(que.id)
                Borrable.Tipo.Pase -> l.borrarPase(que.id)
                Borrable.Tipo.Cuenta -> l.borrarCuenta(que.id)
            } to "Borrado"
        }
        if (!borrado) return
        if (que.tipo == Borrable.Tipo.Gasto && gasto.editando == que.id) gasto.limpiar(fuenteHabitual())
        if (pago.deudaId != null && libro.deudas.none { it.id == pago.deudaId }) {
            pago.deudaId = null
            pago.monto = ""
        }
        if (que.tipo == Borrable.Tipo.Cuenta && libro.cuenta(que.id) == null) {
            cuenta.cerrar()
            // Lo que apuntaba a esa cuenta en los formularios vuelve a la habitual.
            for (p in gasto.partes) if (p.fuente == que.id) p.fuente = fuenteHabitual()
        }
    }

    // ---- Archivos (fuera del hilo principal) ----

    private fun escribirEn(uri: Uri, generar: () -> String, listo: String) {
        if (archivoEnCurso) return
        archivoEnCurso = true
        val app = getApplication<Application>()
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val texto = generar()
                    val salida = app.contentResolver.openOutputStream(uri, "wt")
                        ?: throw Aviso("No se pudo abrir el archivo")
                    salida.use { it.write(texto.toByteArray()) }
                }
                mensaje = Mensaje(listo, false)
            } catch (e: Aviso) {
                error(e.message.orEmpty())
            } catch (e: Exception) {
                error("No se pudo guardar el archivo: ${e.message}")
            } finally {
                archivoEnCurso = false
            }
        }
    }

    fun guardarCopia(uri: Uri) {
        val copia = libro
        escribirEn(uri, { copia.aJson() }, "Copia guardada")
    }

    fun exportarCsv(uri: Uri) {
        val copia = libro
        escribirEn(uri, { csv(copia) }, "Exportado para Excel")
    }

    fun restaurarCopia(uri: Uri) {
        if (archivoEnCurso) return
        archivoEnCurso = true
        val app = getApplication<Application>()
        scope.launch {
            try {
                val nuevo = withContext(Dispatchers.IO) {
                    val entrada = app.contentResolver.openInputStream(uri)
                        ?: throw Aviso("No se pudo abrir el archivo")
                    val texto = entrada.use { leerConTope(it, MAX_BYTES_COPIA).decodeToString() }.removePrefix("\uFEFF")
                    almacen.restaurar(texto)
                }
                libro = nuevo
                errorDeCarga = null
                gasto.limpiar(fuenteHabitual())
                pago.deudaId = null
                pago.monto = ""
                cuenta.cerrar()
                mensaje = Mensaje("Copia restaurada", false)
                actualizarWidgets(app)
            } catch (e: Aviso) {
                error(e.message.orEmpty())
            } catch (e: Exception) {
                error("No se pudo restaurar: ${e.message}")
            } finally {
                archivoEnCurso = false
            }
        }
    }

    /** Revisa si hay una versión más nueva de esta variante (solo al tocar el botón). */
    fun buscarActualizaciones() {
        if (buscandoActualizacion) return
        buscandoActualizacion = true
        estadoActualizacion = null
        errorActualizacion = false
        scope.launch {
            val resultado = withContext(Dispatchers.IO) {
                consultarActualizacion(Variante.CLAVE_ACTUALIZACION, versionActual)
            }
            buscandoActualizacion = false
            resultado.onSuccess { nueva ->
                actualizacion = nueva
                if (nueva == null) {
                    estadoActualizacion = "Ya tenés la última versión (v$versionActual)."
                    errorActualizacion = false
                }
            }.onFailure {
                estadoActualizacion = "No se pudo revisar actualizaciones. Fijate tu conexión."
                errorActualizacion = true
            }
        }
    }
}
