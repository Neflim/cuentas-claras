package io.github.neflim.cuentasclaras.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.neflim.cuentasclaras.Borrable
import io.github.neflim.cuentasclaras.CuentasViewModel
import io.github.neflim.cuentasclaras.nucleo.Gasto
import io.github.neflim.cuentasclaras.nucleo.Ingreso
import io.github.neflim.cuentasclaras.nucleo.Libro
import io.github.neflim.cuentasclaras.nucleo.TipoIngreso
import io.github.neflim.cuentasclaras.nucleo.completa
import io.github.neflim.cuentasclaras.nucleo.corta
import io.github.neflim.cuentasclaras.nucleo.formatear
import io.github.neflim.cuentasclaras.nucleo.hora
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

enum class Sentido { Sale, Entra, Falta, Cambia }

/** Cualquier cosa anotada, lista para mostrar en una lista. */
data class Movimiento(
    val que: Borrable,
    val fecha: LocalDateTime,
    val titulo: String,
    val donde: String,
    val monto: Long,
    val sentido: Sentido,
) {
    val montoConSigno: String
        get() = when (sentido) {
            Sentido.Entra -> "+" + formatear(monto)
            Sentido.Cambia -> formatear(monto)
            Sentido.Sale, Sentido.Falta -> "−" + formatear(monto)
        }
}

/** `Hoy`, `Ayer`, `Hace 3 días` o la fecha. */
fun cuando(dia: LocalDate, hoy: LocalDate): String = when (val dias = ChronoUnit.DAYS.between(dia, hoy)) {
    0L -> "Hoy"
    1L -> "Ayer"
    in 2L..6L -> "Hace $dias días"
    else -> corta(dia)
}

private fun Libro.deDonde(g: Gasto): String {
    val prestamista = if (g.prestado > 0) deudas.firstOrNull { it.gastoId == g.id }?.acreedor else null
    return (g.salio.keys.map { etiqueta(it) } + listOfNotNull(prestamista?.let { "Prestó $it" })).joinToString(" y ")
}

private fun Ingreso.titulo() = when {
    tipo == TipoIngreso.SaldoInicial -> "Plata que ya había"
    tipo == TipoIngreso.Otro && nota.isNotEmpty() -> nota
    nota.isNotEmpty() -> "${tipo.etiqueta} · $nota"
    else -> tipo.etiqueta
}

fun Libro.movimientoDe(g: Gasto) =
    Movimiento(Borrable(Borrable.Tipo.Gasto, g.id), g.fecha, g.detalle, deDonde(g), g.total, Sentido.Sale)

/** Todo lo anotado, de lo más nuevo a lo más viejo. */
fun movimientos(libro: Libro): List<Movimiento> {
    val gastos = libro.gastos.map { libro.movimientoDe(it) }
    val ingresos = libro.ingresos.map {
        Movimiento(
            Borrable(Borrable.Tipo.Ingreso, it.id), it.fecha, it.titulo(), libro.etiqueta(it.cuenta), it.monto, Sentido.Entra,
        )
    }
    val pases = libro.pases.map {
        Movimiento(
            Borrable(Borrable.Tipo.Pase, it.id), it.fecha, "Pase de plata",
            "${libro.etiqueta(it.de)} a ${libro.etiqueta(it.a)}", it.monto, Sentido.Cambia,
        )
    }
    val ajustes = libro.ajustes.map {
        val falta = it.monto < 0
        Movimiento(
            Borrable(Borrable.Tipo.Ajuste, it.id), it.fecha, if (falta) "Plata que faltaba" else "Plata que sobraba",
            libro.etiqueta(it.cuenta), if (falta) -it.monto else it.monto, if (falta) Sentido.Falta else Sentido.Entra,
        )
    }
    val pagos = libro.deudas.flatMap { d ->
        d.pagos.map {
            Movimiento(
                Borrable(Borrable.Tipo.Pago, it.id), it.fecha, "Pago a ${d.acreedor}", libro.etiqueta(it.de), it.monto,
                Sentido.Sale,
            )
        }
    }
    return (gastos + ingresos + pases + ajustes + pagos)
        .sortedWith(compareByDescending<Movimiento> { it.fecha }.thenByDescending { it.que.id })
}

/** Todos los datos de un movimiento, para revisarlo, cambiarlo o borrarlo. */
@Composable
fun PantallaMovimiento(vm: CuentasViewModel) {
    val libro = vm.libro
    val que = vm.viendo ?: return
    val gasto = if (que.tipo == Borrable.Tipo.Gasto) libro.gastos.firstOrNull { it.id == que.id } else null
    val m = movimientos(libro).firstOrNull { it.que == que } ?: return
    val datos = buildList {
        add("Cuándo" to "${completa(m.fecha.toLocalDate())}, ${hora(m.fecha)}")
        if (gasto == null) {
            add("Dónde" to m.donde)
        } else {
            if (gasto.lugar.isNotEmpty()) add("Lugar" to gasto.lugar)
            for ((id, monto) in gasto.salio) add(libro.etiqueta(id) to formatear(monto))
            val deuda = libro.deudas.firstOrNull { it.gastoId == gasto.id }
            if (gasto.prestado > 0) add("Prestó ${deuda?.acreedor.orEmpty()}" to formatear(gasto.prestado))
            if (deuda != null && deuda.enCuotas) add("Cuotas" to "${deuda.cuotas} de ${formatear(deuda.valorCuota)}")
        }
    }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(start = 20.dp, top = 12.dp)) { Volver({ vm.volver() }) }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Encabezado(m.titulo)
            Encabezado(m.montoConSigno, tamano = 42)
            Panel {
                datos.forEachIndexed { i, (nombre, valor) ->
                    if (i > 0) HorizontalDivider(color = paleta.borde)
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(nombre, Modifier.weight(1f), color = paleta.suave, fontSize = 17.sp)
                        Text(valor, fontSize = 17.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.End)
                    }
                }
            }
        }
        Pie {
            QueFalta(vm)
            if (gasto != null) BotonPrincipal("Cambiar algo", { vm.editarGasto(gasto.id) })
            BotonBorrar("Borrar", vm.aConfirmar == que, { vm.aConfirmar = que }, { vm.borrar(que) })
        }
    }
}
