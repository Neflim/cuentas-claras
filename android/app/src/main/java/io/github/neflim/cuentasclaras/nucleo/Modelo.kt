package io.github.neflim.cuentasclaras.nucleo

import io.github.neflim.cuentasclaras.Variante
import java.time.LocalDate
import java.time.LocalDateTime

// Las cuentas: qué se guarda y cómo se calcula. No sabe nada de Android.
// Es el mismo modelo que la versión de PC (rama version-pc, pc/src/modelo.rs).

/** Error pensado para mostrárselo tal cual a la persona. */
class Aviso(mensaje: String) : Exception(mensaje)

enum class Persona { Ella, Yo }

enum class TipoCuenta(val etiqueta: String) {
    Efectivo("Efectivo"),
    Banco("Banco"),
    Billetera("Billetera virtual"),

    /** No tiene saldo: lo que se compra con ella queda como deuda, en cuotas. */
    Tarjeta("Tarjeta de crédito"),
}

/** Un lugar donde está la plata, con el nombre que le pongan («Mercado Pago», «Ualá»…). */
data class Cuenta(
    val id: Long,
    val nombre: String,
    val tipo: TipoCuenta,
    val dueno: Persona = Persona.Yo,
) {
    val esTarjeta: Boolean get() = tipo == TipoCuenta.Tarjeta
}

/** En el formulario de «Anotar», la opción «Prestada» en lugar de una cuenta. */
const val PRESTADA = -1L

/** Máximo de cuotas que se aceptan. */
const val MAX_CUOTAS = 99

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
    /** Cuánto salió de cada cuenta (por id). Solo las que pusieron algo. */
    val salio: Map<Long, Long>,
    val prestado: Long,
) {
    fun de(cuenta: Long): Long = salio[cuenta] ?: 0
    val total: Long get() = salio.values.sum() + prestado
}

data class Ingreso(
    val id: Long,
    val fecha: LocalDateTime,
    val cuenta: Long,
    val tipo: TipoIngreso,
    val monto: Long,
    val nota: String,
)

data class Pago(val id: Long, val fecha: LocalDateTime, val monto: Long, val de: Long)

data class Deuda(
    val id: Long,
    val fecha: LocalDateTime,
    val acreedor: String,
    val motivo: String,
    /** El total de todas las cuotas. */
    val monto: Long,
    /** Cuándo vence la primera cuota que quedaba por pagar al anotarla. */
    val vence: LocalDate?,
    /** Si nació de una compra con plata prestada o con tarjeta. */
    val gastoId: Long?,
    /** Si la plata prestada se sumó a alguna cuenta. */
    val entroA: Long?,
    /** La tarjeta, si es una compra con tarjeta de crédito. */
    val tarjeta: Long? = null,
    val cuotas: Int = 1,
    /** Cuotas que ya estaban pagadas antes de anotarla: no salen de ningún saldo. */
    val previas: Int = 0,
    val pagos: List<Pago> = emptyList(),
) {
    val enCuotas: Boolean get() = cuotas > 1

    /** La última cuota puede ser un poco menor, para que el total dé justo. */
    val valorCuota: Long
        get() {
            val n = maxOf(cuotas, 1).toLong()
            return if (monto > Long.MAX_VALUE - (n - 1)) monto / n + 1 else (monto + n - 1) / n
        }

    val pagadoAntes: Long
        get() {
            val p = previas.coerceAtLeast(0).toLong()
            val v = valorCuota
            if (p == 0L || v <= 0L) return 0L
            return if (v > monto / p) monto else minOf(monto, v * p)
        }

    val pagado: Long get() = pagos.sumOf { it.monto }
    val restante: Long get() = (monto - pagadoAntes - pagado).coerceAtLeast(0L)

    private val pagadasEnApp: Int get() = if (valorCuota <= 0L) 0 else (pagado / valorCuota).toInt()

    /** La cuota que toca pagar ahora (1, 2, …). */
    val cuotaActual: Int get() = minOf(maxOf(cuotas, 1), previas.coerceAtLeast(0) + pagadasEnApp + 1)

    /** Las cuotas vencen una por mes. */
    val proximoVence: LocalDate? get() = if (enCuotas) vence?.plusMonths(pagadasEnApp.toLong()) else vence

    /** Lo que falta de la cuota que toca (o de toda la deuda, si es sin cuotas). */
    val aPagarAhora: Long
        get() = if (enCuotas && valorCuota > 0L) {
            minOf(restante, valorCuota - pagado % valorCuota)
        } else {
            restante
        }
}

