package io.github.neflim.cuentasclaras.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.neflim.cuentasclaras.CuentasViewModel
import io.github.neflim.cuentasclaras.Variante
import io.github.neflim.cuentasclaras.nucleo.Persona
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

// Las piezas con las que se arman todas las pantallas. Reglas: nada de menos de
// 14 sp, todo lo que se toca mide 48 dp o más, y ningún ícono va sin su texto.

/** El texto para una persona o para dos, según la versión. */
fun segun(uno: String, dos: String) = if (Variante.ES_PAREJA) dos else uno

// ---- Textos ----

/** El título grande de una pantalla. */
@Composable
fun Encabezado(texto: String, modifier: Modifier = Modifier, tamano: Int = 30, color: Color = Color.Unspecified) {
    Text(
        texto,
        modifier.semantics { heading() },
        color = color,
        fontSize = tamano.sp,
        lineHeight = (tamano * 1.15f).sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.4).sp,
    )
}

/** El título de una parte de la pantalla. */
@Composable
fun Titulo(texto: String, modifier: Modifier = Modifier) {
    Text(texto, modifier.semantics { heading() }, fontSize = 19.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
fun Parrafo(texto: String, modifier: Modifier = Modifier, color: Color = Color.Unspecified, centrado: Boolean = false) {
    Text(
        texto,
        modifier,
        color = color,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        textAlign = if (centrado) TextAlign.Center else null,
    )
}

/** Una aclaración, en el color suave. */
@Composable
fun Nota(texto: String, modifier: Modifier = Modifier, color: Color = paleta.suave) {
    Text(texto, modifier, color = color, fontSize = 15.sp, lineHeight = 20.sp)
}

/** Una aclaración importante, en su propio recuadro. */
@Composable
fun Recuadro(texto: String) {
    Text(
        texto,
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(paleta.nota)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        fontSize = 16.sp,
        lineHeight = 22.sp,
    )
}

/** El nombre de una persona sobre su color. */
@Composable
fun EtiquetaPersona(persona: Persona, nombre: String) {
    Text(
        nombre,
        Modifier
            .clip(CircleShape)
            .background(paleta.de(persona))
            .padding(horizontal = 12.dp, vertical = 4.dp),
        fontSize = 16.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

// ---- Estructura ----

/** Una pantalla de adentro: lo que se desplaza, y abajo el botón que siempre se ve. */
@Composable
fun Hoja(pie: @Composable ColumnScope.() -> Unit, contenido: LazyListScope.() -> Unit) {
    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = 24.dp, top = 6.dp, end = 24.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp),
            content = contenido,
        )
        Pie(pie)
    }
}

@Composable
fun Pie(contenido: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(start = 20.dp, top = 10.dp, end = 20.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = contenido,
    )
}

/** Un título con lo suyo abajo. */
@Composable
fun Seccion(titulo: String, contenido: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Titulo(titulo)
        contenido()
    }
}

@Composable
fun Panel(modifier: Modifier = Modifier, espacio: Dp = 0.dp, contenido: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(paleta.panel)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(espacio),
        content = contenido,
    )
}

/** Lo que impide seguir, justo arriba del botón. */
@Composable
fun QueFalta(vm: CuentasViewModel) {
    val m = vm.mensaje ?: return
    if (m.error) Parrafo(m.texto, Modifier.testTag("aviso"), color = paleta.alerta)
}

// ---- Botones ----

