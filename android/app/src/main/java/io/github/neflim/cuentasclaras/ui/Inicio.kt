package io.github.neflim.cuentasclaras.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.neflim.cuentasclaras.CuentasViewModel
import io.github.neflim.cuentasclaras.Modo
import io.github.neflim.cuentasclaras.Pantalla
import io.github.neflim.cuentasclaras.Variante
import io.github.neflim.cuentasclaras.nucleo.Cuenta
import io.github.neflim.cuentasclaras.nucleo.Libro
import io.github.neflim.cuentasclaras.nucleo.Persona
import io.github.neflim.cuentasclaras.nucleo.formatear

/** Cuántos movimientos se ven en Inicio. */
private const val ULTIMOS = 40

@Composable
fun PantallaInicio(vm: CuentasViewModel) {
    val libro = vm.libro
    val saldos = remember(libro) { libro.saldos() }
    val cargadas = remember(libro) { libro.cuentasConSaldo.filter { libro.tienePlataCargada(it.id) } }
    val movimientos = remember(libro) { movimientos(libro).take(ULTIMOS) }
    fun suma(cuentas: List<Cuenta>) = cuentas.sumOf { saldos[it.id] ?: 0L }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
        item {
            Box {
                Column(
                    // Los botones se apoyan mitad en la cabecera y mitad afuera.
                    Modifier
                        .padding(bottom = 66.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
                        .background(paleta.cabecera)
                        .padding(start = 24.dp, top = 20.dp, end = 24.dp, bottom = 74.dp),
                ) {
                    val total = if (cargadas.isEmpty()) null else suma(cargadas)
                    val deuda = libro.deudaTotal
                    Text(segun("Tenés en total", "Entre los dos tienen"), color = paleta.sobreCabecera, fontSize = 18.sp)
                    Text(
                        total?.let(::formatear) ?: "—",
                        Modifier.testTag("total"),
                        color = paleta.sobreCabecera,
                        fontSize = if ((total?.let(::formatear)?.length ?: 0) > 11) 36.sp else 48.sp,
                        lineHeight = 54.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-1.2).sp,
                        maxLines = 1,
                    )
                    if (deuda > 0) {
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(role = Role.Button) { vm.ir(Pantalla.Deudas) }
                                .heightIn(min = 48.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Text(
                                "${segun("Y debés", "Y deben")} ${formatear(deuda)}",
                                color = paleta.sobreCabecera,
                                fontSize = 17.sp,
                                textDecoration = TextDecoration.Underline,
                            )
                        }
                    }
                }
                Row(
                    Modifier.align(Alignment.BottomCenter).padding(horizontal = 20.dp).height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    BotonGrande(
                        segun("Gasté plata", "Se gastó plata"), Iconos.Sale, paleta.gasto, paleta.sobreGasto,
                        paleta.iconoGasto, "gaste",
                    ) { vm.empezar(Modo.Gasto) }
                    BotonGrande(
                        segun("Me entró plata", "Entró plata"), Iconos.Entra, paleta.ingreso, paleta.sobreIngreso,
                        paleta.sobreIngreso, "entro",
                    ) { vm.empezar(Modo.Ingreso) }
                }
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, top = 22.dp, end = 20.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Titulo("Dónde está la plata", Modifier.weight(1f))
                BotonChico("+ Agregar", { vm.nuevaCuenta() }, Modifier.testTag("agregar-cuenta"))
            }
        }
        if (Variante.ES_PAREJA) {
            for (p in Persona.entries) {
                item {
                    val suyas = libro.cuentas.filter { it.dueno == p }.sortedBy { it.esTarjeta }
                    val conPlata = cargadas.filter { it.dueno == p }
                    PanelCuentas(vm, suyas, saldos) {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 56.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            EtiquetaPersona(p, libro.nombre(p))
                            Text(
                                if (conPlata.isEmpty()) "—" else formatear(suma(conPlata)),
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        } else {
            item { PanelCuentas(vm, libro.cuentasConSaldo + libro.tarjetas, saldos) }
        }
        if (libro.cuentasConSaldo.size > 1) {
            item {
                Boton(
                    "Pasé plata de un lugar a otro", { vm.empezar(Modo.Pase) },
                    Modifier.padding(horizontal = 20.dp).testTag("pase"), icono = Iconos.Cambia,
                )
            }
        }
        item { Titulo("Lo último anotado", Modifier.padding(start = 20.dp, top = 28.dp, bottom = 6.dp)) }
        if (movimientos.isEmpty()) {
            item {
                Parrafo(
                    "Todavía nada. Probá con tu última compra: tocá «${segun("Gasté plata", "Se gastó plata")}».",
                    Modifier.padding(horizontal = 20.dp),
                    color = paleta.suave,
                )
            }
        }
        items(movimientos, key = { "${it.que.tipo}-${it.que.id}" }) { FilaMovimiento(vm, it) }
    }
}

@Composable
private fun RowScope.BotonGrande(
    texto: String,
    icono: ImageVector,
    fondo: Color,
    tinta: Color,
    tintaIcono: Color,
    etiqueta: String,
    alTocar: () -> Unit,
) {
    Column(
        Modifier
            .weight(1f)
            .fillMaxHeight()
            .heightIn(min = 124.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(fondo)
            .clickable(role = Role.Button, onClick = alTocar)
            .testTag(etiqueta)
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Icon(icono, null, Modifier.size(34.dp), tint = tintaIcono)
        Text(texto, Modifier.padding(top = 10.dp), color = tinta, fontSize = 22.sp, lineHeight = 25.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun PanelCuentas(
    vm: CuentasViewModel,
    cuentas: List<Cuenta>,
    saldos: Map<Long, Long>,
    arriba: (@Composable () -> Unit)? = null,
) {
    Column(
        Modifier
            .padding(start = 20.dp, end = 20.dp, bottom = 10.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(paleta.panel),
    ) {
        if (arriba != null) Box(Modifier.padding(horizontal = 16.dp)) { arriba() }
        cuentas.forEachIndexed { i, c ->
            if (i > 0 || arriba != null) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = paleta.borde)
            FilaCuenta(vm, vm.libro, c, saldos[c.id] ?: 0L)
        }
    }
}

@Composable
private fun FilaCuenta(vm: CuentasViewModel, libro: Libro, cuenta: Cuenta, saldo: Long) {
    val (texto, color) = if (cuenta.esTarjeta) {
        val debe = libro.deudaDeTarjeta(cuenta.id)
        if (debe > 0) "Debe ${formatear(debe)}" to paleta.alerta else "Sin deuda" to paleta.suave
    } else {
        when {
            !libro.tienePlataCargada(cuenta.id) -> "Poner cuánto hay" to paleta.suave
            saldo < 0 -> formatear(saldo) to paleta.alerta
            else -> formatear(saldo) to paleta.texto
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button) { vm.verCuenta(cuenta.id) }
            .testTag("cuenta-${libro.etiqueta(cuenta.id)}")
            .heightIn(min = 58.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(iconoDe(cuenta.tipo), null, Modifier.size(26.dp))
        Text(cuenta.nombre, Modifier.weight(1f), fontSize = 17.sp, lineHeight = 21.sp)
        // Un monto nunca se corta; las palabras sí pueden pasar a otro renglón con la letra grande.
        val esMonto = texto.any { it.isDigit() }
        Text(
            texto,
            if (esMonto) Modifier else Modifier.weight(1.4f, fill = false),
            color = color,
            fontSize = 17.sp,
            lineHeight = 21.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.End,
        )
        Icon(Iconos.Siguiente, null, Modifier.size(18.dp), tint = paleta.suave)
    }
}

/** Un movimiento en una lista. Al tocarlo se ve completo y se puede cambiar o borrar. */
@Composable
fun FilaMovimiento(vm: CuentasViewModel, m: Movimiento) {
    val color = when (m.sentido) {
        Sentido.Entra -> paleta.textoIngreso
        Sentido.Sale -> paleta.texto
        Sentido.Falta -> paleta.alerta
        Sentido.Cambia -> paleta.suave
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button) { vm.ver(m.que) }
            .testTag("movimiento-${m.titulo}")
            .heightIn(min = 60.dp)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(m.titulo, fontSize = 17.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium)
            Nota("${cuando(m.fecha.toLocalDate(), vm.hoy)} · ${m.donde}")
        }
        Text(m.montoConSigno, color = color, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
    }
}
