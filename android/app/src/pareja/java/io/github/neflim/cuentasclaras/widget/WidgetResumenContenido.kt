package io.github.neflim.cuentasclaras.widget

import android.graphics.Color
import android.widget.RemoteViews
import io.github.neflim.cuentasclaras.R
import io.github.neflim.cuentasclaras.nucleo.Libro
import io.github.neflim.cuentasclaras.nucleo.Persona
import io.github.neflim.cuentasclaras.nucleo.formatear

internal fun llenarSaldosResumen(vista: RemoteViews, libro: Libro, saldos: Map<Long, Long>) {
    fun saldo(persona: Persona, nombre: Int, monto: Int) {
        val cuentas = libro.cuentasConSaldo.filter { it.dueno == persona && libro.tienePlataCargada(it.id) }
        val cargada = cuentas.isNotEmpty()
        val valor = cuentas.sumOf { saldos[it.id] ?: 0L }
        vista.setTextViewText(nombre, libro.nombre(persona))
        vista.setTextViewText(monto, if (cargada) formatear(valor) else "—")
        vista.setTextColor(monto, Color.parseColor(if (cargada && valor < 0) "#FF9DB5" else "#EAF4F4"))
    }
    saldo(Persona.Ella, R.id.nombre_ella, R.id.saldo_ella)
    saldo(Persona.Yo, R.id.nombre_yo, R.id.saldo_yo)
}
