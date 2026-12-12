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

/** Efectivo (1, viene de fábrica), Banco (2), Mercado Pago (3) y una Visa (4). */
private fun libro() = Libro()
    .agregarCuenta("Banco", TipoCuenta.Banco)
    .agregarCuenta("Mercado Pago", TipoCuenta.Billetera)
    .agregarCuenta("Visa", TipoCuenta.Tarjeta)

private const val EFECTIVO = 1L
private const val BANCO = 2L
private const val MP = 3L
private const val VISA = 4L

private fun compra() = DatosGasto(
    fecha = hora(12),
    detalle = "2 Maruchan, 1 Monster, 2 Aquarius",
    lugar = "Kiosco",
    salio = mapOf(EFECTIVO to 1_000_000L),
    prestado = 600_000,
    acreedor = "Juan",
    vence = dia(20),
)

class CuentasTest {
    @Test
    fun laCompraDeEjemploGeneraLaDeuda() {
        val l = libro()
            .agregarIngreso(hora(1), EFECTIVO, TipoIngreso.Sueldo, 5_000_000)
            .guardarGasto(null, compra())
        assertEquals(4_000_000, l.saldo(EFECTIVO))
        assertEquals(0, l.saldo(BANCO))
        assertEquals(600_000, l.deudaTotal)
        val r = l.resumen(dia(7), dia(13))
        assertEquals(1_600_000, r.total)
        assertEquals(1_000_000L, r.porCuenta[EFECTIVO])
        assertEquals(600_000, r.prestado)
        assertEquals(1_600_000, r.porDia[5].second)
    }

    @Test
    fun cuentasConNombre() {
        var l = libro()
        assertEquals(listOf("Efectivo", "Banco", "Mercado Pago"), l.cuentasConSaldo.map { it.nombre })
        assertThrows(Aviso::class.java) { l.agregarCuenta("mercado pago", TipoCuenta.Billetera) }
        assertThrows(Aviso::class.java) { l.agregarCuenta(" ", TipoCuenta.Banco) }
        l = l.cambiarCuenta(MP, "MP", TipoCuenta.Billetera).agregarIngreso(hora(1), MP, TipoIngreso.Otro, 100)
        assertEquals("MP", l.cuenta(MP)!!.nombre)
        // Usada no se borra ni pasa a ser tarjeta; sin usar, sí.
        assertThrows(Aviso::class.java) { l.borrarCuenta(MP) }
        assertThrows(Aviso::class.java) { l.cambiarCuenta(MP, "MP", TipoCuenta.Tarjeta) }
        l = l.borrarCuenta(BANCO)
        assertEquals(null, l.cuenta(BANCO))
        // Siempre queda al menos una cuenta con saldo.
        val sola = Libro()
        assertThrows(Aviso::class.java) { sola.borrarCuenta(EFECTIVO) }
        assertThrows(Aviso::class.java) { sola.cambiarCuenta(EFECTIVO, "Efectivo", TipoCuenta.Tarjeta) }
    }

    @Test
    fun unaCompraPuedeSalirDeVariasCuentas() {
        val datos = compra().copy(salio = mapOf(EFECTIVO to 100L, BANCO to 200L, MP to 0L), prestado = 0)
        val l = libro().guardarGasto(null, datos)
        assertEquals(300, l.gastos[0].total)
        assertEquals(setOf(EFECTIVO, BANCO), l.gastos[0].salio.keys)
        assertEquals(-200, l.saldo(BANCO))
    }

