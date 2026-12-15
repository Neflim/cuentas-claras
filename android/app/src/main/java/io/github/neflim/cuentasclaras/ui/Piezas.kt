package io.github.neflim.cuentasclaras.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.neflim.cuentasclaras.nucleo.formatear
import io.github.neflim.cuentasclaras.nucleo.parsearMonto
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

@Composable
fun Tarjeta(modifier: Modifier = Modifier, contenido: @Composable ColumnScope.() -> Unit) {
    val forma = RoundedCornerShape(16.dp)
    Column(
        modifier
            .fillMaxWidth()
            .clip(forma)
            .background(Panel)
            .border(1.dp, Color(0xFF222222), forma)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = contenido,
    )
}

@Composable
fun Titulo(texto: String, modifier: Modifier = Modifier, color: Color = Texto) {
    Text(texto, modifier, color = color, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
fun Nota(texto: String, modifier: Modifier = Modifier, color: Color = Gris, centrada: Boolean = false) {
    Text(
        texto,
        modifier,
        color = color,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        textAlign = if (centrada) TextAlign.Center else null,
    )
}

@Composable
fun Punto(color: Color) {
    Box(Modifier.size(8.dp).clip(CircleShape).background(color))
}

/** Píldora con un puntito de color: `● Ella $40.000`. */
@Composable
fun Chip(color: Color, texto: String, colorTexto: Color = Texto) {
    Row(
        Modifier
            .clip(CircleShape)
            .background(Color(0xFF141414))
            .border(1.dp, Borde, CircleShape)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Punto(color)
        Text(texto, color = colorTexto, fontSize = 12.sp)
    }
}

@Composable
fun Campo(
    valor: String,
    alCambiar: (String) -> Unit,
    ayuda: String,
    etiqueta: String,
    modifier: Modifier = Modifier,
    numerico: Boolean = false,
    mayusculas: KeyboardCapitalization = KeyboardCapitalization.Sentences,
    alTerminar: (() -> Unit)? = null,
    icono: ImageVector? = null,
    destacado: Boolean = false,
    alInicio: (@Composable () -> Unit)? = null,
    alFinal: (@Composable () -> Unit)? = null,
) {
    val foco = LocalFocusManager.current
    val forma = RoundedCornerShape(12.dp)
    BasicTextField(
        value = valor,
        onValueChange = alCambiar,
        modifier = modifier.testTag(etiqueta),
        singleLine = true,
        textStyle = TextStyle(color = Texto, fontSize = 16.sp),
        cursorBrush = SolidColor(Texto),
        keyboardOptions = KeyboardOptions(
            capitalization = if (numerico) KeyboardCapitalization.None else mayusculas,
            keyboardType = if (numerico) KeyboardType.Decimal else KeyboardType.Text,
            imeAction = if (alTerminar != null) ImeAction.Done else ImeAction.Next,
        ),
        keyboardActions = KeyboardActions(
            onDone = {
                foco.clearFocus()
                alTerminar?.invoke()
            },
        ),
        decorationBox = { interior ->
            Row(
                Modifier
                    .clip(forma)
                    .background(Color(0xFF090909))
                    .border(1.dp, if (destacado) Color(0xFFB8B8B8) else Color(0xFF2C2C2C), forma)
                    .padding(horizontal = 12.dp, vertical = if (destacado) 13.dp else 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (icono != null) Icon(icono, null, Modifier.size(17.dp), tint = Gris)
                alInicio?.invoke()
                Box(Modifier.weight(1f)) {
                    if (valor.isEmpty()) Text(ayuda, color = Color(0xFF666666), fontSize = 16.sp, maxLines = 1)
                    interior()
                }
                alFinal?.invoke()
            }
        },
    )
}

/**
 * Campo de plata: con «$» adelante para que quede claro qué se escribe, y un
 * botón «000» que agrega tres ceros (10 → 10000), porque casi todo se paga en miles.
 */
@Composable
fun CampoMonto(
    valor: String,
    alCambiar: (String) -> Unit,
    etiqueta: String,
    modifier: Modifier = Modifier,
    ayuda: String = "0",
    alTerminar: (() -> Unit)? = null,
) {
    // Solo con cifras sueltas: «10,5» + 000 no tendría sentido.
    val sePuede = valor.isNotBlank() && valor.trim().all { it in '0'..'9' }
    Campo(
        valor, alCambiar, ayuda, etiqueta, modifier, numerico = true, alTerminar = alTerminar,
        alInicio = { Text("$", color = Gris, fontSize = 16.sp) },
    ) {
        Text(
            "000",
            Modifier
                .testTag("$etiqueta-000")
                .clip(RoundedCornerShape(8.dp))
                .background(if (sePuede) Color(0xFF2E2E2E) else Color(0xFF161616))
                .focusProperties { canFocus = false }
                .clickable(enabled = sePuede) { alCambiar(valor.trim() + "000") }
                .padding(horizontal = 9.dp, vertical = 4.dp),
            color = if (sePuede) Texto else Color(0xFF555555),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/** Una opción de [Opciones]: el valor, lo que se lee y, si tiene, su color. */
data class Opcion<T>(val valor: T, val nombre: String, val color: Color? = null)

/**
 * Pastillas para elegir una opción. A diferencia de [Selector], bajan de
 * renglón si no entran: sirve para listas que crecen, como las cuentas.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> Opciones(
    opciones: List<Opcion<T>>,
    elegida: T,
    etiqueta: String,
    alElegir: (T) -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        for (o in opciones) {
            val activa = o.valor == elegida
            Row(
                Modifier
                    .clip(CircleShape)
                    .background(if (activa) Blanco else Color(0xFF191919))
                    .border(1.dp, if (activa) Blanco else Borde, CircleShape)
                    .clickable { alElegir(o.valor) }
                    .testTag("$etiqueta-${o.nombre}")
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (o.color != null) Punto(o.color)
                Text(o.nombre, color = if (activa) Negro else Color(0xFFCFCFCF), fontSize = 13.sp, maxLines = 1)
            }
        }
    }
}

/** Vista previa de un monto a medio escribir: `10 mil` → `= $10.000`. */
@Composable
fun VistaPrevia(texto: String, modifier: Modifier = Modifier) {
    if (texto.isBlank()) return
    val centavos = runCatching { parsearMonto(texto) }.getOrNull()
    if (centavos != null) {
        Nota("= ${formatear(centavos)}", modifier)
    } else {
        Nota("monto no válido", modifier, color = Rojo)
    }
}

@Composable
fun BotonPrincipal(texto: String, alTocar: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Blanco)
            .clickable(onClick = alTocar)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(texto, color = Negro, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun Boton(texto: String, alTocar: () -> Unit, modifier: Modifier = Modifier, color: Color = Texto) {
    val forma = RoundedCornerShape(12.dp)
    Box(
        modifier
            .clip(forma)
            .background(Color(0xFF191919))
            .border(1.dp, Color(0xFF2C2C2C), forma)
            .clickable(onClick = alTocar)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(texto, color = color, fontSize = 13.sp)
    }
}

@Composable
fun BotonIcono(icono: ImageVector, descripcion: String, alTocar: () -> Unit) {
    Box(
        Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).clickable(onClick = alTocar),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icono, descripcion, Modifier.size(17.dp), tint = Color(0xFF9A9A9A))
    }
}

@Composable
fun BotonBorrar(confirmando: Boolean, alPedir: () -> Unit, alConfirmar: () -> Unit) {
    if (confirmando) {
        Boton("¿Borrar?", alConfirmar, color = Rojo)
    } else {
        BotonIcono(Iconos.Tacho, "Borrar", alPedir)
    }
}

/** Selector `[ A | B | C ]`. */
@Composable
fun <T> Selector(opciones: List<Pair<T, String>>, elegida: T, alElegir: (T) -> Unit) {
    val forma = RoundedCornerShape(14.dp)
    Row(Modifier.clip(forma).background(Color(0xFF191919)).border(1.dp, Borde, forma)) {
        for ((valor, nombre) in opciones) {
            val activa = valor == elegida
            Text(
                nombre,
                Modifier
                    .clip(forma)
                    .background(if (activa) Blanco else Color.Transparent)
                    .clickable { alElegir(valor) }
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                color = if (activa) Negro else Color(0xFFB8B8B8),
                fontSize = 13.sp,
                maxLines = 1,
            )
        }
    }
}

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
