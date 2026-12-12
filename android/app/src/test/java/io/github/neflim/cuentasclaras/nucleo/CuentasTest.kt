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
private fun compra() = DatosGasto(
    fecha = hora(12),
    detalle = "2 Maruchan, 1 Monster, 2 Aquarius",
    lugar = "Kiosco",
    salio = mapOf(Cuenta.Efectivo to 1_000_000L),
    prestado = 600_000,
    acreedor = "Juan",
    vence = dia(20),
)

class CuentasTest {
    @Test
    fun laCompraDeEjemploGeneraLaDeuda() {
        val l = Libro()
            .agregarIngreso(hora(1), Cuenta.Efectivo, TipoIngreso.Sueldo, 5_000_000)
            .guardarGasto(null, compra())
        assertEquals(4_000_000, l.saldo(Cuenta.Efectivo))
        assertEquals(0, l.saldo(Cuenta.Banco))
        assertEquals(600_000, l.deudaTotal)
        val r = l.resumen(dia(7), dia(13))
        assertEquals(1_600_000, r.total)
        assertEquals(1_000_000L, r.porCuenta[Cuenta.Efectivo])
        assertEquals(600_000, r.prestado)
        assertEquals(7, r.porDia.size)
        assertEquals(1_600_000, r.porDia[5].second)
    }

    @Test
    fun unaCompraPuedeSalirDeVariasCuentas() {
        val datos = compra().copy(
            salio = mapOf(Cuenta.Efectivo to 100L, Cuenta.Banco to 200L, Cuenta.Billetera to 0L),
            prestado = 0,
        )
        val l = Libro().guardarGasto(null, datos)
        assertEquals(300, l.gastos[0].total)
        // Lo que está en cero no se guarda.
        assertEquals(setOf(Cuenta.Efectivo, Cuenta.Banco), l.gastos[0].salio.keys)
        assertEquals(-200, l.saldo(Cuenta.Banco))
    }

    @Test
    fun pagarLaDeudaBajaElSaldoSinContarDosVeces() {
        var l = Libro()
            .agregarIngreso(hora(1), Cuenta.Banco, TipoIngreso.Otro, 1_000_000)
            .guardarGasto(null, compra())
        val deuda = l.deudas[0].id
        assertThrows(Aviso::class.java) { l.pagarDeuda(deuda, hora(13), 700_000, Cuenta.Banco) }
        l = l.pagarDeuda(deuda, hora(13), 200_000, Cuenta.Banco)
        assertEquals(400_000, l.deudaTotal)
        assertEquals(800_000, l.saldo(Cuenta.Banco))
        assertEquals(1_600_000, l.resumen(dia(1), dia(31)).total)
    }

    @Test
    fun corregirOBorrarLaCompraActualizaLaDeuda() {
        var l = Libro().guardarGasto(null, compra())
        val id = l.gastos[0].id
        l = l.guardarGasto(id, compra().copy(prestado = 650_000))
        assertEquals(1, l.gastos.size)
        assertEquals(1, l.deudas.size)
        assertEquals(650_000, l.deudaTotal)

        val deuda = l.deudas[0].id
        assertThrows(Aviso::class.java) { l.borrarDeuda(deuda) }
        l = l.pagarDeuda(deuda, hora(13), 100_000, Cuenta.Efectivo)
        assertThrows(Aviso::class.java) { l.borrarGasto(id) }
        assertThrows(Aviso::class.java) { l.guardarGasto(id, compra().copy(prestado = 0)) }

        l = l.borrarPago(l.deudas[0].pagos[0].id).borrarGasto(id)
        assertTrue(l.gastos.isEmpty() && l.deudas.isEmpty())
    }

    @Test
    fun validaLoQueFalta() {
        for (mala in listOf(
            compra().copy(detalle = " "),
            compra().copy(acreedor = " "),
            compra().copy(salio = emptyMap(), prestado = 0),
            compra().copy(salio = mapOf(Cuenta.Banco to -1L)),
        )) {
            assertThrows(Aviso::class.java) { Libro().guardarGasto(null, mala) }
        }
    }

    @Test
    fun prestamoQueEntraAlSaldo() {
        val l = Libro().agregarDeuda(hora(2), "Juan", "", 900_000, null, Cuenta.Billetera)
        assertEquals(900_000, l.saldo(Cuenta.Billetera))
        assertEquals(900_000, l.deudaTotal)
    }