    @Test
    fun compraConTarjetaEnCuotas() {
        var l = libro().agregarIngreso(hora(1), BANCO, TipoIngreso.Sueldo, 10_000_000)
        val zapatillas = DatosGasto(
            hora(5), "Zapatillas", "Shopping", mapOf(VISA to 9_000_000L), vence = dia(10).plusMonths(1), cuotas = 3,
        )
        l = l.guardarGasto(null, zapatillas)
        // Cuenta como gasto el día de la compra, pero no baja ningún saldo todavía.
        assertEquals(9_000_000, l.resumen(dia(1), dia(31)).total)
        assertEquals(10_000_000, l.saldo(BANCO))
        val d = l.deudas.single()
        assertEquals(VISA, d.tarjeta)
        assertEquals("Visa", d.acreedor)
        assertEquals(3_000_000, d.valorCuota)
        assertEquals(1, d.cuotaActual)
        assertEquals(9_000_000, l.deudaDeTarjeta(VISA))

        l = l.pagarDeuda(d.id, hora(20), 3_000_000, BANCO)
        val pagada = l.deudas.single()
        assertEquals(2, pagada.cuotaActual)
        assertEquals(LocalDate.of(2027, 2, 10), pagada.proximoVence)
        assertEquals(7_000_000, l.saldo(BANCO))
        assertThrows(Aviso::class.java) { l.pagarDeuda(d.id, hora(21), 100, VISA) }

        // Renombrar la tarjeta cambia el nombre en sus deudas.
        assertEquals("Visa Galicia", l.cambiarCuenta(VISA, "Visa Galicia", TipoCuenta.Tarjeta).deudas[0].acreedor)
    }

    @Test
    fun unaSolaTarjetaYNoJuntoConPrestada() {
        val l = libro().agregarCuenta("Master", TipoCuenta.Tarjeta)
        val dos = compra().copy(salio = mapOf(VISA to 100L, 5L to 100L), prestado = 0)
        assertThrows(Aviso::class.java) { l.guardarGasto(null, dos) }
        val mezclada = compra().copy(salio = mapOf(VISA to 100L))
        assertThrows(Aviso::class.java) { l.guardarGasto(null, mezclada) }
        assertThrows(Aviso::class.java) { l.agregarIngreso(hora(1), VISA, TipoIngreso.Sueldo, 100) }
    }

    @Test
    fun deudaEnCuotasQueYaVenia() {
        // 12 cuotas de $10.000; ya pagó 3 antes de usar la app.
        val l = libro().agregarDeuda(hora(1), "Frávega", "Heladera", 12_000_000, dia(15), null, 12, 3)
        val d = l.deudas.single()
        assertEquals(4, d.cuotaActual)
        assertEquals(9_000_000, d.restante)
        assertEquals(9_000_000, l.deudaTotal)
        assertEquals(1_000_000, d.aPagarAhora)
        assertThrows(Aviso::class.java) { libro().agregarDeuda(hora(1), "X", "", 100, null, null, 3, 3) }
        assertThrows(Aviso::class.java) { libro().agregarDeuda(hora(1), "X", "", 100, null, null, 0, 0) }

        // Un pago parcial no salta de cuota.
        val parcial = l.pagarDeuda(d.id, hora(2), 400_000, EFECTIVO).deudas.single()
        assertEquals(4, parcial.cuotaActual)
        assertEquals(600_000, parcial.aPagarAhora)
    }

    @Test
    fun lasCuotasDanElTotalJusto() {
        val l = libro().guardarGasto(null, compra().copy(salio = mapOf(VISA to 1_000L), prestado = 0, cuotas = 3))
        var d = l.deudas.single()
        assertEquals(334, d.valorCuota)
        var libro = l
        repeat(3) {
            libro = libro.pagarDeuda(d.id, hora(13), libro.deudas.single().aPagarAhora, EFECTIVO)
        }
        d = libro.deudas.single()
        assertEquals(0, d.restante)
        assertEquals(-1_000, libro.saldo(EFECTIVO))
    }

    @Test
    fun pagarLaDeudaBajaElSaldoSinContarDosVeces() {
        var l = libro()
            .agregarIngreso(hora(1), BANCO, TipoIngreso.Otro, 1_000_000)
            .guardarGasto(null, compra())
        val deuda = l.deudas[0].id
        assertThrows(Aviso::class.java) { l.pagarDeuda(deuda, hora(13), 700_000, BANCO) }
        l = l.pagarDeuda(deuda, hora(13), 200_000, BANCO)
        assertEquals(400_000, l.deudaTotal)
        assertEquals(800_000, l.saldo(BANCO))
        assertEquals(1_600_000, l.resumen(dia(1), dia(31)).total)
    }

