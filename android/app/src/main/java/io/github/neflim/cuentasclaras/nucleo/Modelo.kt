package io.github.neflim.cuentasclaras.nucleo

import java.time.LocalDate
import java.time.LocalDateTime

// Las cuentas: qué se guarda y cómo se calcula. No sabe nada de Android.

/** Error pensado para mostrárselo tal cual a la persona. */
class Aviso(mensaje: String) : Exception(mensaje)

/** Los lugares donde una persona tiene su plata. */
enum class Cuenta(val etiqueta: String, val corta: String) {
    Efectivo("Efectivo", "Efectivo"),
    Banco("Banco", "Banco"),
    Billetera("Billetera virtual", "Billetera"),
}

enum class TipoIngreso(val etiqueta: String) {
    Sueldo("Sueldo"),
    Otro("Otro ingreso"),

    /** Plata que ya se tenía al empezar a usar la app. */
    SaldoInicial("Ya tenía"),
}

data class Gasto(
    val id: Long,
    val fecha: LocalDateTime,
    val detalle: String,
    val lugar: String,
    /** Cuánto salió de cada cuenta. Solo las que pusieron algo. */
    val salio: Map<Cuenta, Long>,
    val prestado: Long,
) {
    fun de(cuenta: Cuenta): Long = salio[cuenta] ?: 0
    val total: Long get() = salio.values.sum() + prestado
}

data class Ingreso(
    val id: Long,
    val fecha: LocalDateTime,
    val cuenta: Cuenta,
    val tipo: TipoIngreso,
    val monto: Long,
    val nota: String,
)

data class Pago(val id: Long, val fecha: LocalDateTime, val monto: Long, val de: Cuenta)

data class Deuda(
    val id: Long,
    val fecha: LocalDateTime,
    val acreedor: String,
    val motivo: String,
    val monto: Long,
    val vence: LocalDate?,
    /** Si nació de una compra hecha con plata prestada. */
    val gastoId: Long?,
    /** Si la plata prestada se sumó a alguna cuenta. */
    val entroA: Cuenta?,
    val pagos: List<Pago> = emptyList(),
) {
    val pagado: Long get() = pagos.sumOf { it.monto }
    val restante: Long get() = monto - pagado
}

/** Diferencia entre la plata contada y la que dice la app. Negativo: faltó. */
data class Ajuste(val id: Long, val fecha: LocalDateTime, val cuenta: Cuenta, val monto: Long)

/** Plata que cambia de lugar (sacar del cajero, cargar la billetera): no es gasto ni ingreso. */
data class Pase(val id: Long, val fecha: LocalDateTime, val de: Cuenta, val a: Cuenta, val monto: Long)

/** Lo que se completa en el formulario de «Anotar». */
data class DatosGasto(
    val fecha: LocalDateTime,
    val detalle: String,
    val lugar: String = "",
    val salio: Map<Cuenta, Long> = emptyMap(),
    val prestado: Long = 0,
    val acreedor: String = "",
    val vence: LocalDate? = null,
)

data class Resumen(
    val total: Long,
    val porCuenta: Map<Cuenta, Long>,
    val prestado: Long,
    val ingresos: Long,
    val perdido: Long,
    /** Un elemento por día del período, con lo gastado. */
    val porDia: List<Pair<LocalDate, Long>>,
)

/**
 * Todos los datos. Es inmutable: cada operación devuelve un libro nuevo, así
 * un error a mitad de camino nunca deja nada a medias.
 */
