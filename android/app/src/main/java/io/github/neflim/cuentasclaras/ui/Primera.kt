package io.github.neflim.cuentasclaras.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.neflim.cuentasclaras.CuentasViewModel
import io.github.neflim.cuentasclaras.FormPrimera
import io.github.neflim.cuentasclaras.Lugar
import io.github.neflim.cuentasclaras.Variante
import io.github.neflim.cuentasclaras.nucleo.Persona
import io.github.neflim.cuentasclaras.nucleo.TipoCuenta

/** Los más comunes, para no tener que escribirlos. Cualquier otro se agrega a mano. */
private val ATAJOS = listOf(
    "Efectivo" to TipoCuenta.Efectivo,
    "Mercado Pago" to TipoCuenta.Billetera,
    "Ualá" to TipoCuenta.Billetera,
    "Naranja X" to TipoCuenta.Billetera,
)

/** Nombres sugeridos al agregar una cuenta de cada tipo. */
fun sugerencias(tipo: TipoCuenta): List<String> = when (tipo) {
    TipoCuenta.Banco -> listOf("Banco Nación", "Banco Provincia", "Banco Galicia", "Santander", "BBVA", "Brubank")
    TipoCuenta.Billetera -> listOf("Mercado Pago", "Ualá", "Cuenta DNI", "Personal Pay")
    TipoCuenta.Tarjeta -> listOf("Visa", "Mastercard", "Cabal", "American Express")
    TipoCuenta.Efectivo -> listOf("Ahorros", "Alcancía")
}

/** Las preguntas del principio: se ven una sola vez, antes de anotar nada. */
@Composable
fun PantallaPrimera(vm: CuentasViewModel) {
    val f = vm.primera
    val puedeVolver = f.agregando != null || f.paso == FormPrimera.Paso.Montos ||
        (Variante.ES_PAREJA && f.paso == FormPrimera.Paso.Lugares)
    val volver: () -> Unit = { vm.volverPrimera() }
    BackHandler(enabled = puedeVolver, onBack = volver)

    val quien = if (Variante.ES_PAREJA) "${f.nombre(f.persona)}, " else ""
    // «¿Dónde…?» pasa a «Ana, ¿dónde…?».
    fun pregunta(texto: String) =
        if (quien.isEmpty()) texto else "$quien¿" + texto.drop(1).replaceFirstChar { it.lowercase() }
    Box(Modifier.fillMaxSize()) {
        Box(if (f.agregando != null) Modifier.clearAndSetSemantics {} else Modifier) { Preguntas(vm, ::pregunta, volver) }
        f.agregando?.let { AgregarLugar(vm, it) }
    }
}

@Composable
private fun Preguntas(vm: CuentasViewModel, pregunta: (String) -> String, volver: () -> Unit) {
    val f = vm.primera
    when (f.paso) {
        FormPrimera.Paso.Nombres -> Paso(
            vm, "¿Quiénes la van a usar?", "Cada persona va a tener sus propias cuentas.", null, "Seguir",
            debajo = { YaTengoCopia(vm) },
        ) {
            item {
                Campo(
                    "Primera persona", f.ella, { f.ella = it }, "Ej.: Ana", "primera-ella",
                    mayusculas = KeyboardCapitalization.Words,
                )
            }
            item {
                Campo(
                    "Segunda persona", f.yo, { f.yo = it }, "Ej.: Leo", "primera-yo",
                    mayusculas = KeyboardCapitalization.Words,
                )
            }
        }
        FormPrimera.Paso.Lugares -> Paso(
            vm, pregunta("¿Dónde tenés tu plata?"), "Tocá todo lo que uses. Después podés agregar más.",
            if (Variante.ES_PAREJA) volver else null, "Seguir",
            debajo = {
                Nota("No te pedimos claves ni datos del banco.", Modifier.align(Alignment.CenterHorizontally))
                if (!Variante.ES_PAREJA) YaTengoCopia(vm)
            },
        ) {
            val elegidos = f.lugares.toList()
            val propios = elegidos.filter { l -> ATAJOS.none { it.first == l.nombre } }.map { it.nombre to it.tipo }
            for (fila in (ATAJOS + propios).chunked(2)) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        for ((nombre, tipo) in fila) {
                            val elegido = elegidos.any { it.nombre == nombre }
                            Mosaico(nombre, tipo, elegido, Modifier.weight(1f)) {
                                vm.mensaje = null
                                if (elegido) f.lugares.removeAll { it.nombre == nombre } else f.lugares.add(Lugar(nombre, tipo))
                            }
                        }
                        if (fila.size == 1) Box(Modifier.weight(1f))
                    }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Agregar("Agregar un banco", TipoCuenta.Banco, f)
                    Agregar("Agregar una tarjeta de crédito", TipoCuenta.Tarjeta, f)
                    Agregar("Agregar otra billetera", TipoCuenta.Billetera, f)
                }
            }
        }
        FormPrimera.Paso.Montos -> Paso(
            vm, pregunta("¿Cuánto tenés hoy?"), "Si no sabés justo, poné más o menos. Se puede corregir.",
            volver,
            if (Variante.ES_PAREJA && f.persona == Persona.Ella) "Seguir con ${f.nombre(Persona.Yo)}" else "Listo, empezar",
        ) {
            for (l in f.lugares.filter { it.tipo != TipoCuenta.Tarjeta }) {
                item { CampoMonto(l.nombre, l.monto, { l.monto = it }, "tengo-${l.nombre}") }
            }
            if (f.lugares.any { it.tipo == TipoCuenta.Tarjeta }) {
                item {
                    Recuadro(
                        "En la tarjeta de crédito no hay que poner nada: lo que se compre con ella se anota solo " +
                            "en «${segun("Lo que debo", "Deudas")}».",
                    )
                }
            }
        }
    }
}

