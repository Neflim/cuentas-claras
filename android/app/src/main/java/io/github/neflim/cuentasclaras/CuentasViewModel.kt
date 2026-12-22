package io.github.neflim.cuentasclaras

import android.app.Application
import android.content.Context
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
import io.github.neflim.cuentasclaras.nucleo.paraTeclado
import io.github.neflim.cuentasclaras.nucleo.parsearMonto
import io.github.neflim.cuentasclaras.nucleo.versionCorta
import io.github.neflim.cuentasclaras.ui.Apariencia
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

/** Las cuatro primeras son las secciones de la barra de abajo. */
enum class Pantalla { Inicio, Resumen, Deudas, Ajustes, Monto, Detalle, Cuenta, Contar, Movimiento }

/** Qué se está anotando en las pantallas «¿Cuánto?» y la que le sigue. */
enum class Modo { Gasto, Ingreso, Pase, Deuda, Pago }

enum class Periodo { Semana, Mes }

/** Lo que se puede borrar. Borrar pide un segundo toque de confirmación. */
data class Borrable(val tipo: Tipo, val id: Long) {
    enum class Tipo { Gasto, Ingreso, Ajuste, Pago, Deuda, Pase, Cuenta }
}

/** Mensaje del último movimiento. `momento` distingue dos iguales seguidos. */
data class Mensaje(
    val texto: String,
    val error: Boolean,
    val seDeshace: Boolean = false,
    val momento: Long = System.nanoTime(),
)

/** Otra cuenta (o [PRESTADA]) que puso una parte de una compra, y cuánto. */
class Parte(fuente: Long?, monto: String = "") {
    var fuente by mutableStateOf(fuente)
    var monto by mutableStateOf(monto)
}

class FormGasto {
    /** El total de la compra. Lo que no pusieron las [otras] sale de [fuente]. */
    var monto by mutableStateOf("")
    var fuente by mutableStateOf<Long?>(null)
    val otras = mutableStateListOf<Parte>()
    var detalle by mutableStateOf("")
    var lugar by mutableStateOf("")

    /** Para la parte con tarjeta o con plata prestada. */
    var cuotas by mutableStateOf("1")
    var acreedor by mutableStateOf("")
    var vence by mutableStateOf<LocalDate?>(null)

    /** `null` significa hoy / ahora. */
    var fecha by mutableStateOf<LocalDate?>(null)
    var hora by mutableStateOf<LocalTime?>(null)

    /** Si se ven los datos que casi nunca hacen falta (dónde, hora, dividir). */
    var masDetalles by mutableStateOf(false)

    /** Gasto que se está corrigiendo, si hay uno. */
    var editando by mutableStateOf<Long?>(null)

    fun limpiar(habitual: Long?) {
        monto = ""
        fuente = habitual
        otras.clear()
        detalle = ""
        lugar = ""
        cuotas = "1"
        acreedor = ""
        vence = null
        fecha = null
        hora = null
        masDetalles = false
        editando = null
    }
}

/** De dónde viene la plata que entra. Lo que no es sueldo se guarda como nota. */
enum class Origen(val etiqueta: String) {
    Sueldo("Sueldo"),
    Venta("Venta"),
    Regalo("Regalo"),
    Otra("Otra cosa"),
}

class FormIngreso {
    var cuenta by mutableStateOf<Long?>(null)
    var origen by mutableStateOf(Origen.Sueldo)
    var monto by mutableStateOf("")
    var nota by mutableStateOf("")
    var fecha by mutableStateOf<LocalDate?>(null)

    fun limpiar(habitual: Long?) {
        cuenta = habitual
        origen = Origen.Sueldo
        monto = ""
        nota = ""
        fecha = null
    }
}

class FormContar {
    var cuenta by mutableStateOf<Long?>(null)
    var contado by mutableStateOf("")
}

class FormDeuda {
    var acreedor by mutableStateOf("")
    var motivo by mutableStateOf("")

