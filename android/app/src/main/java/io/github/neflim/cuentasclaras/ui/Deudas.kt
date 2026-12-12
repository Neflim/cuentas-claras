package io.github.neflim.cuentasclaras.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.neflim.cuentasclaras.Borrable
import io.github.neflim.cuentasclaras.CuentasViewModel
import io.github.neflim.cuentasclaras.nucleo.Deuda
import io.github.neflim.cuentasclaras.nucleo.Persona
import io.github.neflim.cuentasclaras.nucleo.Urgencia
import io.github.neflim.cuentasclaras.nucleo.completa
import io.github.neflim.cuentasclaras.nucleo.corta
import io.github.neflim.cuentasclaras.nucleo.formatear
import io.github.neflim.cuentasclaras.nucleo.vencimiento

@Composable
fun PantallaDeudas(vm: CuentasViewModel) {
    val libro = vm.libro
    val f = vm.deuda
    var eligiendoFecha by remember { mutableStateOf(false) }
    val pendientes = libro.deudasPendientes()
    val pagadas = libro.deudas.filter { it.restante == 0L }.sortedByDescending { it.fecha }.take(30)

    Pagina {
        item {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Nota("Debés en total")
                Text(formatear(libro.deudaTotal), fontSize = 34.sp, fontWeight = FontWeight.Bold)
            }
        }
        if (pendientes.isEmpty()) item { Nota("No debés nada.", Modifier.fillMaxWidth(), centrada = true) }
        items(pendientes, key = { it.id }) { TarjetaDeuda(vm, it) }
        item {
            Tarjeta {
                Titulo("Nueva deuda")
                Nota("Las compras con plata prestada se agregan solas. Usá esto para otras deudas.")
                Campo(
                    f.acreedor, { f.acreedor = it }, "¿A quién?", "deuda-acreedor",
                    Modifier.fillMaxWidth(), mayusculas = KeyboardCapitalization.Words,
                )
                Campo(f.motivo, { f.motivo = it }, "¿Por qué? (opcional)", "deuda-motivo", Modifier.fillMaxWidth())
                CampoMonto(f.monto, { f.monto = it }, "deuda-monto", Modifier.fillMaxWidth(), "¿Cuánto?")
                VistaPrevia(f.monto)
                Boton(
                    f.vence?.let { "Pagar el ${completa(it)}" } ?: "¿Cuándo pagar?",
                    { eligiendoFecha = true },
                    Modifier.fillMaxWidth(),
                )
                Nota("¿Sumar la plata a un saldo?")
                Selector<Persona?>(
                    listOf(null to "No", Persona.Yo to libro.nombreYo, Persona.Ella to libro.nombreElla),
                    f.entroA,
                ) { f.entroA = it }
                BotonPrincipal("Anotar deuda", { vm.anotarDeuda() }, Modifier.fillMaxWidth())
            }
        }
        if (pagadas.isNotEmpty()) item { Titulo("Pagadas", Modifier.padding(top = 8.dp)) }
        items(pagadas, key = { it.id }) { TarjetaDeuda(vm, it) }
    }

    if (eligiendoFecha) {
        ElegirFecha(f.vence ?: vm.hoy.plusWeeks(1), { f.vence = it }, { eligiendoFecha = false }, "Sin fecha")
    }
}

@Composable
private fun TarjetaDeuda(vm: CuentasViewModel, d: Deuda) {
    val libro = vm.libro
    val saldada = d.restante == 0L
    val pagando = !saldada && vm.pago.deudaId == d.id
    val vence = d.vence
    val (cuando, color) = when {
        saldada -> "Pagada" to Verde
        vence == null -> "Sin fecha de pago" to Gris
        else -> {
            val (texto, urgencia) = vencimiento(vence, vm.hoy)
            texto to when (urgencia) {
                Urgencia.Vencida -> Rojo
                Urgencia.Pronto -> Ambar
                Urgencia.Tranqui -> Gris
            }
        }
    }
    val desde = "Desde ${corta(d.fecha.toLocalDate())}"
    val borrarDeuda = Borrable(Borrable.Tipo.Deuda, d.id)

    Tarjeta {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Titulo(d.acreedor)
                Nota(if (d.motivo.isEmpty()) desde else "${d.motivo} · $desde")
                Nota(cuando, color = color)
            }
            Column(horizontalAlignment = Alignment.End) {
                Titulo(formatear(if (saldada) d.monto else d.restante))
                if (!saldada && d.pagado > 0) Nota("de ${formatear(d.monto)}")
            }
        }

        if (pagando) {
            CampoMonto(vm.pago.monto, { vm.pago.monto = it }, "pago-monto", Modifier.fillMaxWidth(), "¿Cuánto pagaste?")
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Nota("sale de")
                Selector(Persona.entries.map { it to libro.nombre(it) }, vm.pago.de) { vm.pago.de = it }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Boton("Cancelar", { vm.pago.deudaId = null })
                BotonPrincipal("Confirmar pago", { vm.confirmarPago() }, Modifier.weight(1f))
            }
        } else if (!saldada || d.gastoId == null) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!saldada) Boton("Pagar", { vm.empezarPago(d.id) })
                if (d.gastoId == null) {
                    BotonBorrar(
                        vm.aConfirmar == borrarDeuda,
                        { vm.aConfirmar = borrarDeuda },
                        { vm.borrar(borrarDeuda) },
                    )
                }
            }
        }

        for (p in d.pagos) {
            val que = Borrable(Borrable.Tipo.Pago, p.id)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Nota(
                    "Pagado ${formatear(p.monto)} · ${corta(p.fecha.toLocalDate())} · ${libro.nombre(p.de)}",
                    Modifier.weight(1f),
                )
                BotonBorrar(vm.aConfirmar == que, { vm.aConfirmar = que }, { vm.borrar(que) })
            }
        }
    }
}