@Composable
private fun Paso(
    vm: CuentasViewModel,
    titulo: String,
    ayuda: String,
    alVolver: (() -> Unit)?,
    boton: String,
    debajo: @Composable ColumnScope.() -> Unit = {},
    contenido: LazyListScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(paleta.cabecera)
                .padding(start = 24.dp, top = if (alVolver == null) 30.dp else 12.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (alVolver != null) Volver(alVolver)
            Encabezado(titulo)
            Parrafo(ayuda)
        }
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = contenido,
        )
        Pie {
            if (vm.primera.agregando == null) QueFalta(vm)
            BotonPrincipal(boton, { vm.seguirPrimera() })
            debajo()
        }
    }
}

@Composable
private fun ColumnScope.YaTengoCopia(vm: CuentasViewModel) {
    val elegir = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.restaurarCopia(uri)
    }
    Box(
        Modifier
            .align(Alignment.CenterHorizontally)
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button) { elegir.launch(arrayOf("*/*")) }
            .heightIn(min = 48.dp)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text("Ya la usaba y tengo una copia", fontSize = 16.sp, fontWeight = FontWeight.Medium)
    }
}

/** Un lugar para tocar, con su dibujo y un tilde si está elegido. */
@Composable
private fun Mosaico(nombre: String, tipo: TipoCuenta, elegido: Boolean, modifier: Modifier, alTocar: () -> Unit) {
    val forma = RoundedCornerShape(20.dp)
    Column(
        modifier
            .clip(forma)
            .background(if (elegido) paleta.elegida else paleta.panel)
            .border(if (elegido) 3.dp else 2.dp, if (elegido) paleta.bordeElegida else paleta.borde, forma)
            .toggleable(value = elegido, role = Role.Checkbox) { alTocar() }
            .testTag("lugar-$nombre")
            .heightIn(min = 104.dp)
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Icon(iconoDe(tipo), null, Modifier.size(28.dp))
            if (elegido) {
                Box(Modifier.size(28.dp).clip(CircleShape).background(paleta.boton), contentAlignment = Alignment.Center) {
                    Icon(Iconos.Tilde, null, Modifier.size(18.dp), tint = paleta.sobreBoton)
                }
            }
        }
        Text(nombre, Modifier.padding(top = 14.dp), fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun Agregar(texto: String, tipo: TipoCuenta, f: FormPrimera) {
    Boton(texto, { f.nombreNuevo = ""; f.agregando = tipo }, Modifier.testTag("agregar-${tipo.name}"), icono = Iconos.Mas)
}

/** Un panel que sube desde abajo, sobre las preguntas. */
@Composable
private fun AgregarLugar(vm: CuentasViewModel, tipo: TipoCuenta) {
    val f = vm.primera
    val (titulo, ejemplo) = when (tipo) {
        TipoCuenta.Banco -> "¿Qué banco es?" to "Ej.: Banco Macro"
        TipoCuenta.Tarjeta -> "¿Qué tarjeta es?" to "Ej.: Visa del Galicia"
        else -> "¿Qué billetera es?" to "Ej.: Cuenta DNI"
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f))
            .clickable(interactionSource = null, indication = null, onClickLabel = "Cancelar") { vm.volverPrimera() },
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(paleta.fondo)
                // Tocar el panel no lo cierra.
                .pointerInput(Unit) { detectTapGestures {} }
                .verticalScroll(rememberScrollState())
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Encabezado(titulo, tamano = 25, color = paleta.texto)
            Sugerencias(tipo) { f.nombreNuevo = it; vm.mensaje = null }
            Campo(
                "O escribí el nombre", f.nombreNuevo, { f.nombreNuevo = it }, ejemplo, "lugar-nombre",
                mayusculas = KeyboardCapitalization.Words,
            )
            QueFalta(vm)
            BotonPrincipal("Agregar", { vm.agregarLugar() })
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(role = Role.Button) { vm.volverPrimera() }
                    .heightIn(min = 48.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("Cancelar", fontSize = 17.sp, textAlign = TextAlign.Center)
            }
        }
    }
}

/** Nombres para tocar en vez de escribir. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Sugerencias(tipo: TipoCuenta, alElegir: (String) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (nombre in sugerencias(tipo)) BotonChico(nombre, { alElegir(nombre) }, Modifier.testTag("sugerencia-$nombre"))
    }
}
