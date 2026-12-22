package io.github.neflim.cuentasclaras.nucleo

import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private fun dia(d: Int) = LocalDate.of(2026, 12, d)
private fun hora(d: Int) = dia(d).atTime(13, 0)

// Igual que en la versión de PC: efectivo de cada uno (1 y 2), Mercado Pago
// de ella (3) y una Visa tuya (4).
private const val EFECTIVO_ELLA = 1L
private const val EFECTIVO_YO = 2L
private const val MP = 3L
private const val VISA = 4L

private fun libro() = Libro()
    .agregarCuenta("Mercado Pago", TipoCuenta.Billetera, Persona.Ella)
    .agregarCuenta("Visa", TipoCuenta.Tarjeta, Persona.Yo)

private fun compra() = DatosGasto(
    fecha = hora(12),
    detalle = "2 Maruchan, 1 Monster, 2 Aquarius",
    lugar = "Kiosco",
    salio = mapOf(EFECTIVO_ELLA to 1_000_000L),
    prestado = 600_000,
    acreedor = "Juan",
    vence = dia(20),
)

class ParejaTest {
    @Test
    fun laCompraDeEjemploGeneraLaDeuda() {
        val l = libro()
            .agregarIngreso(hora(1), EFECTIVO_ELLA, TipoIngreso.Sueldo, 5_000_000)
            .guardarGasto(null, compra())
        assertEquals(4_000_000, l.saldoDe(Persona.Ella))
        assertEquals(0, l.saldo(EFECTIVO_YO))
        assertEquals(600_000, l.deudaTotal)
        val r = l.resumen(dia(7), dia(13))
        assertEquals(1_600_000, r.total)
        assertEquals(1_000_000, r.deElla)
        assertEquals(600_000, r.prestado)
        assertEquals(5_000_000, l.resumen(dia(1), dia(31)).ingresosElla)
    }

    @Test
    fun cuentasDeCadaUno() {
        var l = libro()
        assertThrows(Aviso::class.java) { l.agregarCuenta("mercado pago", TipoCuenta.Billetera, Persona.Ella) }
        // Los dos pueden tener una cuenta con el mismo nombre.
        l = l.agregarCuenta("Mercado Pago", TipoCuenta.Billetera, Persona.Yo)
        val mpMio = l.cuentas.last().id
        assertEquals("Mercado Pago (Yo)", l.etiqueta(mpMio))
        assertEquals("Visa", l.etiqueta(VISA))
        l = l.agregarIngreso(hora(1), MP, TipoIngreso.Otro, 100)
        assertThrows(Aviso::class.java) { l.borrarCuenta(MP) }
        assertThrows(Aviso::class.java) { l.cambiarCuenta(MP, "MP", TipoCuenta.Tarjeta, Persona.Ella) }
        l = l.cambiarCuenta(MP, "MP", TipoCuenta.Billetera, Persona.Ella).borrarCuenta(mpMio)
        // Cada uno se queda con al menos una cuenta con saldo.
        assertThrows(Aviso::class.java) { l.borrarCuenta(EFECTIVO_YO) }
        assertThrows(Aviso::class.java) { l.cambiarCuenta(EFECTIVO_YO, "Efectivo", TipoCuenta.Efectivo, Persona.Ella) }
    }

    @Test
    fun compraConTarjetaEnCuotas() {
        var l = libro().agregarIngreso(hora(1), EFECTIVO_YO, TipoIngreso.Sueldo, 10_000_000)
        l = l.guardarGasto(
            null,
            DatosGasto(hora(5), "Zapatillas", "", mapOf(VISA to 9_000_000L), vence = LocalDate.of(2027, 1, 10), cuotas = 3),
        )
        assertEquals(9_000_000, l.resumen(dia(1), dia(31)).mio)
        assertEquals(10_000_000, l.saldo(EFECTIVO_YO))
        val d = l.deudas.single()
        assertEquals(VISA, d.tarjeta)
        assertEquals(3_000_000, d.valorCuota)
        l = l.pagarDeuda(d.id, hora(20), 3_000_000, EFECTIVO_YO)
        assertEquals(2, l.deudas.single().cuotaActual)
        assertEquals(LocalDate.of(2027, 2, 10), l.deudas.single().proximoVence)
        assertThrows(Aviso::class.java) { l.pagarDeuda(d.id, hora(21), 100, VISA) }
    }