    /** El total o, si es en cuotas, lo que vale cada una. */
    var monto by mutableStateOf("")
    var vence by mutableStateOf<LocalDate?>(null)
    var entroA by mutableStateOf<Long?>(null)
    var enCuotas by mutableStateOf(false)
    var cuotas by mutableStateOf("")

    /** La cuota que toca pagar ahora: 1 si recién empieza. */
    var cuotaActual by mutableStateOf("1")

    fun limpiar() {
        acreedor = ""
        motivo = ""
        monto = ""
        vence = null
        entroA = null
        enCuotas = false
        cuotas = ""
        cuotaActual = "1"
    }
}

/** Pasar plata de una cuenta a otra. */
class FormPase {
    var de by mutableStateOf<Long?>(null)
    var a by mutableStateOf<Long?>(null)
    var monto by mutableStateOf("")
    var fecha by mutableStateOf<LocalDate?>(null)

    fun limpiar() {
        de = null
        a = null
        monto = ""
        fecha = null
    }
}

class FormPago {
    /** Deuda a la que se le está anotando un pago. */
    var deudaId by mutableStateOf<Long?>(null)
    var monto by mutableStateOf("")
    var de by mutableStateOf<Long?>(null)
}

/** Agregar una cuenta, o ver y cambiar una que ya está. */
class FormCuenta {
    var editando by mutableStateOf<Long?>(null)
    var nombre by mutableStateOf("")
    var tipo by mutableStateOf(TipoCuenta.Banco)
    var dueno by mutableStateOf(Persona.Yo)

    /** Cuánto hay al agregarla. */
    var monto by mutableStateOf("")
    var masDatos by mutableStateOf(false)

    fun limpiar() {
        editando = null
        nombre = ""
        tipo = TipoCuenta.Banco
        dueno = Persona.Yo
        monto = ""
        masDatos = false
    }
}

/** Un lugar donde hay plata, elegido la primera vez que se abre la app. */
class Lugar(val nombre: String, val tipo: TipoCuenta) {
    var monto by mutableStateOf("")
}

/** Las preguntas de la primera vez: quiénes son, dónde tienen la plata y cuánta. */
class FormPrimera {
    enum class Paso { Nombres, Lugares, Montos }

    var paso by mutableStateOf(if (Variante.ES_PAREJA) Paso.Nombres else Paso.Lugares)

    /** A quién se le está preguntando. En individual siempre es la misma persona. */
    var persona by mutableStateOf(if (Variante.ES_PAREJA) Persona.Ella else Persona.Yo)
    var ella by mutableStateOf("")
    var yo by mutableStateOf("")

    /** El tipo de lugar que se está agregando a mano, si hay uno. */
    var agregando by mutableStateOf<TipoCuenta?>(null)
    var nombreNuevo by mutableStateOf("")

    private val listas = Persona.entries.associateWith {
        mutableStateListOf(Lugar("Efectivo", TipoCuenta.Efectivo))
    }