    @Test
    fun corregirOBorrarLaCompraActualizaLaDeuda() {
        var l = libro().guardarGasto(null, compra())
        val id = l.gastos[0].id
        l = l.guardarGasto(id, compra().copy(prestado = 650_000))
        assertEquals(1, l.gastos.size)
        assertEquals(1, l.deudas.size)
        assertEquals(650_000, l.deudaTotal)

        // Pasar la parte prestada a la tarjeta, en 6 cuotas.
        l = l.guardarGasto(id, compra().copy(salio = mapOf(EFECTIVO to 1_000_000L, VISA to 650_000L), prestado = 0, cuotas = 6))
        assertEquals(VISA, l.deudas.single().tarjeta)
        assertEquals(6, l.deudas.single().cuotas)

        val deuda = l.deudas[0].id
        assertThrows(Aviso::class.java) { l.borrarDeuda(deuda) }
        l = l.pagarDeuda(deuda, hora(13), 100_000, EFECTIVO)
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
            compra().copy(salio = mapOf(BANCO to -1L)),
            compra().copy(salio = mapOf(99L to 100L)),
            compra().copy(cuotas = 0),
        )) {
            assertThrows(Aviso::class.java) { libro().guardarGasto(null, mala) }
        }
    }

    @Test
    fun prestamoQueEntraAlSaldo() {
        val l = libro().agregarDeuda(hora(2), "Juan", "", 900_000, null, MP)
        assertEquals(900_000, l.saldo(MP))
        assertEquals(900_000, l.deudaTotal)
    }

    @Test
    fun pasarPlataMueveElSaldoSinSerGastoNiIngreso() {
        var l = libro()
            .agregarIngreso(hora(1), BANCO, TipoIngreso.Sueldo, 5_000_000)
            .pasarPlata(hora(2), BANCO, EFECTIVO, 1_000_000)
        assertEquals(4_000_000, l.saldo(BANCO))
        assertEquals(1_000_000, l.saldo(EFECTIVO))
        assertTrue(l.tienePlataCargada(EFECTIVO))
        assertEquals(5_000_000, l.total)
        val r = l.resumen(dia(1), dia(31))
        assertEquals(0, r.total)
        assertEquals(5_000_000, r.ingresos)

        assertThrows(Aviso::class.java) { l.pasarPlata(hora(3), BANCO, BANCO, 100) }
        assertThrows(Aviso::class.java) { l.pasarPlata(hora(3), BANCO, EFECTIVO, 0) }
        assertThrows(Aviso::class.java) { l.pasarPlata(hora(3), BANCO, VISA, 100) }
        l = l.borrarPase(l.pases[0].id)
        assertEquals(5_000_000, l.saldo(BANCO))
        assertEquals(0, l.saldo(EFECTIVO))
    }

    @Test
    fun loQueYaHabiaAntesDeUnPaseNoEsUnSobrante() {
        val (l, _) = libro()
            .pasarPlata(hora(2), BANCO, EFECTIVO, 1_000_000)
            .contarPlata(hora(3), EFECTIVO, 1_200_000)
        assertTrue(l.ajustes.isEmpty())
        assertEquals(200_000, l.ingresos[0].monto)
        assertEquals(TipoIngreso.SaldoInicial, l.ingresos[0].tipo)
    }

    @Test
    fun contarLaPlataDetectaLoPerdido() {
        val (inicio, _) = libro().contarPlata(hora(1), EFECTIVO, 2_000_000)
        assertTrue(inicio.ajustes.isEmpty())
        assertEquals(0, inicio.resumen(dia(1), dia(31)).ingresos)
        val (despues, mensaje) = inicio.contarPlata(hora(5), EFECTIVO, 1_700_000)
        assertEquals(1_700_000, despues.saldo(EFECTIVO))
        assertEquals(300_000, despues.resumen(dia(1), dia(31)).perdido)
        assertEquals("Faltan \$3.000: quedó como plata perdida", mensaje)
    }

    @Test
    fun elPrimerConteoDespuesDeComprarNoEsUnSobrante() {
        val (l, _) = libro().guardarGasto(null, compra()).contarPlata(hora(13), EFECTIVO, 3_000_000)
        assertEquals(3_000_000, l.saldo(EFECTIVO))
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
        var l = libro()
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
    fun exportaElGastoConSusPartes() {
        val fecha = LocalDateTime.of(2026, 12, 12, 13, 14)
        val l = libro()
            .guardarGasto(null, DatosGasto(fecha, "=2 \"Monster\"", "Kiosco", mapOf(BANCO to 1_000_000L), 600_050, "Juan"))
            .pasarPlata(fecha.plusHours(1), BANCO, EFECTIVO, 500_000)
        val texto = csv(l)
        assertTrue(texto.contains("\"Efectivo\";\"Banco\";\"Mercado Pago\";\"Visa\";Prestado;Total"))
        assertTrue(
            texto.contains(
                "12/12/2026;13:14;\"Gasto\";\"'=2 \"\"Monster\"\"\";\"Kiosco\";\"\";\"10000\";\"\";\"\";\"6000,50\";\"16000,50\"",
            ),
        )
        assertTrue(texto.contains("\"Pase\";\"Banco a Efectivo\";\"\";\"5000\";\"-5000\";\"\";\"\";\"\";\"\""))
    }
}