    @Test
    fun deudaEnCuotasQueYaVenia() {
        val l = libro().agregarDeuda(hora(1), "Frávega", "Heladera", 12_000_000, dia(15), null, 12, 3)
        val d = l.deudas.single()
        assertEquals(4, d.cuotaActual)
        assertEquals(9_000_000, d.restante)
        val parcial = l.pagarDeuda(d.id, hora(2), 400_000, EFECTIVO_YO).deudas.single()
        assertEquals(4, parcial.cuotaActual)
        assertEquals(600_000, parcial.aPagarAhora)
    }

    @Test
    fun pasarPlataEntreCuentasYEntreUstedes() {
        var l = libro().agregarIngreso(hora(1), MP, TipoIngreso.Sueldo, 5_000_000)
        l = l.pasarPlata(hora(2), MP, EFECTIVO_YO, 1_000_000)
        assertEquals(4_000_000, l.saldoDe(Persona.Ella))
        assertEquals(1_000_000, l.saldoDe(Persona.Yo))
        assertEquals(0, l.resumen(dia(1), dia(31)).total)
        assertThrows(Aviso::class.java) { l.pasarPlata(hora(3), MP, VISA, 100) }
    }

    @Test
    fun corregirOBorrarLaCompraActualizaLaDeuda() {
        var l = libro().guardarGasto(null, compra())
        val id = l.gastos[0].id
        l = l.guardarGasto(id, compra().copy(salio = mapOf(EFECTIVO_ELLA to 1_000_000L, VISA to 650_000L), prestado = 0, cuotas = 6))
        assertEquals(VISA, l.deudas.single().tarjeta)
        val deuda = l.deudas[0].id
        l = l.pagarDeuda(deuda, hora(13), 100_000, EFECTIVO_YO)
        assertThrows(Aviso::class.java) { l.borrarGasto(id) }
        l = l.borrarPago(l.deudas[0].pagos[0].id).borrarGasto(id)
        assertTrue(l.gastos.isEmpty() && l.deudas.isEmpty())
    }

    @Test
    fun contarLaPlataDetectaLoPerdido() {
        val (inicio, _) = libro().contarPlata(hora(1), EFECTIVO_YO, 2_000_000)
        assertTrue(inicio.ajustes.isEmpty())
        val (despues, mensaje) = inicio.contarPlata(hora(5), EFECTIVO_YO, 1_700_000)
        assertEquals(1_700_000, despues.saldo(EFECTIVO_YO))
        assertEquals(300_000, despues.resumen(dia(1), dia(31)).perdido)
        assertEquals("Faltan \$3.000: quedó como plata perdida", mensaje)
    }

    @Test
    fun unaCuentaConSoloElSaldoInicialSePuedeBorrar() {
        var l = libro().agregarIngreso(hora(1), MP, TipoIngreso.SaldoInicial, 5_000)
        assertTrue(l.sePuedeBorrar(MP))
        val sin = l.borrarCuenta(MP)
        assertEquals(null, sin.cuenta(MP))
        assertTrue(sin.ingresos.isEmpty())
        // Con un gasto ya no: se perdería.
        l = l.guardarGasto(null, compra().copy(salio = mapOf(MP to 1_000L), prestado = 0))
        assertTrue(!l.sePuedeBorrar(MP))
        assertThrows(Aviso::class.java) { l.borrarCuenta(MP) }
        // Y la única con plata, tampoco.
        assertTrue(!Libro().sePuedeBorrar(1))
    }

