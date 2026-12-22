package io.github.neflim.cuentasclaras.widget

import android.graphics.Color
import android.widget.RemoteViews
import io.github.neflim.cuentasclaras.R
import io.github.neflim.cuentasclaras.nucleo.Libro
import io.github.neflim.cuentasclaras.nucleo.formatear

internal fun llenarSaldosResumen(vista: RemoteViews, libro: Libro, saldos: Map<Long, Long>) {
    val cargadas = libro.cuentasConSaldo.filter { libro.tienePlataCargada(it.id) }
    if (cargadas.isEmpty()) {
        vista.setTextViewText(R.id.total, "Tenés —")
        vista.setTextViewText(R.id.cuentas, "Cargá tu plata en la app")
    } else {
        val total = cargadas.sumOf { saldos[it.id] ?: 0L }
        vista.setTextViewText(R.id.total, "Tenés ${formatear(total)}")
        vista.setTextColor(R.id.total, Color.parseColor(if (total < 0) "#FF9DB5" else "#EAF4F4"))
        vista.setTextViewText(
            R.id.cuentas,
            cargadas.joinToString(" · ") { "${it.nombre} ${formatear(saldos[it.id] ?: 0L)}" },
        )
    }
}