class DatosTest {
    @get:Rule
    val carpeta = TemporaryFolder()

    @Test
    fun pasaLosDatosDeLaPrimeraVersion() {
        val texto = javaClass.getResource("/datos-version-1.json")
        assertNotNull(texto)
        val l = libroDesdeJson(texto!!.readText())
        assertEquals(listOf("Efectivo", "Banco", "Billetera virtual"), l.cuentas.map { it.nombre })
        val (efectivo, banco, billetera) = l.cuentas.map { it.id }
        assertEquals(68_500_000, l.saldo(banco))
        assertEquals(5_800_000, l.saldo(efectivo))
        assertEquals(3_500_000, l.saldo(billetera))
        assertEquals(77_800_000, l.total)
        assertEquals(400_000, l.deudaTotal)
        assertEquals(dia(15), l.deudas[0].vence)
        // Los ids nuevos no chocan con los que ya había.
        assertEquals(13, l.ultimoId)
        assertEquals(l, libroDesdeJson(l.aJson()))
    }

    @Test
    fun guardaYVuelveALeerTodo() {
        val l = libro()
            .agregarIngreso(hora(1), BANCO, TipoIngreso.Sueldo, 5_000_000, "diciembre")
            .guardarGasto(null, compra().copy(salio = mapOf(VISA to 300L, MP to 50L), prestado = 0, cuotas = 3))
            .agregarDeuda(hora(2), "Frávega", "Heladera", 12_000_000, dia(15), null, 12, 3)
            .pasarPlata(hora(3), BANCO, MP, 1_000)
        val (conAjuste, _) = l.contarPlata(hora(4), BANCO, 4_000_000)
        val vuelta = libroDesdeJson(conAjuste.aJson())
        assertEquals(conAjuste, vuelta)
    }

    @Test
    fun noAbreUnaCopiaDeLaVersionParaDos() {
        val deLaOtra = "{\"version\": 1, \"ultimo_id\": 0, \"nombre_ella\": \"Ella\", \"gastos\": []}"
        assertThrows(Aviso::class.java) { libroDesdeJson(deLaOtra) }
        val masNueva = "{\"app\": \"cuentas-claras-individual\", \"version\": 3}"
        assertThrows(Aviso::class.java) { libroDesdeJson(masNueva) }
    }

    @Test
    fun guardaVuelveALeerYNoPisaUnArchivoRoto() {
        val almacen = Almacen(carpeta.root)
        val l = libro().agregarIngreso(hora(1), BANCO, TipoIngreso.Sueldo, 500, "x")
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
        assertThrows(Aviso::class.java) { almacen.restaurar("Fecha;Hora") }
        assertEquals(viejo, almacen.cargar())

        val nuevo = libro().agregarIngreso(hora(2), EFECTIVO, TipoIngreso.Otro, 700)
        assertEquals(nuevo, almacen.restaurar(nuevo.aJson()))
        assertEquals(nuevo, almacen.cargar())
        val copias = File(carpeta.root, "respaldos").listFiles()!!
        assertTrue(copias.any { libroDesdeJson(it.readText()) == viejo })
    }
}