    @Test
    fun exportaConLaCuentaDeCadaUno() {
        val fecha = LocalDateTime.of(2026, 12, 12, 13, 14)
        val l = Libro().guardarGasto(null, DatosGasto(fecha, "=2 \"Monster\"", "Kiosco", mapOf(1L to 1_000_000L), 600_050, "Juan"))
        val texto = csv(l)
        assertTrue(texto.contains("\"Efectivo (Ella)\";\"Efectivo (Yo)\";Prestado;Total"))
        assertTrue(
            texto.contains(
                "12/12/2026;13:14;\"Gasto\";\"'=2 \"\"Monster\"\"\";\"Kiosco\";\"10000\";\"\";\"6000,50\";\"16000,50\"",
            ),
        )
    }
}

class ParejaDatosTest {
    @get:Rule
    val carpeta = TemporaryFolder()

    @Test
    fun abreLosDatosDeLaPrimeraVersion() {
        val texto = javaClass.getResource("/datos-version-1.json")
        assertNotNull(texto)
        val l = libroDesdeJson(texto!!.readText())
        val (ella, yo) = l.cuentas.map { it.id }
        assertEquals(49_000_000, l.saldo(ella))
        assertEquals(1_600_000, l.saldo(yo))
        assertEquals(1_600_000, l.saldoDe(Persona.Yo))
        assertEquals(400_000, l.deudaTotal)
        assertEquals(dia(15), l.deudas[0].vence)
        assertEquals(l, libroDesdeJson(l.aJson()))
    }

    @Test
    fun guardaYVuelveALeerTodo() {
        val l = libro()
            .agregarIngreso(hora(1), MP, TipoIngreso.Sueldo, 5_000_000, "diciembre")
            .guardarGasto(null, compra().copy(salio = mapOf(VISA to 300L, MP to 50L), prestado = 0, cuotas = 3))
            .agregarDeuda(hora(2), "Frávega", "Heladera", 12_000_000, dia(15), null, 12, 3)
            .pasarPlata(hora(3), MP, EFECTIVO_YO, 1_000)
            .conNombres("Ana", "Josu")
        assertEquals(l, libroDesdeJson(l.aJson()))
    }

    @Test
    fun noAbreCopiasInvalidasODeLaIndividual() {
        assertThrows(Aviso::class.java) { libroDesdeJson("{\"app\": \"cuentas-claras-individual\", \"version\": 2, \"gastos\": []}") }
        assertThrows(Aviso::class.java) { libroDesdeJson("{\"version\": 0, \"gastos\": []}") }
        assertThrows(Aviso::class.java) { libroDesdeJson("{\"version\": 3, \"gastos\": []}") }
        assertThrows(Aviso::class.java) { libroDesdeJson("{\"version\": 2, \"cuentas\": [], \"gastos\": []}") }
    }

    @Test
    fun guardaVuelveALeerYNoPisaUnArchivoRoto() {
        val almacen = Almacen(carpeta.root)
        val l = libro().agregarIngreso(hora(1), EFECTIVO_ELLA, TipoIngreso.Sueldo, 500, "x")
        almacen.guardar(l)
        assertEquals(l, almacen.cargar())
        File(carpeta.root, "datos.json").writeText("{roto")
        assertThrows(Aviso::class.java) { almacen.cargar() }
        assertEquals("{roto", File(carpeta.root, "datos.json").readText())
    }

    @Test
    fun restaurarGuardaLoAnteriorYRechazaOtrosArchivos() {
        val almacen = Almacen(carpeta.root)
        val viejo = libro().agregarDeuda(hora(1), "Juan", "", 100, null, null)
        almacen.guardar(viejo)
        assertThrows(Aviso::class.java) { almacen.restaurar("{\"otra\": 1}") }
        assertEquals(viejo, almacen.cargar())
        val nuevo = libro().conNombres("Ana", "Josu")
        assertEquals(nuevo, almacen.restaurar(nuevo.aJson()))
        assertTrue(File(carpeta.root, "respaldos").listFiles()!!.any { libroDesdeJson(it.readText()) == viejo })
    }
}