data class Libro(
    val version: Int = 1,
    val ultimoId: Long = 0,
    val gastos: List<Gasto> = emptyList(),
    val ingresos: List<Ingreso> = emptyList(),
    val deudas: List<Deuda> = emptyList(),
    val ajustes: List<Ajuste> = emptyList(),
    val pases: List<Pase> = emptyList(),
) {
    // ---- Gastos ----

    /** Crea (`id = null`) o corrige un gasto, junto con la deuda que genere. */
    fun guardarGasto(id: Long?, d: DatosGasto): Libro {
        if (d.detalle.isBlank()) throw Aviso("Escribí qué compraste")
        if (d.salio.values.any { it < 0 } || d.prestado < 0) throw Aviso("Los montos no pueden ser negativos")
        if (d.salio.values.sum() + d.prestado == 0L) throw Aviso("Poné cuánto se gastó")
        if (d.prestado > 0 && d.acreedor.isBlank()) throw Aviso("Escribí quién te prestó la plata")
        if (id != null && gastos.none { it.id == id }) throw Aviso("Ese gasto ya no existe")

        val deuda = id?.let { buscado -> deudas.firstOrNull { it.gastoId == buscado } }
        val pagado = deuda?.pagado ?: 0
        if (d.prestado < pagado) {
            throw Aviso("De esa deuda ya pagaste ${formatear(pagado)}. Lo prestado no puede ser menos")
        }

        var ultimo = ultimoId
        val gasto = Gasto(
            id = id ?: ++ultimo,
            fecha = d.fecha,
            detalle = d.detalle.trim(),
            lugar = d.lugar.trim(),
            salio = d.salio.filterValues { it > 0 },
            prestado = d.prestado,
        )

        val nuevasDeudas = when {
            deuda != null && d.prestado > 0 -> deudas.map {
                if (it.id != deuda.id) {
                    it
                } else {
                    it.copy(
                        fecha = gasto.fecha,
                        acreedor = d.acreedor.trim(),
                        motivo = gasto.detalle,
                        monto = d.prestado,
                        vence = d.vence,
                    )
                }
            }
            deuda != null -> deudas.filterNot { it.id == deuda.id }
            d.prestado > 0 -> deudas + Deuda(
                id = ++ultimo,
                fecha = gasto.fecha,
                acreedor = d.acreedor.trim(),
                motivo = gasto.detalle,
                monto = d.prestado,
                vence = d.vence,
                gastoId = gasto.id,
                entroA = null,
            )
            else -> deudas
        }

        val nuevosGastos = if (id == null) {
            gastos + gasto
        } else {
            gastos.map { if (it.id == id) gasto else it }
        }
        return copy(ultimoId = ultimo, gastos = nuevosGastos, deudas = nuevasDeudas)
    }

    fun borrarGasto(id: Long): Libro {
        if (deudas.any { it.gastoId == id && it.pagos.isNotEmpty() }) {
            throw Aviso("Esa compra tiene pagos de deuda. Borrá primero los pagos en Deudas")
        }
        return copy(
            gastos = gastos.filterNot { it.id == id },
            deudas = deudas.filterNot { it.gastoId == id },
        )
    }

    // ---- Ingresos ----

    fun agregarIngreso(
        fecha: LocalDateTime,
        cuenta: Cuenta,
        tipo: TipoIngreso,
        monto: Long,
        nota: String = "",
    ): Libro {
        if (monto <= 0) throw Aviso("Poné cuánta plata entró")
        val id = ultimoId + 1
        return copy(ultimoId = id, ingresos = ingresos + Ingreso(id, fecha, cuenta, tipo, monto, nota.trim()))
    }

    fun borrarIngreso(id: Long): Libro = copy(ingresos = ingresos.filterNot { it.id == id })

    // ---- Pases entre cuentas ----

    fun pasarPlata(fecha: LocalDateTime, de: Cuenta, a: Cuenta, monto: Long): Libro {
        if (de == a) throw Aviso("Elegí dos lugares distintos")
        if (monto <= 0) throw Aviso("Poné cuánta plata pasaste")
        val id = ultimoId + 1
        return copy(ultimoId = id, pases = pases + Pase(id, fecha, de, a, monto))
    }

    fun borrarPase(id: Long): Libro = copy(pases = pases.filterNot { it.id == id })

    // ---- Deudas ----

    fun agregarDeuda(
        fecha: LocalDateTime,
        acreedor: String,
        motivo: String,
        monto: Long,
        vence: LocalDate?,
        entroA: Cuenta?,
    ): Libro {
        if (acreedor.isBlank()) throw Aviso("Escribí a quién le debés")
        if (monto <= 0) throw Aviso("Poné cuánto debés")
        val id = ultimoId + 1
        val deuda = Deuda(id, fecha, acreedor.trim(), motivo.trim(), monto, vence, null, entroA)
        return copy(ultimoId = id, deudas = deudas + deuda)
    }

    /**
     * Pagar una deuda baja el saldo, pero no cuenta como gasto nuevo: la
     * compra ya se anotó el día que se hizo.
     */
    fun pagarDeuda(deudaId: Long, fecha: LocalDateTime, monto: Long, de: Cuenta): Libro {
        val deuda = deudas.firstOrNull { it.id == deudaId } ?: throw Aviso("Esa deuda ya no existe")
        if (monto <= 0) throw Aviso("Poné cuánto pagaste")
        if (monto > deuda.restante) throw Aviso("Solo quedan ${formatear(deuda.restante)}")
        val id = ultimoId + 1
        val pagada = deuda.copy(pagos = deuda.pagos + Pago(id, fecha, monto, de))
        return copy(ultimoId = id, deudas = deudas.map { if (it.id == deudaId) pagada else it })
    }

    fun borrarPago(pagoId: Long): Libro =
        copy(deudas = deudas.map { d -> d.copy(pagos = d.pagos.filterNot { it.id == pagoId }) })

    fun borrarDeuda(id: Long): Libro {
        val deuda = deudas.firstOrNull { it.id == id } ?: return this
        if (deuda.gastoId != null) throw Aviso("Esta deuda viene de una compra: corregí o borrá la compra")
        if (deuda.pagos.isNotEmpty()) throw Aviso("Borrá primero los pagos de esta deuda")
        return copy(deudas = deudas.filterNot { it.id == id })
    }

    val deudaTotal: Long get() = deudas.sumOf { it.restante }

    /** Primero las que vencen antes; las que no tienen fecha, al final. */
    fun deudasPendientes(): List<Deuda> = deudas
        .filter { it.restante > 0 }
        .sortedWith(compareBy<Deuda> { it.vence == null }.thenBy { it.vence }.thenBy { it.fecha })

    // ---- Saldos ----

    fun saldo(cuenta: Cuenta): Long {
        val entradas = ingresos.filter { it.cuenta == cuenta }.sumOf { it.monto }
        val prestamos = deudas.filter { it.entroA == cuenta }.sumOf { it.monto }
        val diferencias = ajustes.filter { it.cuenta == cuenta }.sumOf { it.monto }
        val recibidos = pases.filter { it.a == cuenta }.sumOf { it.monto }
        val enviados = pases.filter { it.de == cuenta }.sumOf { it.monto }
        val compras = gastos.sumOf { it.de(cuenta) }
        val pagos = deudas.sumOf { d -> d.pagos.filter { it.de == cuenta }.sumOf { it.monto } }
        return entradas + prestamos + diferencias + recibidos - enviados - compras - pagos
    }

    /** Si alguna vez se le cargó plata. Sin eso, el saldo no dice nada. */
    fun tienePlataCargada(cuenta: Cuenta): Boolean =
        tienePuntoDePartida(cuenta) || pases.any { it.a == cuenta }

    /** La suma de las cuentas que tienen plata cargada. */
    val total: Long get() = Cuenta.entries.filter { tienePlataCargada(it) }.sumOf { saldo(it) }

    /** Los pases no cuentan: mover plata no dice cuánta había antes. */
    private fun tienePuntoDePartida(cuenta: Cuenta): Boolean =
        ingresos.any { it.cuenta == cuenta } ||
            ajustes.any { it.cuenta == cuenta } ||
            deudas.any { it.entroA == cuenta }

    /**
     * Compara la plata contada con el saldo y anota la diferencia.
     * La primera vez no es plata perdida ni ganada: es el saldo inicial.
     */
    fun contarPlata(fecha: LocalDateTime, cuenta: Cuenta, contado: Long): Pair<Libro, String> {
        val diferencia = contado - saldo(cuenta)
        if (diferencia == 0L) return this to "Cuadra justo, no falta nada"
        if (diferencia > 0 && !tienePuntoDePartida(cuenta)) {
            // Si ya había compras anotadas, el saldo inicial las incluye.
            val nuevo = agregarIngreso(fecha, cuenta, TipoIngreso.SaldoInicial, diferencia)
            return nuevo to "Saldo inicial anotado: ahora hay ${formatear(contado)}"
        }
        val id = ultimoId + 1
        val nuevo = copy(ultimoId = id, ajustes = ajustes + Ajuste(id, fecha, cuenta, diferencia))
        val mensaje = if (diferencia < 0) {
            "Faltan ${formatear(-diferencia)}: quedó como plata perdida"
        } else {
            "Sobran ${formatear(diferencia)}: saldo corregido"
        }
        return nuevo to mensaje
    }

    fun borrarAjuste(id: Long): Libro = copy(ajustes = ajustes.filterNot { it.id == id })

    // ---- Resúmenes ----

    /** Totales entre dos fechas, incluidas. */
    fun resumen(desde: LocalDate, hasta: LocalDate): Resumen {
        fun dentro(f: LocalDateTime) = !f.toLocalDate().isBefore(desde) && !f.toLocalDate().isAfter(hasta)
        val compras = gastos.filter { dentro(it.fecha) }
        val porFecha = compras.groupBy { it.fecha.toLocalDate() }
        val porDia = generateSequence(desde) { it.plusDays(1) }
            .takeWhile { !it.isAfter(hasta) }
            .map { dia -> dia to (porFecha[dia]?.sumOf { it.total } ?: 0L) }
            .toList()
        return Resumen(
            total = compras.sumOf { it.total },
            porCuenta = Cuenta.entries.associateWith { c -> compras.sumOf { it.de(c) } },
            prestado = compras.sumOf { it.prestado },
            ingresos = ingresos.filter { dentro(it.fecha) && it.tipo != TipoIngreso.SaldoInicial }.sumOf { it.monto },
            perdido = ajustes.filter { dentro(it.fecha) && it.monto < 0 }.sumOf { -it.monto },
            porDia = porDia,
        )
    }
}
