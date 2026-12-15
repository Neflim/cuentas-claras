package io.github.neflim.cuentasclaras.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

// Trazos de Lucide (licencia ISC), los mismos íconos que la versión de PC.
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
    val Barras = icono("barras", "M3 3v16a2 2 0 0 0 2 2h16", "M18 17V9", "M13 17V5", "M8 17v-3")
    val Billetera = icono(
        "billetera",
        "M19 7V4a1 1 0 0 0-1-1H5a2 2 0 0 0 0 4h15a1 1 0 0 1 1 1v4h-3a2 2 0 0 0 0 4h3a1 1 0 0 0 1-1v-2a1 1 0 0 0-1-1",
        "M3 5v14a2 2 0 0 0 2 2h15a1 1 0 0 0 1-1v-4",
    )
    val Calendario = icono(
        "calendario",
        "M8 2v4", "M16 2v4",
        "M5 4h14a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2z",
        "M3 10h18", "M8 14h.01", "M12 14h.01",
    )
    val Ajustes = icono(
        "ajustes",
        "M21 4H14", "M10 4H3", "M21 12H12", "M8 12H3", "M21 20H16", "M12 20H3",
        "M14 2v4", "M8 10v4", "M16 18v4",
    )
    val Carrito = icono(
        "carrito",
        "M7 21a1 1 0 1 0 2 0a1 1 0 1 0-2 0", "M18 21a1 1 0 1 0 2 0a1 1 0 1 0-2 0",
        "M2.05 2.05h2l2.66 12.42a2 2 0 0 0 2 1.58h9.78a2 2 0 0 0 1.95-1.57l1.65-7.43H5.12",
    )
    val Lugar = icono(
        "lugar",
        "M20 10c0 5-5.539 10.193-7.399 11.799a1 1 0 0 1-1.202 0C9.539 20.193 4 15 4 10a8 8 0 0 1 16 0",
        "M9 10a3 3 0 1 0 6 0a3 3 0 1 0-6 0",
    )
    val Lapiz = icono(
        "lapiz",
        "M21.174 6.812a1 1 0 0 0-3.986-3.987L3.842 16.174a2 2 0 0 0-.5.83l-1.321 4.352a.5.5 0 0 0 .623.622l4.353-1.32a2 2 0 0 0 .83-.497z",
        "m15 5 4 4",
    )
    val Tacho = icono(
        "tacho",
        "M3 6h18", "M19 6v14c0 1-1 2-2 2H7c-1 0-2-1-2-2V6", "M8 6V4c0-1 1-2 2-2h4c1 0 2 1 2 2v2",
    )
    val Anterior = icono("anterior", "m15 18-6-6 6-6")
    val Siguiente = icono("siguiente", "m9 18 6-6-6-6")
}
