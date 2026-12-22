package io.github.neflim.cuentasclaras.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import io.github.neflim.cuentasclaras.nucleo.TipoCuenta

// Trazos propios y de Lucide (licencia ISC), el juego de íconos de la versión de PC.
private fun icono(nombre: String, vararg trazos: String): ImageVector {
    val vector = ImageVector.Builder(nombre, 24.dp, 24.dp, 24f, 24f)
    for (trazo in trazos) {
        vector.addPath(
            pathData = PathParser().parsePathString(trazo).toNodes(),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
    }
    return vector.build()
}

object Iconos {
    val Mas = icono("mas", "M5 12h14", "M12 5v14")
    val Calendario = icono(
        "calendario",
        "M8 2v4", "M16 2v4",
        "M5 4h14a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2z",
        "M3 10h18", "M8 14h.01", "M12 14h.01",
    )
    val Casa = icono(
        "casa",
        "M4 11l8-7 8 7v8.5a1.5 1.5 0 0 1-1.5 1.5h-13A1.5 1.5 0 0 1 4 19.5z",
        "M10 21v-6h4v6",
    )
    val Menu = icono("menu", "M4 7h16", "M4 12h16", "M4 17h16")
    val Columnas = icono("columnas", "M5 20v-7", "M12 20V5", "M19 20V10")
    val Sale = icono("sale", "M7 17L17 7", "M8 7h9v9")
    val Entra = icono("entra", "M12 4v12", "M6 11l6 6 6-6", "M5 21h14")
    val Cambia = icono("cambia", "M4 8h15", "M15 4l4 4-4 4", "M20 16H5", "M9 12l-4 4 4 4")
    val Tilde = icono("tilde", "M5 12.5l4.5 4.5L19 7.5")
    val BorrarCifra = icono("borrar-cifra", "M9 5h11a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1H9l-6-7z", "M12 9.5l5 5", "M17 9.5l-5 5")
    val Efectivo = icono(
        "efectivo",
        "M3 6h18v12H3z", "M12 9.5a2.5 2.5 0 1 0 0 5 2.5 2.5 0 0 0 0-5", "M6.5 12h.01", "M17.5 12h.01",
    )
    val Celular = icono(
        "celular",
        "M8 2.5h8a1.5 1.5 0 0 1 1.5 1.5v16a1.5 1.5 0 0 1-1.5 1.5H8A1.5 1.5 0 0 1 6.5 20V4A1.5 1.5 0 0 1 8 2.5z",
        "M11 18.5h2",
    )
    val Banco = icono("banco", "M3 21h18", "M4 10h16", "M12 3l8 7H4z", "M6 10v8", "M10 10v8", "M14 10v8", "M18 10v8")
    val Tarjeta = icono(
        "tarjeta",
        "M4.5 5h15A1.5 1.5 0 0 1 21 6.5v11a1.5 1.5 0 0 1-1.5 1.5h-15A1.5 1.5 0 0 1 3 17.5v-11A1.5 1.5 0 0 1 4.5 5z",
        "M3 10h18", "M7 15h3",
    )
    val Anterior = icono("anterior", "m15 18-6-6 6-6")
    val Siguiente = icono("siguiente", "m9 18 6-6-6-6")
}

/** El dibujo de cada tipo de cuenta. */
fun iconoDe(tipo: TipoCuenta): ImageVector = when (tipo) {
    TipoCuenta.Efectivo -> Iconos.Efectivo
    TipoCuenta.Banco -> Iconos.Banco
    TipoCuenta.Billetera -> Iconos.Celular
    TipoCuenta.Tarjeta -> Iconos.Tarjeta
}
