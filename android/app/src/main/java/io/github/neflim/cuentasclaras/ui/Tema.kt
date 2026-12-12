package io.github.neflim.cuentasclaras.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import io.github.neflim.cuentasclaras.nucleo.Cuenta
import io.github.neflim.cuentasclaras.nucleo.Libro
import io.github.neflim.cuentasclaras.nucleo.TipoCuenta

// Fondo negro y un color por tipo de cuenta.
val Fondo = Color(0xFF000000)
val Panel = Color(0xFF111111)
val Borde = Color(0xFF262626)
val Texto = Color(0xFFEDEDED)
val Gris = Color(0xFF8A8A8A)
val Celeste = Color(0xFF4CB8FF)
val Rosa = Color(0xFFF472B6)
val Ambar = Color(0xFFF5B942)
val Violeta = Color(0xFFB084F5)
val Rojo = Color(0xFFFF8C97)
val Verde = Color(0xFF6EE7A8)
val Blanco = Color(0xFFF2F2F2)
val Negro = Color(0xFF0A0A0A)

fun colorDe(tipo: TipoCuenta) = when (tipo) {
    TipoCuenta.Efectivo -> Verde
    TipoCuenta.Banco -> Celeste
    TipoCuenta.Billetera -> Violeta
    TipoCuenta.Tarjeta -> Rosa
}

fun colorDe(cuenta: Cuenta) = colorDe(cuenta.tipo)

/** Las cuentas que tienen saldo, para elegir de dónde sale o adónde entra la plata. */
fun Libro.opcionesConSaldo(): List<Opcion<Long>> = cuentasConSaldo.map { Opcion(it.id, it.nombre, colorDe(it)) }

@Composable
fun Tema(contenido: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Blanco,
            onPrimary = Negro,
            primaryContainer = Color(0xFF2E2E2E),
            onPrimaryContainer = Texto,
            secondaryContainer = Color(0xFF2E2E2E),
            onSecondaryContainer = Texto,
            tertiaryContainer = Color(0xFF2E2E2E),
            onTertiaryContainer = Texto,
            background = Fondo,
            onBackground = Texto,
            surface = Panel,
            onSurface = Texto,
            onSurfaceVariant = Gris,
            surfaceContainerHigh = Color(0xFF161616),
            surfaceContainerHighest = Color(0xFF222222),
            outline = Color(0xFF3A3A3A),
            error = Rojo,
        ),
        content = contenido,
    )
}
