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
import io.github.neflim.cuentasclaras.Variante
import io.github.neflim.cuentasclaras.conSaldoO
import io.github.neflim.cuentasclaras.nucleo.Deuda
import io.github.neflim.cuentasclaras.nucleo.MAXIMO
import io.github.neflim.cuentasclaras.nucleo.MAX_CUOTAS
import io.github.neflim.cuentasclaras.nucleo.Urgencia
import io.github.neflim.cuentasclaras.nucleo.completa
import io.github.neflim.cuentasclaras.nucleo.corta
import io.github.neflim.cuentasclaras.nucleo.formatear
import io.github.neflim.cuentasclaras.nucleo.parsearMonto
import io.github.neflim.cuentasclaras.nucleo.vencimiento

@Composable
fun PantallaDeudas(vm: CuentasViewModel) {
    val libro = vm.libro
    val f = vm.deuda
    var eligiendoFecha by remember { mutableStateOf(false) }
    val deudaTotal = remember(libro) { libro.deudaTotal }
    val pendientes = remember(libro) { libro.deudasPendientes() }
    val pagadas = remember(libro) {
        libro.deudas.filter { it.restante == 0L }.sortedByDescending { it.fecha }.take(30)
    }
    val opcionesConSaldo = remember(libro) { libro.opcionesConSaldo() }

    Pagina {
        item {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Nota("Debés en total")
                Text(formatear(deudaTotal), fontSize = 34.sp, fontWeight = FontWeight.Bold)
            }
        }
        if (pendientes.isEmpty()) item { Nota("No debés nada.", Modifier.fillMaxWidth(), centrada = true) }
        items(pendientes, key = { it.id }) { TarjetaDeuda(vm, it, opcionesConSaldo) }
        item {
            Tarjeta {
                Titulo("Nueva deuda")
                Nota("Las compras con tarjeta o con plata prestada se agregan solas. Usá esto para otras deudas.")
                Campo(
                    f.acreedor, { f.acreedor = it }, "¿A quién?", "deuda-acreedor",
                    Modifier.fillMaxWidth(), mayusculas = KeyboardCapitalization.Words,
                )
                Campo(f.motivo, { f.motivo = it }, "¿Por qué? (opcional)", "deuda-motivo", Modifier.fillMaxWidth())
                Selector(listOf(false to "Un solo pago", true to "En cuotas"), f.enCuotas) { f.enCuotas = it }
                if (f.enCuotas) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Nota("¿Cuántas cuotas?")
                            Campo(f.cuotas, { f.cuotas = it }, "12", "deuda-cuotas", Modifier.fillMaxWidth(), numerico = true)
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Nota(if (Variante.ES_PAREJA) "¿Cuál pagan ahora?" else "¿Cuál pagás ahora?")
                            Campo(
                                f.cuotaActual, { f.cuotaActual = it }, "1", "deuda-cuota-actual",
                                Modifier.fillMaxWidth(), numerico = true,
                            )
                        }
                    }
                    Nota(
                        if (Variante.ES_PAREJA) {
                            "Si recién empieza, es la 1. Si ya pagaron 3, es la 4."
                        } else {
                            "Si recién empieza, es la 1. Si ya pagaste 3, es la 4."
                        },
                    )
                    CampoMonto(f.monto, { f.monto = it }, "deuda-monto", Modifier.fillMaxWidth(), "¿Cuánto es cada cuota?")
                    val valorCuota = if (f.monto.isBlank()) null else runCatching { parsearMonto(f.monto) }.getOrNull()
                    val cuotas = f.cuotas.trim().toIntOrNull()
                    when {
                        f.monto.isNotBlank() && valorCuota == null -> Nota("monto no válido", color = Rojo)
                        valorCuota != null && valorCuota > 0L && cuotas != null && cuotas in 1..MAX_CUOTAS -> {
                            if (valorCuota <= MAXIMO / cuotas) {
                                Nota("Total de las cuotas: ${formatear(valorCuota * cuotas)}")
                            } else {
                                Nota("Ese monto es demasiado grande", color = Rojo)
                            }
                        }
                    }
                } else {
                    CampoMonto(f.monto, { f.monto = it }, "deuda-monto", Modifier.fillMaxWidth(), "¿Cuánto?")
                    VistaPrevia(f.monto)
                }
                Boton(
                    f.vence?.let { (if (f.enCuotas) "Esa cuota vence el " else "Pagar el ") + completa(it) }
                        ?: if (f.enCuotas) "¿Cuándo vence esa cuota?" else "¿Cuándo pagar?",
                    { eligiendoFecha = true },
                    Modifier.fillMaxWidth(),
                )
                if (!f.enCuotas) {
                    Nota(
                        if (Variante.ES_PAREJA) {
                            "¿Les dieron la plata? Elegí a qué cuenta entró"
                        } else {
                            "¿Te dieron la plata? Elegí a qué cuenta entró"
                        },
                    )
                    Opciones(
                        listOf(Opcion<Long?>(null, "No")) + opcionesConSaldo.map { Opcion<Long?>(it.valor, it.nombre, it.color) },
                        f.entroA,
                        "deuda-entro",
                    ) { f.entroA = it }
                }
                BotonPrincipal("Anotar deuda", { vm.anotarDeuda() }, Modifier.fillMaxWidth())
            }
        }
        if (pagadas.isNotEmpty()) item { Titulo("Pagadas", Modifier.padding(top = 8.dp)) }
        items(pagadas, key = { it.id }) { TarjetaDeuda(vm, it, opcionesConSaldo) }
    }

    if (eligiendoFecha) {
        ElegirFecha(f.vence ?: vm.hoy.plusWeeks(1), { f.vence = it }, { eligiendoFecha = false }, "Sin fecha")
    }
}