    val lugares: MutableList<Lugar> get() = lugaresDe(persona)
    fun lugaresDe(p: Persona): MutableList<Lugar> = listas.getValue(p)
    fun nombre(p: Persona) = if (p == Persona.Ella) ella.trim() else yo.trim()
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
    private val preferencias = app.getSharedPreferences("ajustes", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var archivoEnCurso = false

    var libro by mutableStateOf(Libro())
        private set

    /** Cómo estaba todo antes del último cambio, para «Deshacer». */
    private var anterior: Libro? = null

    /** Si no se pudieron leer los datos no se escribe nada encima. */
    var errorDeCarga by mutableStateOf<String?>(null)
        private set

    /** Nunca se anotó nada: se muestran las preguntas del principio. */
    var primeraVez by mutableStateOf(false)
        private set

    var apariencia by mutableStateOf(
        Apariencia.entries.firstOrNull { it.name == preferencias.getString("apariencia", null) } ?: Apariencia.Celular,
    )
        private set

    var mensaje by mutableStateOf<Mensaje?>(null)
    var pantalla by mutableStateOf(Pantalla.Inicio)
        private set

    /** La sección a la que se vuelve al terminar o cancelar. */
    private var origen = Pantalla.Inicio
    var modo by mutableStateOf(Modo.Gasto)
        private set
    var hoy by mutableStateOf(LocalDate.now())
        private set
    var aConfirmar by mutableStateOf<Borrable?>(null)

    /** El movimiento que se está mirando. */
    var viendo by mutableStateOf<Borrable?>(null)
        private set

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
    val primera = FormPrimera()

    init {
        try {
            libro = almacen.cargar()
            primeraVez = libro == Libro() && !preferencias.getBoolean("empezo", false)
        } catch (e: Exception) {
            errorDeCarga = e.message ?: "No se pudieron leer los datos"
        }
    }

    override fun onCleared() {
        scope.cancel()
        super.onCleared()
    }

    private fun recordarQueEmpezo() = preferencias.edit().putBoolean("empezo", true).apply()

    fun elegirApariencia(nueva: Apariencia) {
        apariencia = nueva
        preferencias.edit().putString("apariencia", nueva.name).apply()
    }

    /** La cuenta de la última compra: suele ser la de siempre. */
    private fun fuenteHabitual(): Long =
        libro.gastos.sortedByDescending { it.id }
            .firstNotNullOfOrNull { g -> g.salio.keys.firstOrNull { libro.cuenta(it) != null } }
            ?: libro.cuentasConSaldo.first().id

    fun alVolver() {
        hoy = LocalDate.now()
        actualizarWidgets(getApplication())
    }

    // ---- Ir de una pantalla a otra ----

    fun ir(destino: Pantalla) {
        pantalla = destino
        mensaje = null
        aConfirmar = null
    }

    /** Abre una pantalla de adentro, recordando a qué sección volver. */
    private fun entrar(destino: Pantalla) {
        if (pantalla <= Pantalla.Ajustes) origen = pantalla
        ir(destino)
    }

    /** Los pagos y las correcciones ya tienen el monto: arrancan en el detalle. */
    val arrancaEnDetalle: Boolean get() = modo == Modo.Pago || (modo == Modo.Gasto && gasto.editando != null)

    fun volver() = ir(
        when (pantalla) {
            Pantalla.Detalle -> if (arrancaEnDetalle) origen else Pantalla.Monto
            Pantalla.Monto -> if (arrancaEnDetalle) Pantalla.Detalle else origen
            Pantalla.Inicio, Pantalla.Resumen, Pantalla.Deudas, Pantalla.Ajustes -> Pantalla.Inicio
            Pantalla.Cuenta, Pantalla.Contar, Pantalla.Movimiento -> origen
        },
    )

    /** Lo que piden los widgets al abrir la app. */
    fun abrir(destino: String) {
        if (errorDeCarga != null || primeraVez) return
        if (destino == "anotar") {
            pantalla = Pantalla.Inicio
            empezar(Modo.Gasto)
        } else {
            ir(Pantalla.entries.firstOrNull { it <= Pantalla.Ajustes && it.name.equals(destino, true) } ?: Pantalla.Inicio)
        }
    }

    // ---- El monto y el detalle ----

    /** El monto de lo que se está anotando, como sale del teclado. */
    var monto: String
        get() = when (modo) {
            Modo.Gasto -> gasto.monto
            Modo.Ingreso -> ingreso.monto
            Modo.Pase -> pase.monto
            Modo.Deuda -> deuda.monto
            Modo.Pago -> pago.monto
        }
        set(valor) {
            mensaje = null
            when (modo) {
                Modo.Gasto -> gasto.monto = valor
                Modo.Ingreso -> ingreso.monto = valor
                Modo.Pase -> pase.monto = valor
                Modo.Deuda -> deuda.monto = valor
                Modo.Pago -> pago.monto = valor
            }
        }

    fun empezar(nuevo: Modo) {
        modo = nuevo
        when (nuevo) {
            Modo.Gasto -> gasto.limpiar(fuenteHabitual())
            Modo.Ingreso -> ingreso.limpiar(libro.conSaldoO(libro.ingresos.maxByOrNull { it.id }?.cuenta))
            Modo.Pase -> pase.limpiar()
            Modo.Deuda -> deuda.limpiar()
            Modo.Pago -> {}
        }
        entrar(Pantalla.Monto)
    }

    fun cambiarMonto() = ir(Pantalla.Monto)

    fun seguir() {
        try {
            if (parsearMonto(monto) <= 0) return error("Escribí cuánto")
            ir(Pantalla.Detalle)
        } catch (e: Aviso) {
            error(e.message.orEmpty())
        }
    }

    fun guardar() {
        val listo = when (modo) {
            Modo.Gasto -> anotarGasto()
            Modo.Ingreso -> anotarIngreso()
            Modo.Pase -> pasarPlata()
            Modo.Deuda -> anotarDeuda()
            Modo.Pago -> confirmarPago()
        }
        // El mensaje queda a la vista, por eso no se usa ir().
        if (listo) pantalla = origen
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
            val hubo = nuevo != libro
            if (hubo) {
                almacen.guardar(nuevo)
                anterior = libro
                libro = nuevo
            }
            mensaje = Mensaje(texto, false, seDeshace = hubo)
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

    /** Vuelve atrás el último cambio. */
    fun deshacer() {
        val antes = anterior ?: return
        try {
            almacen.guardar(antes)
            libro = antes
            anterior = null
            mensaje = Mensaje("Listo, quedó como antes", false)
            actualizarWidgets(getApplication())
        } catch (e: java.io.IOException) {
            error("No se pudo guardar: ${e.message}")
        }
    }

    /** Cuánto queda en una cuenta, para el mensaje de después de anotar. */
    private fun queda(l: Libro, cuenta: Long): String {
        if (!l.tienePlataCargada(cuenta)) return ""
        val saldo = l.saldo(cuenta)
        return if (saldo < 0) {
            " Ojo: ${l.etiqueta(cuenta)} quedó en ${formatear(saldo)}."
        } else {
            " Quedan ${formatear(saldo)} en ${l.etiqueta(cuenta)}."
        }
    }

    // ---- La primera vez ----

    fun seguirPrimera() {
        val f = primera
        mensaje = null
        when (f.paso) {
            FormPrimera.Paso.Nombres -> when {
                f.ella.isBlank() || f.yo.isBlank() -> error("Faltan los dos nombres")
                f.ella.trim().equals(f.yo.trim(), ignoreCase = true) -> error("Poné dos nombres distintos")
                else -> f.paso = FormPrimera.Paso.Lugares
            }
            FormPrimera.Paso.Lugares -> when {
                f.lugares.isEmpty() -> error("Tocá al menos un lugar")
                f.lugares.all { it.tipo == TipoCuenta.Tarjeta } -> error("Elegí también un lugar donde haya plata")
                else -> f.paso = FormPrimera.Paso.Montos
            }
            FormPrimera.Paso.Montos -> try {
                f.lugares.forEach { parsearMonto(it.monto) }
                if (Variante.ES_PAREJA && f.persona == Persona.Ella) {
                    f.persona = Persona.Yo
                    f.paso = FormPrimera.Paso.Lugares
                } else {
                    terminarPrimera()
                }
            } catch (e: Aviso) {
                error(e.message.orEmpty())
            }
        }
    }

    /** `false` si ya está en la primera pregunta. */
    fun volverPrimera(): Boolean {
        val f = primera
        mensaje = null
        if (f.agregando != null) {
            f.agregando = null
            return true
        }
        when (f.paso) {
            FormPrimera.Paso.Nombres -> return false
            FormPrimera.Paso.Montos -> f.paso = FormPrimera.Paso.Lugares
            FormPrimera.Paso.Lugares -> when {
                !Variante.ES_PAREJA -> return false
                f.persona == Persona.Ella -> f.paso = FormPrimera.Paso.Nombres
                else -> {
                    f.persona = Persona.Ella
                    f.paso = FormPrimera.Paso.Montos
                }
            }
        }
        return true
    }

    fun agregarLugar() {
        val f = primera
        val tipo = f.agregando ?: return
        val nombre = f.nombreNuevo.trim()
        when {
            nombre.isEmpty() -> error("Falta poner el nombre")
            f.lugares.any { it.nombre.equals(nombre, ignoreCase = true) } -> error("Ese ya está en la lista")
            else -> {
                f.lugares.add(Lugar(nombre, tipo))
                f.agregando = null
                f.nombreNuevo = ""
                mensaje = null
            }
        }
    }

    private fun terminarPrimera() {
        val f = primera
        val personas = if (Variante.ES_PAREJA) Persona.entries.toList() else listOf(Persona.Yo)
        val listo = modificar { inicial ->
            var l = if (Variante.ES_PAREJA) inicial.conNombres(f.ella, f.yo) else inicial
            for (p in personas) {
                // Cada persona ya empieza con «Efectivo»: se usa si lo eligió y si no, se saca.
                val efectivo = l.cuentas.first { it.dueno == p && it.tipo == TipoCuenta.Efectivo }.id
                for (lugar in f.lugaresDe(p)) {
                    val id = if (lugar.tipo == TipoCuenta.Efectivo) {
                        efectivo
                    } else {
                        l = l.agregarCuenta(lugar.nombre, lugar.tipo, p)
                        l.ultimoId
                    }
                    val monto = if (lugar.tipo == TipoCuenta.Tarjeta) 0L else parsearMonto(lugar.monto)
                    if (monto > 0) l = l.agregarIngreso(ahora(), id, TipoIngreso.SaldoInicial, monto)
                }
                if (f.lugaresDe(p).none { it.tipo == TipoCuenta.Efectivo }) l = l.borrarCuenta(efectivo)
            }
            l to "¡Listo! Ya podés anotar"
        }
        if (!listo) return
        anterior = null
        mensaje = Mensaje("¡Listo! Ya podés anotar", false)
        recordarQueEmpezo()
        primeraVez = false
        pantalla = Pantalla.Inicio
    }

    // ---- Gastos ----

    fun dividirGasto() {
        // La otra parte arranca en otra cuenta, que es lo más probable.
        val usadas = gasto.otras.map { it.fuente } + gasto.fuente
        gasto.otras.add(Parte(libro.cuentasConSaldo.firstOrNull { it.id !in usadas }?.id ?: PRESTADA))
    }

    private fun anotarGasto(): Boolean {
        val f = gasto
        val editando = f.editando
        return modificar { l ->
            val base = l.gastos.firstOrNull { it.id == editando }?.fecha ?: ahora()
            val total = parsearMonto(f.monto)
            var deOtras = 0L
            val otras = f.otras.map { p ->
                val monto = parsearMonto(p.monto)
                if (monto <= 0) throw Aviso("Poné cuánto salió de la otra cuenta, o sacala")
                if (monto >= total - deOtras) throw Aviso("Lo de las otras cuentas tiene que ser menos que el total")
                deOtras += monto
                (p.fuente ?: throw Aviso("Elegí de dónde salió la otra parte")) to monto
            }
            val principal = f.fuente ?: throw Aviso("Elegí de dónde salió la plata")
            val salio = mutableMapOf<Long, Long>()
            var prestado = 0L
            for ((fuente, monto) in listOf(principal to total - deOtras) + otras) {
                if (fuente == PRESTADA) prestado += monto else salio[fuente] = (salio[fuente] ?: 0L) + monto
            }
            val tarjeta = salio.keys.mapNotNull { l.cuenta(it) }.firstOrNull { it.esTarjeta }
            val financia = tarjeta != null || prestado > 0
            val datos = DatosGasto(
                fecha = (f.fecha ?: base.toLocalDate()).atTime(f.hora ?: base.toLocalTime()),
                detalle = f.detalle.ifBlank { "Gasto" },
                lugar = f.lugar,
                salio = salio,
                prestado = prestado,
                acreedor = if (tarjeta != null) "" else f.acreedor,
                vence = if (financia) f.vence else null,
                cuotas = if (financia) leerCuotas(f.cuotas) else 1,
            )
            val nuevo = l.guardarGasto(editando, datos)
            var texto = if (editando != null) "Cambios guardados." else "Listo."
            val deuda = nuevo.deudas.firstOrNull { it.gastoId == (editando ?: nuevo.gastos.last().id) }
            if (deuda != null) {
                texto += when {
                    deuda.enCuotas -> " Quedan ${deuda.cuotas} cuotas de ${formatear(deuda.valorCuota)} con ${deuda.acreedor}."
                    Variante.ES_PAREJA -> " Le deben ${formatear(deuda.restante)} a ${deuda.acreedor}."
                    else -> " Le debés ${formatear(deuda.restante)} a ${deuda.acreedor}."
                }
            }
            for (c in salio.keys) texto += queda(nuevo, c)
            nuevo to texto
        }
    }

    fun editarGasto(id: Long) {
        val g = libro.gastos.firstOrNull { it.id == id } ?: return
        val d = libro.deudas.firstOrNull { it.gastoId == id }
        val partes = g.salio.toList() + if (g.prestado > 0) listOf(PRESTADA to g.prestado) else emptyList()
        gasto.limpiar(partes.firstOrNull()?.first ?: fuenteHabitual())
        gasto.monto = paraTeclado(g.total)
        partes.drop(1).forEach { (fuente, monto) -> gasto.otras.add(Parte(fuente, paraTeclado(monto))) }
        gasto.detalle = g.detalle
        gasto.lugar = g.lugar
        gasto.acreedor = if (d?.tarjeta == null) d?.acreedor.orEmpty() else ""
        gasto.cuotas = (d?.cuotas ?: 1).toString()
        gasto.vence = d?.vence
        gasto.fecha = g.fecha.toLocalDate()
        gasto.hora = g.fecha.toLocalTime()
        gasto.masDetalles = g.lugar.isNotEmpty() || partes.size > 1
        gasto.editando = id
        modo = Modo.Gasto
        entrar(Pantalla.Detalle)
    }

    // ---- Cuentas ----

    fun nuevaCuenta() {
        cuenta.limpiar()
        entrar(Pantalla.Cuenta)
    }

    fun verCuenta(id: Long) {
        val c = libro.cuenta(id) ?: return
        cuenta.limpiar()
        cuenta.editando = id
        cuenta.nombre = c.nombre
        cuenta.tipo = c.tipo
        cuenta.dueno = c.dueno
        contar.cuenta = id
        contar.contado = ""
        entrar(Pantalla.Cuenta)
    }

    fun guardarCuenta() {
        val f = cuenta
        val id = f.editando
        val nombre = f.nombre.trim()
        val listo = modificar { l ->
            if (id == null) {
                val monto = if (f.tipo == TipoCuenta.Tarjeta) 0L else parsearMonto(f.monto)
                var nuevo = l.agregarCuenta(nombre, f.tipo, f.dueno)
                if (monto > 0) nuevo = nuevo.agregarIngreso(ahora(), nuevo.ultimoId, TipoIngreso.SaldoInicial, monto)
                nuevo to "Listo, agregaste $nombre."
            } else {
                l.cambiarCuenta(id, nombre, f.tipo, f.dueno) to "Listo, guardamos el cambio."
            }
        }
        if (listo) pantalla = origen
    }

    // ---- Plata ----

    private fun anotarIngreso(): Boolean {
        val f = ingreso
        return modificar { l ->
            val monto = parsearMonto(f.monto)
            val momento = ahora()
            val fecha = (f.fecha ?: momento.toLocalDate()).atTime(momento.toLocalTime())
            val cuenta = l.conSaldoO(f.cuenta)
            val tipo = if (f.origen == Origen.Sueldo) TipoIngreso.Sueldo else TipoIngreso.Otro
            val nota = listOfNotNull(
                f.origen.etiqueta.takeIf { f.origen == Origen.Venta || f.origen == Origen.Regalo },
                f.nota.trim().takeIf { it.isNotEmpty() },
            ).joinToString(" · ")
            val nuevo = l.agregarIngreso(fecha, cuenta, tipo, monto, nota)
            nuevo to "Listo. Ahora hay ${formatear(nuevo.saldo(cuenta))} en ${nuevo.etiqueta(cuenta)}."
        }
    }

    fun abrirContar() {
        contar.contado = ""
        contar.cuenta = libro.conSaldoO(contar.cuenta)
        entrar(Pantalla.Contar)
    }

    fun contarPlata() {
        val f = contar
        if (f.contado.isBlank()) return error("Escribí cuánta plata hay")
        val anotado = modificar { l -> l.contarPlata(ahora(), l.conSaldoO(f.cuenta), parsearMonto(f.contado)) }
        if (!anotado) return
        f.contado = ""
        pantalla = origen
    }

    private fun pasarPlata(): Boolean {
        val f = pase
        return modificar { l ->
            val monto = parsearMonto(f.monto)
            val de = l.conSaldoO(f.de)
            val a = paseA(l, f)
            val momento = ahora()
            val nuevo = l.pasarPlata((f.fecha ?: momento.toLocalDate()).atTime(momento.toLocalTime()), de, a, monto)
            nuevo to "Listo. Pasaste ${formatear(monto)} a ${l.etiqueta(a)}.${queda(nuevo, de)}"
        }
    }

    /** Adónde va un pase: la elegida, o la primera distinta de la de origen. */
    fun paseA(l: Libro, f: FormPase): Long {
        val de = l.conSaldoO(f.de)
        return f.a?.takeIf { id -> l.cuentasConSaldo.any { it.id == id } }
            ?: l.cuentasConSaldo.firstOrNull { it.id != de }?.id ?: de
    }

    // ---- Deudas ----

    private fun anotarDeuda(): Boolean {
        val f = deuda
        return modificar { l ->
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
            val verbo = if (Variante.ES_PAREJA) "deben" else "debés"
            nuevo to "Listo. Le $verbo ${formatear(nuevo.deudas.last().restante)} a ${f.acreedor.trim()}."
        }
    }

    fun empezarPago(deudaId: Long) {
        val d = libro.deudas.firstOrNull { it.id == deudaId } ?: return
        pago.deudaId = deudaId
        pago.monto = paraTeclado(d.aPagarAhora)
        pago.de = libro.conSaldoO(pago.de)
        if (Variante.ES_PAREJA) {
            val duenoTarjeta = d.tarjeta?.let { libro.cuenta(it) }?.dueno
            if (duenoTarjeta != null && libro.cuenta(pago.de!!)?.dueno != duenoTarjeta) {
                libro.cuentasConSaldo.firstOrNull { it.dueno == duenoTarjeta }?.let { pago.de = it.id }
            }
        }
        modo = Modo.Pago
        entrar(Pantalla.Detalle)
    }

    private fun confirmarPago(): Boolean {
        val id = pago.deudaId ?: return false
        return modificar { l ->
            val monto = parsearMonto(pago.monto)
            val de = l.conSaldoO(pago.de)
            val nuevo = l.pagarDeuda(id, ahora(), monto, de)
            val d = nuevo.deudas.first { it.id == id }
            val verbo = if (Variante.ES_PAREJA) "van" else "vas"
            val texto = when {
                d.restante == 0L -> "Listo. ¡Esa deuda ya está pagada!"
                d.enCuotas -> "Listo. Ahora $verbo por la cuota ${d.cuotaActual} de ${d.cuotas}."
                else -> "Listo. Faltan ${formatear(d.restante)}."
            }
            nuevo to texto + queda(nuevo, de)
        }
    }

    fun guardarNombres(ella: String, yo: String) {
        modificar { l -> l.conNombres(ella, yo) to "Nombres guardados" }
    }

    // ---- Ver y borrar ----

    fun ver(que: Borrable) {
        viendo = que
        entrar(Pantalla.Movimiento)
    }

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
            } to "Borrado."
        }
        if (borrado && (pantalla == Pantalla.Movimiento || pantalla == Pantalla.Cuenta)) pantalla = origen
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
                anterior = null
                primeraVez = false
                recordarQueEmpezo()
                pantalla = Pantalla.Inicio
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
