package io.github.neflim.cuentasclaras.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.neflim.cuentasclaras.Borrable
import io.github.neflim.cuentasclaras.CuentasViewModel
import io.github.neflim.cuentasclaras.Modo
import io.github.neflim.cuentasclaras.nucleo.Deuda
import io.github.neflim.cuentasclaras.nucleo.Urgencia
import io.github.neflim.cuentasclaras.nucleo.corta
import io.github.neflim.cuentasclaras.nucleo.formatear
import io.github.neflim.cuentasclaras.nucleo.vencimiento

/** Con más cuotas que estas, los pasos serían demasiado finos: va solo el texto. */
private const val MAX_PASOS = 24

@Composable
fun PantallaDeudas(vm: CuentasViewModel) {
    val libro = vm.libro
    val pendientes = remember(libro) { libro.deudasPendientes() }
    val pagadas = remember(libro) {
        libro.deudas.filter { it.restante == 0L }.sortedByDescending { it.fecha }.take(30)
    }
    var verPagadas by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, top = 20.dp, end = 20.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column {
                Text(segun("Debés en total", "Deben en total"), fontSize = 18.sp)
                Text(
                    formatear(libro.deudaTotal),
                    fontSize = 44.sp,
                    lineHeight = 50.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-1.2).sp,
                    maxLines = 1,
                )
            }
        }
        if (pendientes.isEmpty()) {
            item { Parrafo(segun("No le debés nada a nadie.", "No le deben nada a nadie."), color = paleta.suave) }
        }
        items(pendientes, key = { it.id }) { TarjetaDeuda(vm, it) }
        item { Boton("Anotar una deuda", { vm.empezar(Modo.Deuda) }, Modifier.testTag("nueva-deuda"), icono = Iconos.Mas) }
        item { Nota("Lo que se compra con tarjeta o con plata prestada se agrega solo.") }
        if (pagadas.isNotEmpty()) {
            item {
                Boton(
                    if (verPagadas) "Esconder las que ya se pagaron" else "Ver las que ya se pagaron (${pagadas.size})",
                    { verPagadas = !verPagadas },
                )
            }
            if (verPagadas) items(pagadas, key = { it.id }) { TarjetaDeuda(vm, it) }
        }
    }
}

@Composable
private fun TarjetaDeuda(vm: CuentasViewModel, d: Deuda) {
    val libro = vm.libro
    val saldada = d.restante == 0L
    val vence = d.proximoVence
    val (cuando, color) = when {
        saldada -> "Pagada" to paleta.textoIngreso
        vence == null -> "Sin fecha de pago" to paleta.suave
        else -> {
            val (texto, urgencia) = vencimiento(vence, vm.hoy)
            texto to if (urgencia == Urgencia.Tranqui) paleta.suave else paleta.alerta
        }
    }
    var abierta by rememberSaveable(d.id) { mutableStateOf(false) }

    Panel(Modifier.testTag("deuda-${d.acreedor}"), espacio = 12.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text(
                    d.tarjeta?.let { libro.etiqueta(it) } ?: d.acreedor,
                    fontSize = 20.sp,
                    lineHeight = 25.sp,
                    fontWeight = FontWeight.Bold,
                )
                Nota(d.motivo.ifEmpty { "Desde ${corta(d.fecha.toLocalDate())}" })
            }
            Text(formatear(if (saldada) d.monto else d.restante), fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        if (d.enCuotas) {
            val pagas = if (saldada) d.cuotas else d.cuotaActual - 1
            if (d.cuotas <= MAX_PASOS) {
                Row(horizontalArrangement = Arrangement.spacedBy(if (d.cuotas > 12) 2.dp else 5.dp)) {
                    repeat(d.cuotas) { i ->
                        Box(
                            Modifier
                                .weight(1f)
                                .height(10.dp)
                                .clip(CircleShape)
                                .background(if (i < pagas) paleta.barraHoy else paleta.vacio),
                        )
                    }
                }
            }
            Parrafo("Van $pagas de ${d.cuotas} cuotas pagas")
        } else if (!saldada && d.restante < d.monto) {
            Parrafo("Ya se pagaron ${formatear(d.monto - d.restante)} de ${formatear(d.monto)}")
        }
        Text(cuando, color = color, fontSize = 17.sp, fontWeight = FontWeight.Medium)
        if (!saldada) {
            BotonPrincipal(
                (if (d.enCuotas) "Ya pagué la cuota de " else "Ya pagué ") + formatear(d.aPagarAhora),
                { vm.empezarPago(d.id) }, Modifier.testTag("pagar-${d.acreedor}"),
            )
        }
        val suelta = d.gastoId == null && d.pagos.isEmpty()
        if (suelta || d.pagos.isNotEmpty()) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(role = Role.Button) { abierta = !abierta }
                    .heightIn(min = 48.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    when {
                        abierta -> "Esconder"
                        d.pagos.isEmpty() -> "Borrar esta deuda"
                        else -> "Ver los pagos (${d.pagos.size})"
                    },
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
        if (abierta) {
            for (p in d.pagos) {
                val que = Borrable(Borrable.Tipo.Pago, p.id)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Parrafo("${formatear(p.monto)} el ${corta(p.fecha.toLocalDate())}, con ${libro.etiqueta(p.de)}")
                    BotonBorrar("Borrar este pago", vm.aConfirmar == que, { vm.aConfirmar = que }, { vm.borrar(que) })
                }
            }
            if (suelta) {
                val que = Borrable(Borrable.Tipo.Deuda, d.id)
                BotonBorrar("Borrar esta deuda", vm.aConfirmar == que, { vm.aConfirmar = que }, { vm.borrar(que) })
            }
        }
    }
}
