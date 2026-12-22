package io.github.neflim.cuentasclaras.ui

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.unit.dp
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

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, top = 20.dp, end = 20.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { Encabezado("Más cosas") }
        item {
            Panel(espacio = 12.dp) {
                Titulo("¿Cómo la querés ver?")
                Opciones(Apariencia.entries.map { Opcion(it, it.etiqueta) }, vm.apariencia, "apariencia", columnas = 1) {
                    vm.elegirApariencia(it)
                }
            }
        }
        item {
            Panel(espacio = 12.dp) {
                Titulo("¿Falta plata?")
                Nota("Contás lo que hay de verdad y la app te dice si coincide con lo anotado.")
                Boton("Contar la plata", { vm.abrirContar() }, Modifier.testTag("contar"))
            }
        }
        item {
            Panel(espacio = 12.dp) {
                Titulo("Tus datos")
                Nota(
                    "Están guardados solo en este teléfono. Guardá una copia cada tanto, por ejemplo en Drive: " +
                        "si desinstalás la app, se borran.",
                )
                Boton("Guardar una copia", { guardarCopia.launch("${Variante.PREFIJO_ARCHIVO}-${vm.hoy}.json") })
                Boton("Recuperar una copia", { confirmarRestaurar = true })
                Boton("Pasar todo a Excel", { exportar.launch("${Variante.PREFIJO_ARCHIVO}-${vm.hoy}.csv") })
            }
        }
        if (Variante.ES_PAREJA) {
            item {
                Panel(espacio = 12.dp) {
                    Campo(
                        "Primera persona", ella, { ella = it }, "Nombre", "nombre-ella",
                        mayusculas = KeyboardCapitalization.Words,
                    )
                    Campo(
                        "Segunda persona", yo, { yo = it }, "Nombre", "nombre-yo",
                        mayusculas = KeyboardCapitalization.Words,
                    )
                    if (ella.trim() != vm.libro.nombreElla || yo.trim() != vm.libro.nombreYo) {
                        BotonPrincipal("Guardar nombres", { vm.guardarNombres(ella, yo) })
                    }
                }
            }
        }
        item {
            Panel(espacio = 12.dp) {
                Titulo("En la pantalla de inicio del celular")
                Nota("Para ver cuánto hay o anotar un gasto sin buscar la app.")
                Boton("Agregar el resumen", { sinAtajo = !agregarWidget(context, WidgetResumen::class.java) })
                Boton("Agregar el botón «Anotar»", { sinAtajo = !agregarWidget(context, WidgetAnotar::class.java) })
                if (sinAtajo) {
                    Recuadro(
                        "Tu pantalla de inicio no lo permite desde acá: mantené apretado un lugar vacío, " +
                            "tocá Widgets y buscá ${stringResource(R.string.app_name)}.",
                    )
                }
            }
        }
        item {
            Panel(espacio = 12.dp) {
                Titulo(Variante.TITULO_ACERCA)
                Nota("Versión $version. ${Variante.DESCRIPCION_ACERCA}")
                val nueva = vm.actualizacion
                if (nueva != null) {
                    Parrafo("Hay una versión nueva: ${nueva.version}.", color = paleta.textoIngreso)
                    BotonPrincipal(
                        "Descargar la nueva",
                        {
                            try {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(nueva.url)))
                            } catch (_: Exception) {
                            }
                        },
                        Modifier.testTag("descargar-actualizacion"),
                    )
                } else {
                    Boton(
                        if (vm.buscandoActualizacion) "Buscando…" else "Buscar una versión nueva",
                        { if (!vm.buscandoActualizacion) vm.buscarActualizaciones() },
                        Modifier.testTag("buscar-actualizacion"),
                    )
                }
                vm.estadoActualizacion?.let { texto ->
                    Nota(texto, color = if (vm.errorActualizacion) paleta.alerta else paleta.textoIngreso)
                }
            }
        }
    }

    if (confirmarRestaurar) {
        AlertDialog(
            onDismissRequest = { confirmarRestaurar = false },
            title = { Text("¿Recuperar una copia?") },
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
