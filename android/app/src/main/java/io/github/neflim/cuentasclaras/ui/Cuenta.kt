package io.github.neflim.cuentasclaras.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import io.github.neflim.cuentasclaras.Borrable
import io.github.neflim.cuentasclaras.CuentasViewModel
import io.github.neflim.cuentasclaras.Variante
import io.github.neflim.cuentasclaras.conSaldoO
import io.github.neflim.cuentasclaras.nucleo.Libro
import io.github.neflim.cuentasclaras.nucleo.Persona
import io.github.neflim.cuentasclaras.nucleo.TipoCuenta
import io.github.neflim.cuentasclaras.nucleo.formatear
import io.github.neflim.cuentasclaras.nucleo.parsearMonto

private val TIPOS = listOf(
    Opcion(TipoCuenta.Banco, "Banco", "El que sea: Nación, Galicia…", Iconos.Banco),
    Opcion(TipoCuenta.Billetera, "Billetera virtual", "Ualá, Cuenta DNI, Personal Pay…", Iconos.Celular),
    Opcion(TipoCuenta.Tarjeta, "Tarjeta de crédito", "Lo que se compra queda como deuda", Iconos.Tarjeta),
    Opcion(TipoCuenta.Efectivo, "Efectivo", "Ahorros, una alcancía, la caja del puesto", Iconos.Efectivo),
)

@Composable
private fun Dueno(vm: CuentasViewModel) {
    Seccion("¿De quién es?") {
        Opciones(Persona.entries.map { Opcion(it, vm.libro.nombre(it)) }, vm.cuenta.dueno, "cuenta-dueno") { vm.cuenta.dueno = it }
    }
}

@Composable
private fun Tipo(vm: CuentasViewModel) {
    Opciones(TIPOS, vm.cuenta.tipo, "cuenta-tipo", columnas = 1, alto = 64.dp) { vm.cuenta.tipo = it }
}

/** Agregar una cuenta, o ver una que ya está para corregir cuánto hay, cambiarla o borrarla. */
@Composable
fun PantallaCuenta(vm: CuentasViewModel) {
    val f = vm.cuenta
    val editando = f.editando
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(start = 20.dp, top = 12.dp)) { Volver({ vm.volver() }) }
        if (editando == null) Nueva(vm) else Existente(vm, editando)
    }
}

@Composable
private fun Nueva(vm: CuentasViewModel) {
    val f = vm.cuenta
    Hoja(
        pie = {
            QueFalta(vm)
            BotonPrincipal("Agregar", { vm.guardarCuenta() }, Modifier.testTag("guardar-cuenta"))
        },
    ) {
        item { Encabezado("¿Qué querés agregar?") }
        if (Variante.ES_PAREJA) item { Dueno(vm) }
        item { Tipo(vm) }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Campo(
                    "¿Cómo le decís?", f.nombre, { f.nombre = it }, "El nombre que quieras", "cuenta-nombre",
                    mayusculas = KeyboardCapitalization.Words,
                )
                Sugerencias(f.tipo) { f.nombre = it }
            }
        }
        if (f.tipo != TipoCuenta.Tarjeta) {
            item { CampoMonto("¿Cuánto hay ahora?", f.monto, { f.monto = it }, "cuenta-monto") }
        }
    }
}

