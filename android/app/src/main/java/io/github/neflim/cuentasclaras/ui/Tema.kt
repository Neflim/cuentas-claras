package io.github.neflim.cuentasclaras.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.github.neflim.cuentasclaras.R
import io.github.neflim.cuentasclaras.nucleo.Persona

/** Todos los colores de la app. Cada uno que lleva texto encima tiene su par legible. */
@Immutable
data class Paleta(
    val oscura: Boolean,
    val fondo: Color,
    val texto: Color,
    val suave: Color,
    val cabecera: Color,
    val sobreCabecera: Color,
    val elegida: Color,
    val bordeElegida: Color,
    val suaveElegida: Color,
    val panel: Color,
    val borde: Color,
    val campo: Color,
    val boton: Color,
    val sobreBoton: Color,
    val gasto: Color,
    val sobreGasto: Color,
    val iconoGasto: Color,
    val ingreso: Color,
    val sobreIngreso: Color,
    val nota: Color,
    val textoIngreso: Color,
    val alerta: Color,
    val vacio: Color,
    val barra: Color,
    val barraHoy: Color,
    val ella: Color,
    val yo: Color,
    val aviso: Color,
    val sobreAviso: Color,
    val accionAviso: Color,
) {
    fun de(persona: Persona) = if (persona == Persona.Ella) ella else yo
}

/** «Noche fría»: fondo oscuro con menta. */
val Noche = Paleta(
    oscura = true,
    fondo = Color(0xFF0E1B22),
    texto = Color(0xFFEAF4F4),
    suave = Color(0xFF9DB5BB),
    cabecera = Color(0xFF17444B),
    sobreCabecera = Color(0xFFEAF4F4),
    elegida = Color(0xFF1D4F55),
    bordeElegida = Color(0xFF8FE0CF),
    suaveElegida = Color(0xFFC4DAD9),
    panel = Color(0xFF17282F),
    borde = Color(0xFF2A414A),
    campo = Color(0xFF47636D),
    boton = Color(0xFF8FE0CF),
    sobreBoton = Color(0xFF0E1B22),
    gasto = Color(0xFFEAF4F4),
    sobreGasto = Color(0xFF0E1B22),
    iconoGasto = Color(0xFF0A746B),
    ingreso = Color(0xFF8FE0CF),
    sobreIngreso = Color(0xFF0E1B22),
    nota = Color(0xFF1E343C),
    textoIngreso = Color(0xFF8FE0CF),
    alerta = Color(0xFFFF9DB5),
    vacio = Color(0xFF2A414A),
    barra = Color(0xFF7F9FA8),
    barraHoy = Color(0xFF8FE0CF),
    ella = Color(0xFF4A3B66),
    yo = Color(0xFF23496B),
    aviso = Color(0xFFEAF4F4),
    sobreAviso = Color(0xFF0E1B22),
    accionAviso = Color(0xFF0A5F57),
)

/** «Azul hielo»: fondo claro, más fácil de leer al sol. */
val Dia = Paleta(
    oscura = false,
    fondo = Color(0xFFF1F5FB),
    texto = Color(0xFF15233F),
    suave = Color(0xFF4A5A78),
    cabecera = Color(0xFFB7CDF5),
    sobreCabecera = Color(0xFF15233F),
    elegida = Color(0xFFD9E6FC),
    bordeElegida = Color(0xFF15233F),
    suaveElegida = Color(0xFF3C4C6A),
    panel = Color(0xFFFFFFFF),
    borde = Color(0xFFD6DFEE),
    campo = Color(0xFFB2C0D8),
    boton = Color(0xFF15233F),
    sobreBoton = Color(0xFFFFFFFF),
    gasto = Color(0xFF15233F),
    sobreGasto = Color(0xFFFFFFFF),
    iconoGasto = Color(0xFFB7CDF5),
    ingreso = Color(0xFF2A57B0),
    sobreIngreso = Color(0xFFFFFFFF),
    nota = Color(0xFFDFE8F7),
    textoIngreso = Color(0xFF2450A6),
    alerta = Color(0xFFA3274F),
    vacio = Color(0xFFD6DFEE),
    barra = Color(0xFF15233F),
    barraHoy = Color(0xFF5C8BE6),
    ella = Color(0xFFE4D8F3),
    yo = Color(0xFFC9EBE4),
    aviso = Color(0xFF15233F),
    sobreAviso = Color(0xFFFFFFFF),
    accionAviso = Color(0xFFB7CDF5),
)

private val LocalPaleta = staticCompositionLocalOf { Noche }

/** La paleta que está en uso. */
val paleta: Paleta
    @Composable
    @ReadOnlyComposable
    get() = LocalPaleta.current

enum class Apariencia(val etiqueta: String) {
    Celular("Como el celular"),
    Clara("Clara"),
    Oscura("Oscura"),
}

@Composable
fun Apariencia.esOscura(): Boolean = when (this) {
    Apariencia.Celular -> isSystemInDarkTheme()
    Apariencia.Clara -> false
    Apariencia.Oscura -> true
}

val Rubik = FontFamily(
    Font(R.font.rubik_regular, FontWeight.Normal),
    Font(R.font.rubik_media, FontWeight.Medium),
    Font(R.font.rubik_seminegra, FontWeight.SemiBold),
    Font(R.font.rubik_negra, FontWeight.Bold),
)

private fun TextStyle.rubik() = copy(fontFamily = Rubik, letterSpacing = 0.sp)

private val Letra = Typography().run {
    copy(
        displayLarge = displayLarge.rubik(),
        displayMedium = displayMedium.rubik(),
        displaySmall = displaySmall.rubik(),
        headlineLarge = headlineLarge.rubik(),
        headlineMedium = headlineMedium.rubik(),
        headlineSmall = headlineSmall.rubik(),
        titleLarge = titleLarge.rubik(),
        titleMedium = titleMedium.rubik(),
        titleSmall = titleSmall.rubik(),
        bodyLarge = bodyLarge.rubik(),
        bodyMedium = bodyMedium.rubik(),
        bodySmall = bodySmall.rubik(),
        labelLarge = labelLarge.rubik(),
        labelMedium = labelMedium.rubik(),
        labelSmall = labelSmall.rubik(),
    )
}

@Composable
fun Tema(oscuro: Boolean, contenido: @Composable () -> Unit) {
    val p = if (oscuro) Noche else Dia
    val base = if (oscuro) darkColorScheme() else lightColorScheme()
    CompositionLocalProvider(LocalPaleta provides p) {
        // Los colores de Material solo se ven en los diálogos y los calendarios.
        MaterialTheme(
            colorScheme = base.copy(
                primary = p.boton,
                onPrimary = p.sobreBoton,
                primaryContainer = p.elegida,
                onPrimaryContainer = p.texto,
                secondaryContainer = p.elegida,
                onSecondaryContainer = p.texto,
                tertiaryContainer = p.elegida,
                onTertiaryContainer = p.texto,
                background = p.fondo,
                onBackground = p.texto,
                surface = p.panel,
                onSurface = p.texto,
                onSurfaceVariant = p.suave,
                surfaceContainerHigh = p.panel,
                surfaceContainerHighest = p.nota,
                outline = p.campo,
                error = p.alerta,
            ),
            typography = Letra,
            content = contenido,
        )
    }
}