    @Test
    fun pasarPlataMueveElSaldoSinSerGastoNiIngreso() {
        var l = Libro()
            .agregarIngreso(hora(1), Cuenta.Banco, TipoIngreso.Sueldo, 5_000_000)
            .pasarPlata(hora(2), Cuenta.Banco, Cuenta.Efectivo, 1_000_000)
        assertEquals(4_000_000, l.saldo(Cuenta.Banco))
        assertEquals(1_000_000, l.saldo(Cuenta.Efectivo))
        assertTrue(l.tienePlataCargada(Cuenta.Efectivo))
        assertEquals(5_000_000, l.total)
        val r = l.resumen(dia(1), dia(31))
        assertEquals(0, r.total)
        assertEquals(5_000_000, r.ingresos)

        assertThrows(Aviso::class.java) { l.pasarPlata(hora(3), Cuenta.Banco, Cuenta.Banco, 100) }
        assertThrows(Aviso::class.java) { l.pasarPlata(hora(3), Cuenta.Banco, Cuenta.Efectivo, 0) }
        l = l.borrarPase(l.pases[0].id)
        assertEquals(5_000_000, l.saldo(Cuenta.Banco))
        assertEquals(0, l.saldo(Cuenta.Efectivo))
    }

    @Test
    fun loQueYaHabiaAntesDeUnPaseNoEsUnSobrante() {
        val (l, _) = Libro()
            .pasarPlata(hora(2), Cuenta.Banco, Cuenta.Efectivo, 1_000_000)
            .contarPlata(hora(3), Cuenta.Efectivo, 1_200_000)
        assertTrue(l.ajustes.isEmpty())
        assertEquals(200_000, l.ingresos[0].monto)
        assertEquals(TipoIngreso.SaldoInicial, l.ingresos[0].tipo)
    }

    @Test
    fun contarLaPlataDetectaLoPerdido() {
        val (inicio, _) = Libro().contarPlata(hora(1), Cuenta.Efectivo, 2_000_000)
        assertTrue(inicio.ajustes.isEmpty())
        assertEquals(0, inicio.resumen(dia(1), dia(31)).ingresos)
        val (despues, mensaje) = inicio.contarPlata(hora(5), Cuenta.Efectivo, 1_700_000)
        assertEquals(1_700_000, despues.saldo(Cuenta.Efectivo))
        assertEquals(300_000, despues.resumen(dia(1), dia(31)).perdido)
        assertEquals("Faltan \$3.000: quedó como plata perdida", mensaje)
    }

    @Test
    fun elPrimerConteoDespuesDeComprarNoEsUnSobrante() {
        val (l, _) = Libro().guardarGasto(null, compra()).contarPlata(hora(13), Cuenta.Efectivo, 3_000_000)
        assertEquals(3_000_000, l.saldo(Cuenta.Efectivo))
        assertTrue(l.ajustes.isEmpty())
        assertEquals(TipoIngreso.SaldoInicial, l.ingresos[0].tipo)
    }

    @Test
    fun semanasDeLunesADomingoYMesesCompletos() {
        assertEquals(dia(7) to dia(13), semana(dia(12)))
        assertEquals(dia(7) to dia(13), semana(dia(7)))
        assertEquals(dia(1) to dia(31), mes(dia(12)))
        assertEquals(29, mes(LocalDate.of(2028, 2, 10)).second.dayOfMonth)
    }

    @Test
    fun lasDeudasSinFechaVanAlFinal() {
        var l = Libro()
        for ((quien, vence) in listOf("sin fecha" to null, "tarde" to dia(30), "pronto" to dia(14))) {
            l = l.agregarDeuda(hora(1), quien, "", 100, vence, null)
        }
        assertEquals(listOf("pronto", "tarde", "sin fecha"), l.deudasPendientes().map { it.acreedor })
    }

    @Test
    fun textosDeVencimiento() {
        assertEquals("Vence hoy" to Urgencia.Pronto, vencimiento(dia(12), dia(12)))
        assertEquals(Urgencia.Vencida, vencimiento(dia(10), dia(12)).second)
        assertEquals("Vence el 30/12/2026" to Urgencia.Tranqui, vencimiento(dia(30), dia(12)))
    }

    @Test
    fun entiendeLasFormasDeEscribirPlata() {
        val casos = mapOf(
            "10000" to 10_000L, "10.000" to 10_000L, "10mil" to 10_000L, "10 mil" to 10_000L,
            "10k" to 10_000L, "$ 6.000" to 6_000L, "1,5 mil" to 1_500L, "1.5mil" to 1_500L,
            "1.250.000" to 1_250_000L, "6" to 6L, "" to 0L,
        )
        for ((texto, pesos) in casos) assertEquals(texto, pesos * 100, parsearMonto(texto))
        assertEquals(650_050, parsearMonto("6.500,50"))
        assertEquals(50, parsearMonto("0,5"))
    }

