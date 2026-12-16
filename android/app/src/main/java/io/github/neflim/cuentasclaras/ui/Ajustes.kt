package io.github.neflim.cuentasclaras.ui

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import io.github.neflim.cuentasclaras.CuentasViewModel
import io.github.neflim.cuentasclaras.R
import io.github.neflim.cuentasclaras.Variante
import io.github.neflim.cuentasclaras.widget.WidgetAnotar
import io.github.neflim.cuentasclaras.widget.WidgetResumen

/** `false` si la pantalla de inicio no deja que una app pida agregar un widget. */
private fun agregarWidget(context: Context, clase: Class<out AppWidgetProvider>): Boolean {
    val manager = AppWidgetManager.getInstance(context)
    return manager.isRequestPinAppWidgetSupported &&
        manager.requestPinAppWidget(ComponentName(context, clase), null, null)
}

@Composable
fun PantallaAjustes(vm: CuentasViewModel) {
    val context = LocalContext.current
    var ella by remember(vm.libro.nombreElla) { mutableStateOf(vm.libro.nombreElla) }
    var yo by remember(vm.libro.nombreYo) { mutableStateOf(vm.libro.nombreYo) }
    var sinAtajo by remember { mutableStateOf(false) }
    var confirmarRestaurar by remember { mutableStateOf(false) }

    val guardarCopia = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri -> if (uri != null) vm.guardarCopia(uri) }
    val exportar = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri -> if (uri != null) vm.exportarCsv(uri) }
    val restaurar = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.restaurarCopia(uri)
    }

    val version = remember {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    }

    Pagina {
        if (Variante.ES_PAREJA) {
            item {
                Tarjeta {
                    Titulo("Nombres")
                    Nota("Nombre de ella")
                    Campo(
                        ella, { ella = it }, "Nombre", "nombre-ella", Modifier.fillMaxWidth(),
                        mayusculas = KeyboardCapitalization.Words,
                    )
                    Nota("Tu nombre")
                    Campo(
                        yo, { yo = it }, "Tu nombre", "nombre-yo", Modifier.fillMaxWidth(),
                        mayusculas = KeyboardCapitalization.Words,
                    )
                    BotonPrincipal("Guardar nombres", { vm.guardarNombres(ella, yo) }, Modifier.fillMaxWidth())
                }
            }
        }
        item {
            Tarjeta {
                Titulo("Widgets")
                Nota("Para ver las cuentas y anotar desde la pantalla de inicio.")
                Boton(
                    "Agregar widget de resumen",
                    { sinAtajo = !agregarWidget(context, WidgetResumen::class.java) },
                    Modifier.fillMaxWidth(),
                )
                Boton(
                    "Agregar botón «Anotar»",
                    { sinAtajo = !agregarWidget(context, WidgetAnotar::class.java) },
                    Modifier.fillMaxWidth(),
                )
                if (sinAtajo) {
                    Nota(
                        "Tu pantalla de inicio no lo permite desde acá: mantené apretado un lugar vacío, " +
                            "tocá Widgets y buscá ${stringResource(R.string.app_name)}.",
                        color = Ambar,
                    )
                }
            }
        }
        item {
            Tarjeta {
                Titulo("Tus datos")
                Nota(
                    "Quedan guardados en este teléfono. Guardá una copia cada tanto (por ejemplo en Drive): " +
                        "si desinstalás la app, se borran.",
                )
                Boton(
                    "Guardar una copia",
                    { guardarCopia.launch("${Variante.PREFIJO_ARCHIVO}-${vm.hoy}.json") },
                    Modifier.fillMaxWidth(),
                )
                Boton("Restaurar una copia", { confirmarRestaurar = true }, Modifier.fillMaxWidth())
                Boton(
                    "Exportar a Excel (CSV)",
                    { exportar.launch("${Variante.PREFIJO_ARCHIVO}-${vm.hoy}.csv") },
                    Modifier.fillMaxWidth(),
                )
            }
        }
        item {
            Tarjeta {
                Titulo(Variante.TITULO_ACERCA)
                Nota("Versión $version")
                Nota(Variante.DESCRIPCION_ACERCA)
                val nueva = vm.actualizacion
                if (nueva != null) {
                    Nota("Hay una versión nueva disponible: v${nueva.version}.", color = Verde)
                    BotonPrincipal(
                        "Descargar v${nueva.version}",
                        {
                            try {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(nueva.url)))
                            } catch (_: Exception) {
                            }
                        },
                        Modifier.fillMaxWidth().testTag("descargar-actualizacion"),
                    )
                } else {
                    Boton(
                        if (vm.buscandoActualizacion) "Buscando actualizaciones…" else "Buscar actualizaciones",
                        { if (!vm.buscandoActualizacion) vm.buscarActualizaciones() },
                        Modifier.fillMaxWidth().testTag("buscar-actualizacion"),
                    )
                }
                vm.estadoActualizacion?.let { texto ->
                    Nota(texto, color = if (vm.errorActualizacion) Rojo else Verde)
                }
            }
        }
    }

    if (confirmarRestaurar) {
        AlertDialog(
            onDismissRequest = { confirmarRestaurar = false },
            title = { Text("¿Restaurar una copia?") },
            text = { Text(Variante.AVISO_RESTAURAR) },
            confirmButton = {
                TextButton(onClick = {
                    confirmarRestaurar = false
                    restaurar.launch(arrayOf("*/*"))
                }) { Text("Elegir archivo") }
            },
            dismissButton = {
                TextButton(onClick = { confirmarRestaurar = false }) { Text("Cancelar") }
            },
        )
    }
}
