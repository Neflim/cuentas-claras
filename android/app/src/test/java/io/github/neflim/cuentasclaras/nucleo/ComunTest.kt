package io.github.neflim.cuentasclaras.nucleo

import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private fun diaComun(d: Int) = LocalDate.of(2026, 12, d)
private fun horaComun(d: Int) = diaComun(d).atTime(13, 0)

class ComunTest {
    @get:Rule
    val carpeta = TemporaryFolder()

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
        // Con punto, como en los teclados que no tienen coma.
        assertEquals(1_050, parsearMonto("10.50"))
        assertEquals(1_050, parsearMonto("10.5"))
        assertEquals(1_050, parsearMonto("10,50"))
    }

    @Test
    fun rechazaLoAmbiguo() {
        for (texto in listOf(
            "1.00.000", "abc", "-500", "1,234", "mil", ",5", "99999999999999999",
            "999999999999999999999", "10.", "1.5.0",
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
    fun semanasDeLunesADomingoYMesesCompletos() {
        assertEquals(diaComun(7) to diaComun(13), semana(diaComun(12)))
        assertEquals(diaComun(7) to diaComun(13), semana(diaComun(7)))
        assertEquals(diaComun(1) to diaComun(31), mes(diaComun(12)))
        assertEquals(29, mes(LocalDate.of(2028, 2, 10)).second.dayOfMonth)
    }

    @Test
    fun textosDeVencimiento() {
        assertEquals("Vence hoy" to Urgencia.Pronto, vencimiento(diaComun(12), diaComun(12)))
        assertEquals(Urgencia.Vencida, vencimiento(diaComun(10), diaComun(12)).second)
        assertEquals("Vence el 30/12/2026" to Urgencia.Tranqui, vencimiento(diaComun(30), diaComun(12)))
    }

    @Test
    fun deudaEnCeroOCuotasCeroNoDividePorCero() {
        val cero = Deuda(
            id = 99,
            fecha = horaComun(1),
            acreedor = "X",
            motivo = "",
            monto = 0,
            vence = null,
            gastoId = null,
            entroA = null,
            cuotas = 3,
        )
        assertEquals(0L, cero.aPagarAhora)
        assertEquals(0L, cero.restante)
        val cuotasCero = cero.copy(monto = 1000, cuotas = 0)
        assertEquals(1000L, cuotasCero.valorCuota)
        assertEquals(1000L, cuotasCero.aPagarAhora)
    }

    @Test
    fun protegeFormulasConGuionYExportaPrestamosIngresados() {
        val fecha = LocalDateTime.of(2026, 12, 12, 14, 0)
        val cuentaId = Libro().cuentasConSaldo.first().id
        val l = Libro().agregarDeuda(fecha, "Juan", "-SUM(A1,A2)", 500_000, null, cuentaId)
        val texto = csv(l)
        assertTrue(texto.contains("\"Préstamo\";\"'-SUM(A1,A2)\";\"Juan\""))
        assertTrue(texto.contains("\"5000\""))
    }

    @Test
    fun saldosEnUnaPasadaCoincidenConSaldoIndividual() {
        val base = Libro()
        val c1 = base.cuentasConSaldo.first().id
        val l = base
            .agregarCuenta("Billetera Extra", TipoCuenta.Billetera)
            .let { lb ->
                val c2 = lb.cuentas.last().id
                lb.agregarIngreso(horaComun(1), c1, TipoIngreso.Sueldo, 5_000_000)
                    .pasarPlata(horaComun(2), c1, c2, 1_500_000)
                    .agregarDeuda(horaComun(3), "Juan", "Prestamo", 400_000, null, c2)
                    .guardarGasto(null, DatosGasto(horaComun(4), "Comida", "", mapOf(c1 to 200_000L)))
            }
        val mapa = l.saldos()
        for (c in l.cuentasConSaldo) {
            assertEquals(l.saldo(c.id), mapa[c.id])
        }
    }

    @Test
    fun podaRespaldosViejos() {
        val almacen = Almacen(carpeta.root)
        val respaldos = File(carpeta.root, "respaldos").apply { mkdirs() }
        for (d in 1..5) {
            File(respaldos, "datos-2026-12-0$d.json").writeText("{}")
        }
        almacen.podarRespaldos("datos-", 3)
        val restantes = respaldos.listFiles()!!.map { it.name }.sorted()
        assertEquals(
            listOf("datos-2026-12-03.json", "datos-2026-12-04.json", "datos-2026-12-05.json"),
            restantes,
        )
    }

    @Test
    fun elTecladoArmaElMonto() {
        fun escribir(vararg teclas: String) = teclas.fold("") { t, tecla -> teclear(t, tecla) }
        assertEquals("4500", escribir("4", "5", "0", "0"))
        assertEquals("10000", escribir("1", "0", TECLA_MILES))
        assertEquals("", escribir("0", TECLA_MILES))
        assertEquals("45", escribir("4", "5", "0", TECLA_BORRAR))
        assertEquals("", escribir(TECLA_BORRAR))
        // Centavos: una sola coma y dos cifras.
        assertEquals("10,55", escribir("1", "0", TECLA_COMA, "5", TECLA_COMA, "5", "9", TECLA_MILES))
        assertEquals("0,5", escribir(TECLA_COMA, "5"))
        assertEquals("999999999999", escribir(*Array(13) { "9" }))
    }

    @Test
    fun loEscritoSeMuestraYSeGuardaIgual() {
        assertEquals("\$0", montoEscrito(""))
        assertEquals("\$12.500", montoEscrito("12500"))
        assertEquals("\$1.234.567,5", montoEscrito("1234567,5"))
        assertEquals("\$10,", montoEscrito("10,"))
        assertEquals(1_000, parsearMonto("10,"))
        for (centavos in listOf(1L, 1_050L, 450_000L, 123_456_789L)) {
            assertEquals(centavos, parsearMonto(paraTeclado(centavos)))
        }
    }

    @Test
    fun detectaVersionMasNuevaParaCadaVariante() {
        assertTrue(esVersionMasNueva("0.2.2", "0.2.1"))
        assertTrue(esVersionMasNueva("v0.2.10-build.20", "0.2.2"))
        assertTrue(!esVersionMasNueva("0.2.2", "0.2.2"))
        assertTrue(!esVersionMasNueva("0.2.0", "0.2.1"))

        val json = """{
            "pareja": {"archivo":"descargas/cuentas-claras-para-dos.apk","version":"0.3.0"},
            "individual": {"archivo":"descargas/cuentas-claras-individual.apk","version":"0.3.0"}
        }"""
        assertEquals(
            ActualizacionDisponible("0.3.0", "$URL_PAGINA/descargas/cuentas-claras-para-dos.apk"),
            leerActualizacion(json, "pareja", "0.2.2-build.18"),
        )
        assertEquals(
            ActualizacionDisponible("0.3.0", "$URL_PAGINA/descargas/cuentas-claras-individual.apk"),
            leerActualizacion(json, "individual", "0.2.2-build.18"),
        )
        assertNull(leerActualizacion(json, "pareja", "0.3.0"))
        assertNull(leerActualizacion("roto", "pareja", "0.2.2"))
    }
}