@Composable
private fun TarjetaDeuda(vm: CuentasViewModel, d: Deuda, opcionesConSaldo: List<Opcion<Long>>) {
    val libro = vm.libro
    val saldada = d.restante == 0L
    val pagando = !saldada && vm.pago.deudaId == d.id
    val vence = d.proximoVence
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
                val tarjeta = d.tarjeta?.let { libro.cuenta(it) }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (tarjeta != null) Punto(colorDe(tarjeta))
                    Titulo(tarjeta?.let { libro.etiqueta(it.id) } ?: d.acreedor)
                }
                Nota(if (d.motivo.isEmpty()) desde else "${d.motivo} · $desde")
                if (d.enCuotas) {
                    val estado = if (saldada) "${d.cuotas} cuotas pagadas" else "Cuota ${d.cuotaActual} de ${d.cuotas}"
                    Nota("$estado · ${formatear(d.valorCuota)} cada una", color = Texto)
                }
                Nota(if (!saldada && d.enCuotas && vence != null) "Próxima: $cuando" else cuando, color = color)
            }
            Column(horizontalAlignment = Alignment.End) {
                Titulo(formatear(if (saldada) d.monto else d.restante))
                if (!saldada && d.restante < d.monto) Nota("de ${formatear(d.monto)}")
            }
        }

        if (pagando) {
            CampoMonto(vm.pago.monto, { vm.pago.monto = it }, "pago-monto", Modifier.fillMaxWidth(), "¿Cuánto pagaste?")
            Nota("Sale de")
            Opciones(opcionesConSaldo, libro.conSaldoO(vm.pago.de), "pago-de") { vm.pago.de = it }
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
                    "Pagado ${formatear(p.monto)} · ${corta(p.fecha.toLocalDate())} · ${libro.etiqueta(p.de)}",
                    Modifier.weight(1f),
                )
                BotonBorrar(vm.aConfirmar == que, { vm.aConfirmar = que }, { vm.borrar(que) })
            }
        }
    }
}