@Composable
fun Volver(alTocar: () -> Unit, texto: String = "Volver") {
    Row(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = alTocar)
            .testTag("volver")
            .heightIn(min = 48.dp)
            .padding(end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(Iconos.Anterior, null, Modifier.size(24.dp))
        Text(texto, fontSize = 17.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun BotonPrincipal(texto: String, alTocar: () -> Unit, modifier: Modifier = Modifier, activo: Boolean = true) {
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(if (activo) paleta.boton else paleta.vacio)
            .clickable(enabled = activo, role = Role.Button, onClick = alTocar)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            texto,
            color = if (activo) paleta.sobreBoton else paleta.texto,
            fontSize = 19.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun Boton(
    texto: String,
    alTocar: () -> Unit,
    modifier: Modifier = Modifier,
    icono: ImageVector? = null,
    color: Color = paleta.texto,
    borde: Color = paleta.campo,
) {
    val forma = RoundedCornerShape(18.dp)
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .clip(forma)
            .border(2.dp, borde, forma)
            .clickable(role = Role.Button, onClick = alTocar)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp, if (icono == null) Alignment.CenterHorizontally else Alignment.Start),
    ) {
        if (icono != null) Icon(icono, null, Modifier.size(24.dp), tint = color)
        Text(texto, color = color, fontSize = 17.sp, fontWeight = FontWeight.Medium)
    }
}

/** Un botón chico y redondeado, para acciones al lado de un título o sugerencias. */
@Composable
fun BotonChico(texto: String, alTocar: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(CircleShape)
            .background(paleta.nota)
            .clickable(role = Role.Button, onClick = alTocar)
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(texto, fontSize = 16.sp, fontWeight = FontWeight.Medium)
    }
}

/** Borrar pide un segundo toque. */
@Composable
fun BotonBorrar(texto: String, confirmando: Boolean, alPedir: () -> Unit, alConfirmar: () -> Unit) {
    val color = paleta.alerta
    Boton(
        if (confirmando) "Tocá otra vez para borrar" else texto,
        if (confirmando) alConfirmar else alPedir,
        Modifier.testTag("borrar"),
        color = color,
        borde = color,
    )
}

@Composable
fun BotonIcono(icono: ImageVector, descripcion: String, alTocar: () -> Unit) {
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = alTocar)
            .semantics { contentDescription = descripcion },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icono, null, Modifier.size(24.dp))
    }
}

// ---- Campos ----

@Composable
fun Campo(
    titulo: String,
    valor: String,
    alCambiar: (String) -> Unit,
    ejemplo: String,
    etiqueta: String,
    modifier: Modifier = Modifier,
    numerico: Boolean = false,
    mayusculas: KeyboardCapitalization = KeyboardCapitalization.Sentences,
    alInicio: (@Composable () -> Unit)? = null,
    grande: Boolean = false,
) {
    val foco = LocalFocusManager.current
    val forma = RoundedCornerShape(16.dp)
    val estilo = TextStyle(
        color = paleta.texto,
        fontSize = if (grande) 22.sp else 18.sp,
        fontWeight = if (grande) FontWeight.SemiBold else FontWeight.Normal,
        fontFamily = Rubik,
    )
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Titulo(titulo)
        BasicTextField(
            value = valor,
            onValueChange = alCambiar,
            modifier = Modifier.fillMaxWidth().testTag(etiqueta).semantics { contentDescription = titulo },
            singleLine = true,
            textStyle = estilo,
            cursorBrush = SolidColor(paleta.texto),
            keyboardOptions = KeyboardOptions(
                capitalization = if (numerico) KeyboardCapitalization.None else mayusculas,
                keyboardType = if (numerico) KeyboardType.Decimal else KeyboardType.Text,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { foco.clearFocus() }),
            decorationBox = { interior ->
                Row(
                    Modifier
                        .clip(forma)
                        .background(paleta.panel)
                        .border(2.dp, paleta.campo, forma)
                        .heightIn(min = 58.dp)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    alInicio?.invoke()
                    Box(Modifier.weight(1f)) {
                        if (valor.isEmpty()) Text(ejemplo, style = estilo, color = paleta.suave, maxLines = 1)
                        interior()
                    }
                }
            },
        )
    }
}

/** Un campo de plata, con «$» adelante. Acepta todo lo que entiende parsearMonto. */
@Composable
fun CampoMonto(titulo: String, valor: String, alCambiar: (String) -> Unit, etiqueta: String, modifier: Modifier = Modifier) {
    Campo(
        titulo, valor, alCambiar, "0", etiqueta, modifier,
        numerico = true,
        grande = true,
        alInicio = { Text("$", fontSize = 22.sp, fontWeight = FontWeight.SemiBold) },
    )
}

// ---- Elegir ----

/** Algo para elegir: el valor, lo que se lee, y una aclaración si hace falta. */
data class Opcion<T>(val valor: T, val nombre: String, val detalle: String? = null, val icono: ImageVector? = null)