    @Test
    fun rechazaLoAmbiguo() {
        for (texto in listOf(
            "10.50", "1.00.000", "abc", "-500", "1,234", "mil", ",5", "99999999999999999",
            "999999999999999999999",
        )) {
            assertThrows(texto, Aviso::class.java) { parsearMonto(texto) }
        }
    }

    @Test
    fun formateaALaArgentina() {
        assertEquals("\$10.000", formatear(1_000_000))
        assertEquals("-\$6.500,50", formatear(-650_050))
        assertEquals("\$0", formatear(0))
        assertEquals("1.234.567", paraEditar(123_456_700))
    }

    @Test
    fun exportaElGastoConSusPartes() {
        val fecha = LocalDateTime.of(2026, 12, 12, 13, 14)
        val l = Libro()
            .guardarGasto(
                null,
                DatosGasto(fecha, "=2 \"Monster\"", "Kiosco", mapOf(Cuenta.Banco to 1_000_000L), 600_050, "Juan"),
            )
            .pasarPlata(fecha.plusHours(1), Cuenta.Banco, Cuenta.Efectivo, 500_000)
        val texto = csv(l)
        assertTrue(texto.contains("Efectivo;Banco;Billetera virtual;Prestado;Total"))
        assertTrue(
            texto.contains(
                "12/12/2026;13:14;\"Gasto\";\"'=2 \"\"Monster\"\"\";\"Kiosco\";\"\";\"10000\";\"\";\"6000,50\";\"16000,50\"",
            ),
        )
        assertTrue(texto.contains("\"Pase\";\"Banco a Efectivo\";\"\";\"5000\";\"-5000\";\"\";\"\";\"\""))
    }
}

class DatosTest {
    @get:Rule
    val carpeta = TemporaryFolder()

    @Test
    fun leeYVuelveAGuardarTodo() {
        val texto = javaClass.getResource("/datos-de-ejemplo.json")
        assertNotNull(texto)
        val l = libroDesdeJson(texto!!.readText())
        assertEquals(68_500_000, l.saldo(Cuenta.Banco))
        assertEquals(5_800_000, l.saldo(Cuenta.Efectivo))
        assertEquals(3_500_000, l.saldo(Cuenta.Billetera))
        assertEquals(77_800_000, l.total)
        assertEquals(400_000, l.deudaTotal)
        assertEquals(dia(15), l.deudas[0].vence)
        assertEquals(l, libroDesdeJson(l.aJson()))
    }

    @Test
    fun noAbreUnaCopiaDeLaVersionParaDos() {
        val deLaOtra = "{\"version\": 1, \"ultimo_id\": 0, \"nombre_ella\": \"Ella\", \"gastos\": []}"
        assertThrows(Aviso::class.java) { libroDesdeJson(deLaOtra) }
    }

    @Test
    fun guardaVuelveALeerYNoPisaUnArchivoRoto() {
        val almacen = Almacen(carpeta.root)
        val l = Libro().agregarIngreso(hora(1), Cuenta.Banco, TipoIngreso.Sueldo, 500, "x")
        almacen.guardar(l)
        assertEquals(l, almacen.cargar())

        File(carpeta.root, "datos.json").writeText("{roto")
        assertThrows(Aviso::class.java) { almacen.cargar() }
        assertEquals("{roto", File(carpeta.root, "datos.json").readText())
    }

    @Test
    fun restaurarGuardaLoAnteriorYRechazaOtrosArchivos() {
        val almacen = Almacen(carpeta.root)
        val viejo = Libro().agregarDeuda(hora(1), "Juan", "", 100, null, null)
        almacen.guardar(viejo)
        assertThrows(Aviso::class.java) { almacen.restaurar("{\"otra\": 1}") }
        assertThrows(Aviso::class.java) { almacen.restaurar("Fecha;Hora") }
        assertEquals(viejo, almacen.cargar())

        val nuevo = Libro().agregarIngreso(hora(2), Cuenta.Efectivo, TipoIngreso.Otro, 700)
        assertEquals(nuevo, almacen.restaurar(nuevo.aJson()))
        assertEquals(nuevo, almacen.cargar())
        val copias = File(carpeta.root, "respaldos").listFiles()!!
        assertTrue(copias.any { libroDesdeJson(it.readText()) == viejo })
    }
}