/** Diferencia entre la plata contada y la que dice la app. Negativo: faltó. */
data class Ajuste(val id: Long, val fecha: LocalDateTime, val cuenta: Long, val monto: Long)

/** Plata que cambia de lugar (sacar del cajero, cargar la billetera): no es gasto ni ingreso. */
data class Pase(val id: Long, val fecha: LocalDateTime, val de: Long, val a: Long, val monto: Long)

/** Lo que se completa en el formulario de «Anotar». */
data class DatosGasto(
    val fecha: LocalDateTime,
    val detalle: String,
    val lugar: String = "",
    val salio: Map<Long, Long> = emptyMap(),
    val prestado: Long = 0,
    val acreedor: String = "",
    val vence: LocalDate? = null,
    /** Para la parte con tarjeta o prestada. */
    val cuotas: Int = 1,
)

data class Resumen(
    val total: Long,
    /** Lo que salió de las cuentas de cada uno (tarjetas incluidas). */
    val deElla: Long,
    val mio: Long,
    /** Lo que salió de cada cuenta (por id), tarjetas incluidas. */
    val porCuenta: Map<Long, Long>,
    val prestado: Long,
    val ingresosElla: Long,
    val ingresosYo: Long,
    val perdido: Long,
    /** Un elemento por día del período, con lo gastado. */
    val porDia: List<Pair<LocalDate, Long>>,
) {
    val ingresos: Long get() = ingresosElla + ingresosYo
}

private fun cuentasIniciales(): List<Cuenta> = if (Variante.ES_PAREJA) {
    listOf(
        Cuenta(1, "Efectivo", TipoCuenta.Efectivo, Persona.Ella),
        Cuenta(2, "Efectivo", TipoCuenta.Efectivo, Persona.Yo),
    )
} else {
    listOf(Cuenta(1, "Efectivo", TipoCuenta.Efectivo))
}

/**
 * Todos los datos. Es inmutable: cada operación devuelve un libro nuevo, así
 * un error a mitad de camino nunca deja nada a medias.
 */