@Composable
fun <T> BotonOpcion(
    opcion: Opcion<T>,
    activa: Boolean,
    etiqueta: String,
    alElegir: (T) -> Unit,
    modifier: Modifier = Modifier,
    alto: Dp = 52.dp,
) {
    val forma = RoundedCornerShape(16.dp)
    val centrada = opcion.detalle == null && opcion.icono == null
    Row(
        modifier
            .clip(forma)
            .background(if (activa) paleta.elegida else paleta.panel)
            .border(if (activa) 3.dp else 2.dp, if (activa) paleta.bordeElegida else paleta.borde, forma)
            .selectable(selected = activa, role = Role.RadioButton) { alElegir(opcion.valor) }
            .testTag("$etiqueta-${opcion.nombre}")
            .heightIn(min = alto)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp, if (centrada) Alignment.CenterHorizontally else Alignment.Start),
    ) {
        if (opcion.icono != null) Icon(opcion.icono, null, Modifier.size(28.dp))
        Column(horizontalAlignment = if (centrada) Alignment.CenterHorizontally else Alignment.Start) {
            Text(
                opcion.nombre,
                fontSize = 17.sp,
                lineHeight = 21.sp,
                fontWeight = if (opcion.detalle != null) FontWeight.SemiBold else FontWeight.Medium,
                textAlign = if (centrada) TextAlign.Center else null,
            )
            if (opcion.detalle != null) {
                Nota(opcion.detalle, color = if (activa) paleta.suaveElegida else paleta.suave)
            }
        }
    }
}

/** Las opciones en columnas parejas. */
@Composable
fun <T> Opciones(
    opciones: List<Opcion<T>>,
    elegida: T,
    etiqueta: String,
    columnas: Int = 2,
    alto: Dp = 52.dp,
    alElegir: (T) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (fila in opciones.chunked(columnas)) {
            // Con letra grande unos nombres ocupan más renglones: igual quedan todos del mismo alto.
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (o in fila) {
                    BotonOpcion(o, o.valor == elegida, etiqueta, alElegir, Modifier.weight(1f).fillMaxHeight(), alto)
                }
                repeat(columnas - fila.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

/** «Hoy», «Ayer» u otro día del calendario. `null` es hoy. */
@Composable
fun ElegirDia(fecha: LocalDate?, hoy: LocalDate, etiqueta: String, textoOtro: (LocalDate) -> String, alElegir: (LocalDate?) -> Unit, alAbrir: () -> Unit) {
    val dia = fecha ?: hoy
    val otro = dia != hoy && dia != hoy.minusDays(1)
    val opciones = listOf(
        Opcion(0, "Hoy"),
        Opcion(1, "Ayer"),
        Opcion(2, if (otro) textoOtro(dia) else "Otro día"),
    )
    Opciones(opciones, if (otro) 2 else if (dia == hoy) 0 else 1, etiqueta, columnas = 3) {
        when (it) {
            0 -> alElegir(null)
            1 -> alElegir(hoy.minusDays(1))
            else -> alAbrir()
        }
    }
}

// ---- Calendario y reloj ----

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ElegirFecha(
    inicial: LocalDate,
    alElegir: (LocalDate?) -> Unit,
    alCerrar: () -> Unit,
    textoQuitar: String,
) {
    val estado = rememberDatePickerState(
        initialSelectedDateMillis = inicial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
    )
    DatePickerDialog(
        onDismissRequest = alCerrar,
        confirmButton = {
            TextButton(onClick = {
                estado.selectedDateMillis?.let {
                    alElegir(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                }
                alCerrar()
            }) { Text("Aceptar") }
        },
        dismissButton = {
            TextButton(onClick = {
                alElegir(null)
                alCerrar()
            }) { Text(textoQuitar) }
        },
    ) {
        DatePicker(state = estado)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ElegirHora(inicial: LocalTime, alElegir: (LocalTime?) -> Unit, alCerrar: () -> Unit) {
    val estado = rememberTimePickerState(inicial.hour, inicial.minute, true)
    AlertDialog(
        onDismissRequest = alCerrar,
        confirmButton = {
            TextButton(onClick = {
                alElegir(LocalTime.of(estado.hour, estado.minute))
                alCerrar()
            }) { Text("Aceptar") }
        },
        dismissButton = {
            TextButton(onClick = {
                alElegir(null)
                alCerrar()
            }) { Text("Ahora") }
        },
        text = { TimePicker(state = estado) },
    )
}
