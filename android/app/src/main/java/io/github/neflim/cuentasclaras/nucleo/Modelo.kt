package io.github.neflim.cuentasclaras.nucleo

import java.time.LocalDate
import java.time.LocalDateTime

// Las cuentas: qué se guarda y cómo se calcula. No sabe nada de Android.
// Es el mismo modelo que la versión de PC (src/modelo.rs en la rama main).

/** Error pensado para mostrárselo tal cual a la persona. */
class Aviso(mensaje: String) : Exception(mensaje)

enum class Persona { Ella, Yo }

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
    val deElla: Long,
    val mio: Long,
    val prestado: Long,
) {
    val total: Long get() = deElla + mio + prestado
}

data class Ingreso(
    val id: Long,
    val fecha: LocalDateTime,
    val persona: Persona,
    val tipo: TipoIngreso,
    val monto: Long,
    val nota: String,
)

data class Pago(val id: Long, val fecha: LocalDateTime, val monto: Long, val de: Persona)

data class Deuda(
    val id: Long,
    val fecha: LocalDateTime,
    val acreedor: String,
    val motivo: String,
    val monto: Long,
    val vence: LocalDate?,
    /** Si nació de una compra hecha con plata prestada. */
    val gastoId: Long?,
    /** Si la plata prestada se sumó al saldo de alguien. */
    val entroA: Persona?,
    val pagos: List<Pago> = emptyList(),
) {
    val pagado: Long get() = pagos.sumOf { it.monto }
    val restante: Long get() = monto - pagado
}

/** Diferencia entre la plata contada y la que dice la app. Negativo: faltó. */
data class Ajuste(val id: Long, val fecha: LocalDateTime, val persona: Persona, val monto: Long)

/** Lo que se completa en el formulario de «Anotar». */
data class DatosGasto(
    val fecha: LocalDateTime,
    val detalle: String,
    val lugar: String = "",
    val deElla: Long = 0,
    val mio: Long = 0,
    val prestado: Long = 0,
    val acreedor: String = "",
    val vence: LocalDate? = null,
)

data class Resumen(
    val total: Long,
    val deElla: Long,
    val mio: Long,
    val prestado: Long,
    val ingresosElla: Long,
    val ingresosYo: Long,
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
    val nombreElla: String = "Ella",
    val nombreYo: String = "Yo",
    val gastos: List<Gasto> = emptyList(),
    val ingresos: List<Ingreso> = emptyList(),
    val deudas: List<Deuda> = emptyList(),
    val ajustes: List<Ajuste> = emptyList(),
) {
    fun nombre(persona: Persona): String = when (persona) {
        Persona.Ella -> nombreElla
        Persona.Yo -> nombreYo
    }

    fun conNombres(ella: String, yo: String): Libro {
        if (ella.isBlank() || yo.isBlank()) throw Aviso("Los dos nombres tienen que tener algo escrito")
        return copy(nombreElla = ella.trim(), nombreYo = yo.trim())
    }

    // ---- Gastos ----

    /** Crea (`id = null`) o corrige un gasto, junto con la deuda que genere. */
    fun guardarGasto(id: Long?, d: DatosGasto): Libro {
        if (d.detalle.isBlank()) throw Aviso("Escribí qué compraste")
        if (d.deElla < 0 || d.mio < 0 || d.prestado < 0) throw Aviso("Los montos no pueden ser negativos")
        if (d.deElla + d.mio + d.prestado == 0L) throw Aviso("Poné cuánto se gastó")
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
            deElla = d.deElla,
            mio = d.mio,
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
        persona: Persona,
        tipo: TipoIngreso,
        monto: Long,
        nota: String = "",
    ): Libro {
        if (monto <= 0) throw Aviso("Poné cuánta plata entró")
        val id = ultimoId + 1
        return copy(ultimoId = id, ingresos = ingresos + Ingreso(id, fecha, persona, tipo, monto, nota.trim()))
    }

    fun borrarIngreso(id: Long): Libro = copy(ingresos = ingresos.filterNot { it.id == id })

    // ---- Deudas ----

    fun agregarDeuda(
        fecha: LocalDateTime,
        acreedor: String,
        motivo: String,
        monto: Long,
        vence: LocalDate?,
        entroA: Persona?,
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
    fun pagarDeuda(deudaId: Long, fecha: LocalDateTime, monto: Long, de: Persona): Libro {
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

    fun saldo(persona: Persona): Long {
        val entradas = ingresos.filter { it.persona == persona }.sumOf { it.monto }
        val prestamos = deudas.filter { it.entroA == persona }.sumOf { it.monto }
        val diferencias = ajustes.filter { it.persona == persona }.sumOf { it.monto }
        val compras = gastos.sumOf { if (persona == Persona.Ella) it.deElla else it.mio }
        val pagos = deudas.sumOf { d -> d.pagos.filter { it.de == persona }.sumOf { it.monto } }
        return entradas + prestamos + diferencias - compras - pagos
    }

    /** Si alguna vez se le cargó plata. Sin eso, el saldo no dice nada. */
    fun tienePlataCargada(persona: Persona): Boolean =
        ingresos.any { it.persona == persona } ||
            ajustes.any { it.persona == persona } ||
            deudas.any { it.entroA == persona }

    /**
     * Compara la plata contada con el saldo y anota la diferencia.
     * La primera vez no es plata perdida ni ganada: es el saldo inicial.
     */
    fun contarPlata(fecha: LocalDateTime, persona: Persona, contado: Long): Pair<Libro, String> {
        val diferencia = contado - saldo(persona)
        if (diferencia == 0L) return this to "Cuadra justo, no falta nada"
        if (diferencia > 0 && !tienePlataCargada(persona)) {
            // Si ya había compras anotadas, el saldo inicial las incluye.
            val nuevo = agregarIngreso(fecha, persona, TipoIngreso.SaldoInicial, diferencia)
            return nuevo to "Saldo inicial anotado: ahora hay ${formatear(contado)}"
        }
        val id = ultimoId + 1
        val nuevo = copy(ultimoId = id, ajustes = ajustes + Ajuste(id, fecha, persona, diferencia))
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
        val entradas = ingresos.filter { dentro(it.fecha) && it.tipo != TipoIngreso.SaldoInicial }
        return Resumen(
            total = compras.sumOf { it.total },
            deElla = compras.sumOf { it.deElla },
            mio = compras.sumOf { it.mio },
            prestado = compras.sumOf { it.prestado },
            ingresosElla = entradas.filter { it.persona == Persona.Ella }.sumOf { it.monto },
            ingresosYo = entradas.filter { it.persona == Persona.Yo }.sumOf { it.monto },
            perdido = ajustes.filter { dentro(it.fecha) && it.monto < 0 }.sumOf { -it.monto },
            porDia = porDia,
        )
    }
}
