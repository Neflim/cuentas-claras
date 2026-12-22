package io.github.neflim.cuentasclaras

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.lifecycle.ViewModelProvider
import io.github.neflim.cuentasclaras.nucleo.Almacen
import io.github.neflim.cuentasclaras.nucleo.DatosGasto
import io.github.neflim.cuentasclaras.nucleo.Libro
import io.github.neflim.cuentasclaras.nucleo.Persona
import io.github.neflim.cuentasclaras.nucleo.TipoCuenta
import io.github.neflim.cuentasclaras.nucleo.TipoIngreso
import java.io.File
import java.lang.reflect.Modifier
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Usa la app como una persona: toca, escribe y después mira qué quedó guardado.
 * De paso deja una captura de cada pantalla en `app/build/capturas/`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "es-rAR-w411dp-h891dp-420dpi")
class PantallasTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private val almacen get() = Almacen(app.filesDir)
    private var escenario: ActivityScenario<MainActivity>? = null

    /** AndroidX recuerda la primera Application: sin esto, cada prueba usaría los datos de la anterior. */
    @Before
    fun empezarDeCero() {
        val fabrica = ViewModelProvider.AndroidViewModelFactory::class.java
        val recordadas = fabrica.declaredFields.filter { Modifier.isStatic(it.modifiers) && it.type == fabrica }
        assertTrue("cambió AndroidX: revisar empezarDeCero()", recordadas.isNotEmpty())
        for (campo in recordadas) {
            campo.isAccessible = true
            campo.set(null, null)
        }
    }

    @After
    fun cerrar() {
        escenario?.close()
    }

    // ---- Ayudas ----

    private fun abrir(pantalla: String = "inicio") {
        escenario?.close()
        val intent = Intent(app, MainActivity::class.java).putExtra(MainActivity.EXTRA_PANTALLA, pantalla)
        escenario = ActivityScenario.launch(intent)
        compose.waitForIdle()
    }

    private fun captura(nombre: String) {
        compose.waitForIdle()
        escenario!!.onActivity { actividad ->
            val vista = actividad.window.decorView
            val imagen = Bitmap.createBitmap(vista.width, vista.height, Bitmap.Config.ARGB_8888)
            vista.draw(Canvas(imagen))
            val carpeta = File("build/capturas/${if (Variante.ES_PAREJA) "pareja" else "individual"}").apply { mkdirs() }
            File(carpeta, "$nombre.png").outputStream().use { imagen.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private fun nodo(etiqueta: String): SemanticsNodeInteraction {
        if (compose.onAllNodesWithTag(etiqueta).fetchSemanticsNodes().isEmpty()) {
            compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag(etiqueta))
        }
        val nodo = compose.onNodeWithTag(etiqueta)
        // Lo que está fijo en la pantalla no tiene adónde desplazarse.
        runCatching { nodo.performScrollTo() }.exceptionOrNull()?.let { if (it !is AssertionError) throw it }
        return nodo
    }

    private fun tocar(vararg etiquetas: String) {
        for (e in etiquetas) {
            // El aviso tapa lo de abajo unos segundos: se cierra tocándolo, como haría cualquiera.
            if (e != "deshacer" && compose.onAllNodesWithTag("deshacer").fetchSemanticsNodes().isNotEmpty()) {
                compose.onNodeWithTag("aviso").performClick()
            }
            nodo(e).performClick()
        }
        compose.waitForIdle()
    }

    private fun tocarTexto(texto: String) {
        compose.onNodeWithText(texto).performClick()
        compose.waitForIdle()
    }

    private fun escribir(etiqueta: String, texto: String) {
        nodo(etiqueta).performTextReplacement(texto)
        compose.waitForIdle()
    }

    private fun monto(vararg teclas: String) {
        for (t in teclas) tocar("tecla-$t")
        tocar("seguir")
    }

    private fun cuenta(campo: String, nombre: String, dueno: Persona = Persona.Yo) =
        tocar(if (Variante.ES_PAREJA) "$campo-${dueno.name}-$nombre" else "$campo-$nombre")

    private fun texto(etiqueta: String): String =
        compose.onNodeWithTag(etiqueta, useUnmergedTree = true).fetchSemanticsNode()
            .config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString("") { it.text }

    private fun guardado() = almacen.cargar()

    /** Un par de semanas de uso, con fechas cercanas a hoy. */
    private fun ejemplo(): Libro {
        val hoy = LocalDate.now()
        fun hace(dias: Long) = hoy.minusDays(dias).atTime(13, 0)
        val otra = if (Variante.ES_PAREJA) Persona.Ella else Persona.Yo
        var l = Libro()
        if (Variante.ES_PAREJA) l = l.conNombres("Ana", "Leo")
        val efectivo = l.cuentas.last().id
        l = l.agregarCuenta("Mercado Pago", TipoCuenta.Billetera, otra)
        val mp = l.ultimoId
        l = l.agregarCuenta("Banco Nación", TipoCuenta.Banco)
        val banco = l.ultimoId
        l = l.agregarCuenta("Visa", TipoCuenta.Tarjeta)
        val visa = l.ultimoId
        l = l.agregarIngreso(hace(20), efectivo, TipoIngreso.SaldoInicial, 8_000_000)
            .agregarIngreso(hace(20), mp, TipoIngreso.SaldoInicial, 20_000_000)
            .agregarIngreso(hace(3), banco, TipoIngreso.Sueldo, 62_000_000)
        fun gasto(dias: Long, que: String, cuenta: Long, pesos: Long, cuotas: Int = 1, lugar: String = "") {
            l = l.guardarGasto(null, DatosGasto(hace(dias), que, lugar, mapOf(cuenta to pesos * 100), cuotas = cuotas))
        }
        gasto(9, "Zapatillas", visa, 90_000, cuotas = 3)
        gasto(8, "Regalo de cumpleaños", mp, 24_000)
        gasto(4, "Nafta", mp, 28_000)
        gasto(2, "Farmacia", efectivo, 12_500)
        gasto(1, "Supermercado", mp, 32_400, lugar = "El chino")
        gasto(0, "Kiosco", efectivo, 9_500)
        return l.agregarDeuda(hace(5), "Juan", "El arreglo de la moto", 600_000, hoy.plusDays(3), null)
    }

    private fun conEjemplo(): Libro = ejemplo().also { almacen.guardar(it) }

    // ---- Pruebas ----

    @Test
    fun laPrimeraVezDejaTodoListo() {
        abrir()
        if (Variante.ES_PAREJA) {
            captura("01-nombres")
            tocarTexto("Seguir")
            compose.onNodeWithText("Faltan los dos nombres").fetchSemanticsNode()
            escribir("primera-ella", "Ana")
            escribir("primera-yo", "Leo")
            tocarTexto("Seguir")
        }
        captura("02-lugares")
        tocar("lugar-Mercado Pago", "agregar-Banco")
        captura("03-que-banco")
        tocar("sugerencia-Banco Nación")
        tocarTexto("Agregar")
        tocar("agregar-Banco")
        escribir("lugar-nombre", "Banco Macro")
        tocarTexto("Agregar")
        tocar("agregar-Tarjeta", "sugerencia-Visa")
        tocarTexto("Agregar")
        captura("03-lugares-elegidos")
        tocarTexto("Seguir")
        escribir("tengo-Efectivo", "58000")
        escribir("tengo-Mercado Pago", "135.000")
        escribir("tengo-Banco Nación", "585000")
        captura("04-montos")
        if (Variante.ES_PAREJA) {
            tocarTexto("Seguir con Leo")
            tocar("lugar-Efectivo", "lugar-Ualá")
            tocarTexto("Seguir")
            escribir("tengo-Ualá", "20000")
        }
        tocarTexto("Listo, empezar")
        captura("05-inicio-recien-empezado")

        val l = guardado()
        val nombres = l.cuentas.map { it.nombre }.toSet()
        val esperados = setOf("Efectivo", "Mercado Pago", "Banco Nación", "Banco Macro", "Visa")
        assertEquals(if (Variante.ES_PAREJA) esperados + "Ualá" else esperados, nombres)
        assertEquals(if (Variante.ES_PAREJA) 79_800_000L else 77_800_000L, l.total)
        assertEquals(if (Variante.ES_PAREJA) "\$798.000" else "\$778.000", texto("total"))
        if (Variante.ES_PAREJA) {
            assertEquals("Ana", l.nombreElla)
            assertEquals(listOf("Ualá"), l.cuentas.filter { it.dueno == Persona.Yo }.map { it.nombre })
        }
        // La segunda vez va directo a Inicio.
        abrir()
        compose.onNodeWithTag("gaste").fetchSemanticsNode()
    }

    @Test
    fun losDatosDeAntesAbrenIgual() {
        val viejo = conEjemplo()
        abrir()
        assertEquals(viejo, guardado())
        captura("10-inicio-clara")
        for (pantalla in listOf("resumen", "deudas", "ajustes")) {
            abrir(pantalla)
            captura("11-$pantalla-clara")
        }
        assertEquals("abrir la app no tiene que cambiar nada", viejo, guardado())
    }

    @Test
    fun conElCelularEnOscuro() {
        RuntimeEnvironment.setQualifiers("+night")
        conEjemplo()
        for (pantalla in listOf("inicio", "resumen", "deudas", "ajustes")) {
            abrir(pantalla)
            captura("20-$pantalla-oscura")
        }
        abrir("anotar")
        captura("21-cuanto-oscura")
        monto("4", "5", "0", "0")
        captura("22-detalle-oscura")
    }

    @Test
    fun conLetraGrandeSeSigueUsando() {
        RuntimeEnvironment.setFontScale(1.5f)
        conEjemplo()
        abrir()
        captura("30-inicio-letra-grande")
        abrir("anotar")
        captura("31-cuanto-letra-grande")
        monto("4", "5", "0", "0")
        captura("32-detalle-letra-grande")
        tocar("guardar")
        assertEquals(450_000L, guardado().gastos.last().total)
    }

    @Test
    fun anotarUnGastoYDeshacerlo() {
        val antes = conEjemplo()
        abrir()
        tocar("gaste")
        captura("40-cuanto")
        monto("4", "000")
        escribir("detalle", "Panadería")
        cuenta("fuente", "Efectivo")
        captura("41-detalle")
        tocar("guardar")
        captura("42-anotado")
        val gasto = guardado().gastos.last()
        assertEquals("Panadería", gasto.detalle)
        assertEquals(400_000L, gasto.total)
        assertEquals(LocalDate.now(), gasto.fecha.toLocalDate())
        tocar("deshacer")
        assertEquals(antes, guardado())
    }

    @Test
    fun comprarEnCuotasYPagarUna() {
        conEjemplo()
        abrir("anotar")
        monto("6", "0", "000")
        escribir("detalle", "Auriculares")
        cuenta("fuente", "Visa")
        tocar("cuotas-3")
        captura("50-tarjeta")
        tocar("guardar")
        val deuda = guardado().deudas.last()
        assertEquals(3, deuda.cuotas)
        assertEquals(6_000_000L, deuda.monto)

        abrir("deudas")
        tocar("pagar-Juan")
        captura("51-pagar")
        tocar("guardar")
        assertEquals(0L, guardado().deudas.first { it.acreedor == "Juan" }.restante)
        captura("52-pagada")
    }

    @Test
    fun dividirUnGastoConPlataPrestada() {
        conEjemplo()
        abrir("anotar")
        monto("1", "6", "000")
        cuenta("fuente", "Efectivo")
        tocar("mas-detalles", "dividir", "otra-0-Plata prestada")
        escribir("otra-monto-0", "6000")
        captura("60-dividir")
        tocar("guardar")
        // Falta decir quién prestó: no guarda y lo explica.
        captura("61-falta")
        compose.onNodeWithTag("aviso", useUnmergedTree = true).fetchSemanticsNode()
        escribir("acreedor", "Pedro")
        tocar("guardar")
        val l = guardado()
        val gasto = l.gastos.last()
        assertEquals(1_000_000L, gasto.salio.values.single())
        assertEquals(600_000L, gasto.prestado)
        assertEquals("Pedro", l.deudas.last().acreedor)
    }

    @Test
    fun entraPlataYSePasaDeUnLugarAOtro() {
        val antes = conEjemplo()
        abrir()
        tocar("entro")
        monto("5", "0", "000")
        tocar("origen-Venta")
        cuenta("cuenta", "Banco Nación")
        captura("70-ingreso")
        tocar("guardar")
        val banco = antes.cuentas.first { it.nombre == "Banco Nación" }.id
        val efectivo = antes.cuentas.last { it.nombre == "Efectivo" }.id
        assertEquals(67_000_000L, guardado().saldo(banco))
        assertEquals("Venta", guardado().ingresos.last().nota)

        tocar("pase")
        monto("1", "0", "000")
        cuenta("de", "Banco Nación")
        cuenta("a", "Efectivo")
        captura("71-pase")
        tocar("guardar")
        assertEquals(66_000_000L, guardado().saldo(banco))
        assertEquals(antes.saldo(efectivo) + 1_000_000L, guardado().saldo(efectivo))
        assertEquals("un pase no es un gasto", antes.gastos, guardado().gastos)
    }

    @Test
    fun cambiarYBorrarUnGasto() {
        conEjemplo()
        abrir()
        tocar("movimiento-Supermercado")
        captura("80-movimiento")
        tocarTexto("Cambiar algo")
        captura("81-corregir")
        tocar("cambiar-monto")
        repeat(5) { compose.onNodeWithContentDescription("Borrar el último número").performClick() }
        monto("5", "0", "000")
        tocar("guardar")
        val corregido = guardado().gastos.first { it.detalle == "Supermercado" }
        assertEquals(5_000_000L, corregido.total)
        assertEquals("El chino", corregido.lugar)
        assertEquals("la fecha no cambia", LocalDate.now().minusDays(1), corregido.fecha.toLocalDate())

        tocar("movimiento-Supermercado", "borrar")
        assertTrue("el primer toque solo pregunta", guardado().gastos.any { it.detalle == "Supermercado" })
        tocar("borrar")
        assertNull(guardado().gastos.firstOrNull { it.detalle == "Supermercado" })
    }

    @Test
    fun agregarCambiarYBorrarUnaCuenta() {
        val antes = conEjemplo()
        abrir()
        tocar("agregar-cuenta")
        captura("90-agregar-cuenta")
        tocar("cuenta-tipo-Billetera virtual", "sugerencia-Ualá")
        escribir("cuenta-monto", "20000")
        tocar("guardar-cuenta")
        val nueva = guardado().cuentas.last()
        assertEquals("Ualá", nueva.nombre)
        assertEquals(2_000_000L, guardado().saldo(nueva.id))

        tocar("cuenta-Ualá")
        captura("91-cuenta")
        escribir("cuenta-nombre", "Ualá sueldo")
        tocar("guardar-cuenta")
        assertEquals("Ualá sueldo", guardado().cuentas.last().nombre)

        // Contar: hay menos de lo anotado.
        tocar("cuenta-Ualá sueldo")
        escribir("contado", "15000")
        captura("92-contar")
        tocar("guardar-contado")
        assertEquals(1_500_000L, guardado().saldo(nueva.id))
        tocar("deshacer")
        assertEquals(2_000_000L, guardado().saldo(nueva.id))

        tocar("cuenta-Ualá sueldo", "borrar", "borrar")
        assertEquals(antes.cuentas, guardado().cuentas)
        // Una con gastos no ofrece borrarse.
        tocar("cuenta-Banco Nación")
        assertTrue(compose.onAllNodesWithTag("borrar").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun anotarUnaDeudaEnCuotas() {
        conEjemplo()
        abrir("deudas")
        tocar("nueva-deuda")
        monto("1", "0", "000")
        escribir("deuda-acreedor", "La mueblería")
        tocar("deuda-en-En cuotas")
        escribir("deuda-cuotas", "12")
        escribir("deuda-cuota-actual", "4")
        captura("95-deuda")
        tocar("guardar")
        val d = guardado().deudas.last()
        assertEquals(12, d.cuotas)
        assertEquals(4, d.cuotaActual)
        assertEquals(9_000_000L, d.restante)
        captura("96-deudas")
    }
}
