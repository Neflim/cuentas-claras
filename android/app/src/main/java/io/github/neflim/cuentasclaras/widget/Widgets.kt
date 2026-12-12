package io.github.neflim.cuentasclaras.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.widget.RemoteViews
import io.github.neflim.cuentasclaras.MainActivity
import io.github.neflim.cuentasclaras.R
import io.github.neflim.cuentasclaras.nucleo.Almacen
import io.github.neflim.cuentasclaras.nucleo.Libro
import io.github.neflim.cuentasclaras.nucleo.Urgencia
import io.github.neflim.cuentasclaras.nucleo.formatear
import io.github.neflim.cuentasclaras.nucleo.semana
import io.github.neflim.cuentasclaras.nucleo.vencimiento
import java.time.LocalDate

// Widgets de la pantalla de inicio. Android no permite escribir adentro de un
// widget: muestran los números y el botón abre la app lista para anotar.

private fun abrir(context: Context, pantalla: String): PendingIntent {
    val intent = Intent(context, MainActivity::class.java)
        .setAction("abrir.$pantalla")
        .putExtra(MainActivity.EXTRA_PANTALLA, pantalla)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    return PendingIntent.getActivity(
        context,
        0,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

private fun vistaResumen(context: Context): RemoteViews {
    val vista = RemoteViews(context.packageName, R.layout.widget_resumen)
    vista.setOnClickPendingIntent(R.id.raiz, abrir(context, "inicio"))
    vista.setOnClickPendingIntent(R.id.anotar, abrir(context, "anotar"))

    val libro: Libro = try {
        Almacen(context.filesDir).cargar()
    } catch (e: Exception) {
        vista.setTextViewText(R.id.gastos, "Abrí la app: no se pudieron leer los datos")
        return vista
    }

    val cargadas = libro.cuentasConSaldo.filter { libro.tienePlataCargada(it.id) }
    if (cargadas.isEmpty()) {
        vista.setTextViewText(R.id.total, "Tenés —")
        vista.setTextViewText(R.id.cuentas, "Cargá tu plata en la app")
    } else {
        vista.setTextViewText(R.id.total, "Tenés ${formatear(libro.total)}")
        vista.setTextColor(R.id.total, Color.parseColor(if (libro.total < 0) "#FF8C97" else "#EDEDED"))
        vista.setTextViewText(
            R.id.cuentas,
            cargadas.joinToString(" · ") { "${it.nombre} ${formatear(libro.saldo(it.id))}" },
        )
    }

    val hoy = LocalDate.now()
    val (lunes, domingo) = semana(hoy)
    vista.setTextViewText(
        R.id.gastos,
        "Hoy ${formatear(libro.resumen(hoy, hoy).total)} · Semana ${formatear(libro.resumen(lunes, domingo).total)}",
    )

    var texto = "Sin deudas"
    var color = "#8A8A8A"
    if (libro.deudaTotal > 0) {
        texto = "Debés ${formatear(libro.deudaTotal)}"
        color = "#F5B942"
        val proxima = libro.deudasPendientes().firstOrNull()?.proximoVence
        if (proxima != null) {
            val (cuando, urgencia) = vencimiento(proxima, hoy)
            texto += " · $cuando"
            if (urgencia == Urgencia.Vencida) color = "#FF8C97"
        }
    }
    vista.setTextViewText(R.id.deuda, texto)
    vista.setTextColor(R.id.deuda, Color.parseColor(color))
    return vista
}

/** Se llama después de cada cambio en los datos. */
fun actualizarWidgets(context: Context) {
    val manager = AppWidgetManager.getInstance(context)
    val ids = manager.getAppWidgetIds(ComponentName(context, WidgetResumen::class.java))
    if (ids.isNotEmpty()) manager.updateAppWidget(ids, vistaResumen(context))
}

class WidgetResumen : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetManager.updateAppWidget(appWidgetIds, vistaResumen(context))
    }
}

class WidgetAnotar : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val vista = RemoteViews(context.packageName, R.layout.widget_anotar)
        vista.setOnClickPendingIntent(R.id.anotar, abrir(context, "anotar"))
        appWidgetManager.updateAppWidget(appWidgetIds, vista)
    }
}