@Composable
private fun Existente(vm: CuentasViewModel, id: Long) {
    val f = vm.cuenta
    val libro = vm.libro
    val c = libro.cuenta(id) ?: return
    val cambio = f.nombre.trim() != c.nombre || f.tipo != c.tipo || f.dueno != c.dueno
    val estado = when {
        c.esTarjeta -> libro.deudaDeTarjeta(id).let { if (it > 0) "Se deben ${formatear(it)}" else "Sin deuda" }
        libro.tienePlataCargada(id) -> "Hay ${formatear(libro.saldo(id))}"
        else -> "Todavía no pusiste cuánto hay"
    }
    Hoja(
        pie = {
            QueFalta(vm)
            if (cambio) BotonPrincipal("Guardar cambios", { vm.guardarCuenta() }, Modifier.testTag("guardar-cuenta"))
        },
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Encabezado(c.nombre)
                if (Variante.ES_PAREJA) EtiquetaPersona(c.dueno, libro.nombre(c.dueno))
                Parrafo(estado)
            }
        }
        if (!c.esTarjeta) item { Contar(vm, id) }
        item {
            Campo(
                "Cambiar el nombre", f.nombre, { f.nombre = it }, "Nombre", "cuenta-nombre",
                mayusculas = KeyboardCapitalization.Words,
            )
        }
        if (f.masDatos) {
            if (Variante.ES_PAREJA) item { Dueno(vm) }
            item { Seccion("¿Qué es?") { Tipo(vm) } }
        } else {
            item { Boton(segun("Cambiar qué es", "Cambiar qué es o de quién"), { f.masDatos = true }) }
        }
        item {
            val que = Borrable(Borrable.Tipo.Cuenta, id)
            if (libro.sePuedeBorrar(id)) {
                BotonBorrar("Borrar ${c.nombre}", vm.aConfirmar == que, { vm.aConfirmar = que }, { vm.borrar(que) })
            } else {
                Recuadro(
                    if (libro.enUso(id)) {
                        "No se puede borrar porque ya tiene cosas anotadas: se perderían esos gastos o ingresos."
                    } else {
                        "No se puede borrar porque es el único lugar con plata. Agregá otro primero."
                    },
                )
            }
        }
    }
}

// ---- ¿Falta plata? ----

/** Qué va a pasar si se guarda lo contado, antes de guardarlo. */
@Composable
private fun Diferencia(libro: Libro, cuenta: Long, escrito: String) {
    val segunApp = libro.saldo(cuenta)
    val sinInicio = !libro.tienePuntoDePartida(cuenta)
    if (escrito.isBlank()) {
        if (libro.tienePlataCargada(cuenta)) Nota("Según lo anotado, tiene que haber ${formatear(segunApp)}.")
        return
    }
    val contado = runCatching { parsearMonto(escrito) }.getOrElse {
        Nota(it.message.orEmpty(), color = paleta.alerta)
        return
    }
    when {
        sinInicio && contado >= segunApp -> Nota("Vas a empezar con ${formatear(contado)}.")
        contado == segunApp -> Nota("¡Coincide justo!", color = paleta.textoIngreso)
        contado < segunApp -> Nota("Faltan ${formatear(segunApp - contado)}. Quedan anotados como plata que faltaba.", color = paleta.alerta)
        else -> Nota("Sobran ${formatear(contado - segunApp)}. Se corrige el total.")
    }
}

@Composable
private fun Contar(vm: CuentasViewModel, cuenta: Long) {
    val f = vm.contar
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        CampoMonto(
            if (vm.libro.tienePlataCargada(cuenta)) "¿No coincide? Poné cuánto hay de verdad" else "¿Cuánto hay ahora?",
            f.contado, { f.contado = it }, "contado",
        )
        Diferencia(vm.libro, cuenta, f.contado)
        if (f.contado.isNotBlank()) Boton("Guardar cuánto hay", { vm.contarPlata() }, Modifier.testTag("guardar-contado"))
    }
}

@Composable
fun PantallaContar(vm: CuentasViewModel) {
    val libro = vm.libro
    val f = vm.contar
    val cuenta = libro.conSaldoO(f.cuenta)
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(start = 20.dp, top = 12.dp)) { Volver({ vm.volver() }) }
        Hoja(
            pie = {
                QueFalta(vm)
                BotonPrincipal("Guardar", { vm.contarPlata() }, activo = f.contado.isNotBlank())
            },
        ) {
            item { Encabezado("¿Falta plata?") }
            item { Parrafo("Elegí un lugar, contá lo que hay de verdad y la app te dice si coincide con lo anotado.") }
            item { ElegirCuenta(libro, libro.cuentasConSaldo, cuenta, "contar") { f.cuenta = it } }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CampoMonto("¿Cuánto contaste?", f.contado, { f.contado = it }, "contado")
                    Diferencia(libro, cuenta, f.contado)
                }
            }
        }
    }
}