data class Libro(
    val version: Int = 2,
    val ultimoId: Long = if (Variante.ES_PAREJA) 2 else 1,
    val nombreElla: String = "Ella",
    val nombreYo: String = "Yo",
    val cuentas: List<Cuenta> = cuentasIniciales(),
    val gastos: List<Gasto> = emptyList(),
    val ingresos: List<Ingreso> = emptyList(),
    val deudas: List<Deuda> = emptyList(),
    val ajustes: List<Ajuste> = emptyList(),
    val pases: List<Pase> = emptyList(),
) {
    fun nombre(persona: Persona): String = when (persona) {
        Persona.Ella -> nombreElla
        Persona.Yo -> nombreYo
    }

    fun conNombres(ella: String, yo: String): Libro {
        if (ella.isBlank() || yo.isBlank()) throw Aviso("Los dos nombres tienen que tener algo escrito")
        return copy(nombreElla = ella.trim(), nombreYo = yo.trim())
    }

    // ---- Cuentas ----

    fun cuenta(id: Long): Cuenta? = cuentas.firstOrNull { it.id == id }

    /** El nombre para mostrar: en pareja, si se repite el nombre, agrega de quién es. */
    fun etiqueta(id: Long): String {
        val c = cuenta(id) ?: return "?"
        if (!Variante.ES_PAREJA) return c.nombre
        val repetido = cuentas.any { it.id != id && it.nombre.equals(c.nombre, ignoreCase = true) }
        return if (repetido) "${c.nombre} (${nombre(c.dueno)})" else c.nombre
    }

    private fun conSaldoDe(dueno: Persona): Int = cuentasConSaldo.count { it.dueno == dueno }

    /** Las que tienen saldo: todas menos las tarjetas. */
    val cuentasConSaldo: List<Cuenta> get() = cuentas.filterNot { it.esTarjeta }
    val tarjetas: List<Cuenta> get() = cuentas.filter { it.esTarjeta }

    /** Para lo que mueve plata de verdad: ingresos, pagos, pases, conteos. */
    private fun conSaldo(id: Long): Cuenta {
        val c = cuenta(id) ?: throw Aviso("Esa cuenta ya no existe")
        if (c.esTarjeta) throw Aviso("Con una tarjeta de crédito no se puede hacer eso: elegí otra cuenta")
        return c
    }

    private fun validarNombre(nombre: String, dueno: Persona, id: Long?) {
        val limpio = nombre.trim()
        if (limpio.isEmpty()) throw Aviso("Ponele un nombre a la cuenta")
        if (Variante.ES_PAREJA) {
            if (cuentas.any { it.id != id && it.dueno == dueno && it.nombre.equals(limpio, ignoreCase = true) }) {
                throw Aviso("${nombre(dueno)} ya tiene una cuenta que se llama «$limpio»")
            }
        } else {
            if (cuentas.any { it.id != id && it.nombre.equals(limpio, ignoreCase = true) }) {
                throw Aviso("Ya tenés una cuenta que se llama «$limpio»")
            }
        }
    }

    fun agregarCuenta(nombre: String, tipo: TipoCuenta, dueno: Persona = Persona.Yo): Libro {
        validarNombre(nombre, dueno, null)
        val id = ultimoId + 1
        return copy(ultimoId = id, cuentas = cuentas + Cuenta(id, nombre.trim(), tipo, dueno))
    }

    fun cambiarCuenta(id: Long, nombre: String, tipo: TipoCuenta, dueno: Persona = Persona.Yo): Libro {
        val vieja = cuenta(id) ?: throw Aviso("Esa cuenta ya no existe")
        validarNombre(nombre, dueno, id)
        val pasaATarjeta = tipo == TipoCuenta.Tarjeta
        if (vieja.esTarjeta != pasaATarjeta && enUso(id)) {
            throw Aviso("Esa cuenta ya tiene movimientos: no puede pasar a ser tarjeta ni dejar de serlo")
        }
        if (Variante.ES_PAREJA) {
            if (!vieja.esTarjeta && (pasaATarjeta || dueno != vieja.dueno) && conSaldoDe(vieja.dueno) == 1) {
                throw Aviso("${nombre(vieja.dueno)} tiene que quedarse con al menos una cuenta que no sea tarjeta")
            }
        } else {
            if (!vieja.esTarjeta && pasaATarjeta && cuentasConSaldo.size == 1) {
                throw Aviso("Tiene que quedar al menos una cuenta que no sea tarjeta")
            }
        }
        val nueva = vieja.copy(nombre = nombre.trim(), tipo = tipo, dueno = dueno)
        return copy(
            cuentas = cuentas.map { if (it.id == id) nueva else it },
            // Las deudas de una tarjeta llevan su nombre.
            deudas = deudas.map { if (it.tarjeta == id) it.copy(acreedor = nueva.nombre) else it },
        )
    }

    /** Si alguna vez se usó en algo. Las cuentas usadas no se pueden borrar. */
    fun enUso(id: Long): Boolean =
        gastos.any { id in it.salio } ||
            ingresos.any { it.cuenta == id } ||
            ajustes.any { it.cuenta == id } ||
            pases.any { it.de == id || it.a == id } ||
            deudas.any { d -> d.entroA == id || d.tarjeta == id || d.pagos.any { it.de == id } }

    private fun sinSaldoInicial(id: Long): Libro =
        copy(ingresos = ingresos.filterNot { it.cuenta == id && it.tipo == TipoIngreso.SaldoInicial })

    /** Sin usar, o con solo cuánta plata había al empezar: borrarla no pierde gastos ni ingresos. */
    fun sePuedeBorrar(id: Long): Boolean {
        val c = cuenta(id) ?: return false
        val unica = !c.esTarjeta && cuentasConSaldo.count { !Variante.ES_PAREJA || it.dueno == c.dueno } == 1
        return !unica && !sinSaldoInicial(id).enUso(id)
    }

    fun borrarCuenta(id: Long): Libro {
        val c = cuenta(id) ?: return this
        val limpio = sinSaldoInicial(id)
        if (limpio.enUso(id)) throw Aviso("«${c.nombre}» tiene movimientos anotados: no se puede borrar")
        if (Variante.ES_PAREJA) {
            if (!c.esTarjeta && conSaldoDe(c.dueno) == 1) {
                throw Aviso("${nombre(c.dueno)} tiene que quedarse con al menos una cuenta")
            }
        } else {
            if (!c.esTarjeta && cuentasConSaldo.size == 1) {
                throw Aviso("Tiene que quedar al menos una cuenta")
            }
        }
        return limpio.copy(cuentas = cuentas.filterNot { it.id == id })
    }

    // ---- Gastos ----

    /** Crea (`id = null`) o corrige un gasto, junto con la deuda que genere. */
    fun guardarGasto(id: Long?, d: DatosGasto): Libro {
        if (d.detalle.isBlank()) throw Aviso("Escribí qué compraste")
        val salio = d.salio.filterValues { it != 0L }
        if (salio.values.any { it < 0 } || d.prestado < 0) throw Aviso("Los montos no pueden ser negativos")
        if (d.prestado > MAXIMO) throw Aviso("Ese monto es demasiado grande")
        var total = d.prestado
        for (v in salio.values) {
            if (v > MAXIMO - total) throw Aviso("Ese monto es demasiado grande")
            total += v
        }
        if (total == 0L) throw Aviso("Poné cuánto se gastó")
        if (salio.keys.any { cuenta(it) == null }) throw Aviso("Esa cuenta ya no existe")
        val tarjetasUsadas = salio.keys.filter { cuenta(it)!!.esTarjeta }
        if (tarjetasUsadas.size > 1) throw Aviso("Una compra puede ir a una sola tarjeta")
        val tarjeta = tarjetasUsadas.firstOrNull()
        if (tarjeta != null && d.prestado > 0) throw Aviso("Una compra no puede ser con tarjeta y con plata prestada a la vez")
        if (d.prestado > 0 && d.acreedor.isBlank()) throw Aviso("Escribí quién te prestó la plata")
        if (d.cuotas !in 1..MAX_CUOTAS) throw Aviso("Las cuotas van de 1 a $MAX_CUOTAS")
        if (id != null && gastos.none { it.id == id }) throw Aviso("Ese gasto ya no existe")

        // Lo que no se pagó en el momento: queda como deuda.
        val financiado = if (tarjeta != null) salio.getValue(tarjeta) else d.prestado
        val acreedor = tarjeta?.let { cuenta(it)!!.nombre } ?: d.acreedor.trim()
        val deuda = id?.let { buscado -> deudas.firstOrNull { it.gastoId == buscado } }
        val pagado = deuda?.pagado ?: 0
        if (financiado < pagado) {
            throw Aviso("De esa deuda ya pagaste ${formatear(pagado)}. No puede quedar en menos")
        }

        var ultimo = ultimoId
        val gasto = Gasto(
            id = id ?: ++ultimo,
            fecha = d.fecha,
            detalle = d.detalle.trim(),
            lugar = d.lugar.trim(),
            salio = salio,
            prestado = d.prestado,
        )
        val cuotas = if (financiado > 0) d.cuotas else 1

        val nuevasDeudas = when {
            deuda != null && financiado > 0 -> deudas.map {
                if (it.id != deuda.id) {
                    it
                } else {
                    it.copy(
                        fecha = gasto.fecha,
                        acreedor = acreedor,
                        motivo = gasto.detalle,
                        monto = financiado,
                        vence = d.vence,
                        tarjeta = tarjeta,
                        cuotas = cuotas,
                    )
                }
            }
            deuda != null -> deudas.filterNot { it.id == deuda.id }
            financiado > 0 -> deudas + Deuda(
                id = ++ultimo,
                fecha = gasto.fecha,
                acreedor = acreedor,
                motivo = gasto.detalle,
                monto = financiado,
                vence = d.vence,
                gastoId = gasto.id,
                entroA = null,
                tarjeta = tarjeta,
                cuotas = cuotas,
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
        cuenta: Long,
        tipo: TipoIngreso,
        monto: Long,
        nota: String = "",
    ): Libro {
        conSaldo(cuenta)
        if (monto <= 0) throw Aviso("Poné cuánta plata entró")
        if (monto > MAXIMO) throw Aviso("Ese monto es demasiado grande")
        val id = ultimoId + 1
        return copy(ultimoId = id, ingresos = ingresos + Ingreso(id, fecha, cuenta, tipo, monto, nota.trim()))
    }

    fun borrarIngreso(id: Long): Libro = copy(ingresos = ingresos.filterNot { it.id == id })

    // ---- Pases entre cuentas ----

    fun pasarPlata(fecha: LocalDateTime, de: Long, a: Long, monto: Long): Libro {
        conSaldo(de)
        conSaldo(a)
        if (de == a) throw Aviso("Elegí dos cuentas distintas")
        if (monto <= 0) throw Aviso("Poné cuánta plata pasaste")
        if (monto > MAXIMO) throw Aviso("Ese monto es demasiado grande")
        val id = ultimoId + 1
        return copy(ultimoId = id, pases = pases + Pase(id, fecha, de, a, monto))
    }

    fun borrarPase(id: Long): Libro = copy(pases = pases.filterNot { it.id == id })

    // ---- Deudas ----

    /**
     * Una deuda anotada a mano. En cuotas, [monto] es el total y [previas]
     * las cuotas que ya estaban pagadas.
     */
    fun agregarDeuda(
        fecha: LocalDateTime,
        acreedor: String,
        motivo: String,
        monto: Long,
        vence: LocalDate?,
        entroA: Long?,
        cuotas: Int = 1,
        previas: Int = 0,
    ): Libro {
        if (acreedor.isBlank()) throw Aviso("Escribí a quién le debés")
        if (monto <= 0) throw Aviso("Poné cuánto debés")
        if (monto > MAXIMO) throw Aviso("Ese monto es demasiado grande")
        if (cuotas !in 1..MAX_CUOTAS) throw Aviso("Las cuotas van de 1 a $MAX_CUOTAS")
        if (previas !in 0 until cuotas) throw Aviso("La cuota en la que vas tiene que ser de 1 a $cuotas")
        if (entroA != null) conSaldo(entroA)
        val id = ultimoId + 1
        val deuda = Deuda(
            id, fecha, acreedor.trim(), motivo.trim(), monto, vence, null, entroA,
            cuotas = cuotas, previas = previas,
        )
        return copy(ultimoId = id, deudas = deudas + deuda)
    }

    /**
     * Pagar una deuda baja el saldo, pero no cuenta como gasto nuevo: la
     * compra ya se anotó el día que se hizo.
     */
    fun pagarDeuda(deudaId: Long, fecha: LocalDateTime, monto: Long, de: Long): Libro {
        val deuda = deudas.firstOrNull { it.id == deudaId } ?: throw Aviso("Esa deuda ya no existe")
        conSaldo(de)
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

    /** Índice rápido de deudas originadas en compras. */
    fun deudasPorGasto(): Map<Long, Deuda> =
        deudas.mapNotNull { d -> d.gastoId?.let { it to d } }.toMap()

    /** Primero las que vencen antes; las que no tienen fecha, al final. */
    fun deudasPendientes(): List<Deuda> = deudas
        .filter { it.restante > 0 }
        .sortedWith(compareBy<Deuda> { it.proximoVence == null }.thenBy { it.proximoVence }.thenBy { it.fecha })

    // ---- Saldos ----

    fun saldo(cuenta: Long): Long {
        val entradas = ingresos.filter { it.cuenta == cuenta }.sumOf { it.monto }
        val prestamos = deudas.filter { it.entroA == cuenta }.sumOf { it.monto }
        val diferencias = ajustes.filter { it.cuenta == cuenta }.sumOf { it.monto }
        val recibidos = pases.filter { it.a == cuenta }.sumOf { it.monto }
        val enviados = pases.filter { it.de == cuenta }.sumOf { it.monto }
        val compras = gastos.sumOf { it.de(cuenta) }
        val pagos = deudas.sumOf { d -> d.pagos.filter { it.de == cuenta }.sumOf { it.monto } }
        return entradas + prestamos + diferencias + recibidos - enviados - compras - pagos
    }

    /** Saldos de todas las cuentas con saldo en una sola pasada. */
    fun saldos(): Map<Long, Long> {
        val mapa = HashMap<Long, Long>(cuentasConSaldo.size)
        for (c in cuentasConSaldo) mapa[c.id] = 0L
        for (i in ingresos) mapa[i.cuenta]?.let { mapa[i.cuenta] = it + i.monto }
        for (d in deudas) {
            d.entroA?.let { id -> mapa[id]?.let { mapa[id] = it + d.monto } }
            for (p in d.pagos) mapa[p.de]?.let { mapa[p.de] = it - p.monto }
        }
        for (a in ajustes) mapa[a.cuenta]?.let { mapa[a.cuenta] = it + a.monto }
        for (p in pases) {
            mapa[p.a]?.let { mapa[p.a] = it + p.monto }
            mapa[p.de]?.let { mapa[p.de] = it - p.monto }
        }
        for (g in gastos) {
            for ((id, monto) in g.salio) mapa[id]?.let { mapa[id] = it - monto }
        }
        return mapa
    }

    /** Si alguna vez se le cargó plata. Sin eso, el saldo no dice nada. */
    fun tienePlataCargada(cuenta: Long): Boolean =
        tienePuntoDePartida(cuenta) || pases.any { it.a == cuenta }

    /** Lo de una persona: la suma de sus cuentas con plata cargada. */
    fun saldoDe(persona: Persona): Long =
        cuentasConSaldo.filter { it.dueno == persona && tienePlataCargada(it.id) }.sumOf { saldo(it.id) }

    fun personaCargada(persona: Persona): Boolean =
        cuentasConSaldo.any { it.dueno == persona && tienePlataCargada(it.id) }

    /** La suma de las cuentas que tienen plata cargada (variante individual). */
    val total: Long get() = cuentasConSaldo.filter { tienePlataCargada(it.id) }.sumOf { saldo(it.id) }

    /** Lo que se debe con una tarjeta. */
    fun deudaDeTarjeta(tarjeta: Long): Long = deudas.filter { it.tarjeta == tarjeta }.sumOf { it.restante }

    /** Los pases no cuentan: mover plata no dice cuánta había antes. */
    fun tienePuntoDePartida(cuenta: Long): Boolean =
        ingresos.any { it.cuenta == cuenta } ||
            ajustes.any { it.cuenta == cuenta } ||
            deudas.any { it.entroA == cuenta }

    /**
     * Compara la plata contada con el saldo y anota la diferencia.
     * La primera vez no es plata perdida ni ganada: es el saldo inicial.
     */
    fun contarPlata(fecha: LocalDateTime, cuenta: Long, contado: Long): Pair<Libro, String> {
        conSaldo(cuenta)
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
        fun de(persona: Persona, cuenta: Long) = cuenta(cuenta)?.dueno == persona
        val porCuenta = cuentas.associate { c -> c.id to compras.sumOf { it.de(c.id) } }
        val entradas = ingresos.filter { dentro(it.fecha) && it.tipo != TipoIngreso.SaldoInicial }
        return Resumen(
            total = compras.sumOf { it.total },
            deElla = porCuenta.filterKeys { de(Persona.Ella, it) }.values.sum(),
            mio = porCuenta.filterKeys { de(Persona.Yo, it) }.values.sum(),
            porCuenta = porCuenta,
            prestado = compras.sumOf { it.prestado },
            ingresosElla = entradas.filter { de(Persona.Ella, it.cuenta) }.sumOf { it.monto },
            ingresosYo = entradas.filter { de(Persona.Yo, it.cuenta) }.sumOf { it.monto },
            perdido = ajustes.filter { dentro(it.fecha) && it.monto < 0 }.sumOf { -it.monto },
            porDia = porDia,
        )
    }
}
