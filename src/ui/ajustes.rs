//! Nombres, exportación y datos de la app.

use super::piezas::*;
use super::*;

impl CuentasApp {
    fn exportar(&mut self, cx: &mut Context<Self>) {
        let carpeta = dirs::download_dir().unwrap_or_else(Almacen::carpeta_por_defecto);
        let archivo = carpeta.join(format!("cuentas-claras-{}.csv", fechas::hoy()));
        match std::fs::write(&archivo, crate::exportar::csv(&self.libro)) {
            Ok(()) => {
                cx.reveal_path(&archivo);
                self.aviso = Some(Ok(format!("Guardado en {}", archivo.display())));
                cx.notify();
            }
            // En Windows falla si el archivo anterior sigue abierto en Excel.
            Err(e) => self.mostrar_error(
                format!("No se pudo exportar ({e}). Si está abierto en Excel, cerralo"),
                cx,
            ),
        }
    }

    pub(super) fn vista_ajustes(&self, cx: &mut Context<Self>) -> impl IntoElement {
        let nombres =
            tarjeta()
                .child(titulo("Nombres"))
                .child(
                    div()
                        .flex()
                        .gap_2()
                        .child(campo_con_nombre("Nombre de ella", &self.nombre_ella))
                        .child(campo_con_nombre("Tu nombre", &self.nombre_yo)),
                )
                .child(div().flex().justify_end().child(
                    boton_principal("guardar-nombres", "Guardar nombres").on_click(
                        cx.listener(|this, _, window, cx| this.guardar_nombres(window, cx)),
                    ),
                ));

        let datos = tarjeta()
            .child(titulo("Tus datos"))
            .child(nota(
                "Todo queda guardado en esta PC, sin internet. Antes del primer cambio de cada día \
                 se guarda una copia en la carpeta «respaldos».",
            ))
            .child(
                div()
                    .flex()
                    .gap_2()
                    .child(
                        boton("exportar", "Exportar a Excel (CSV)")
                            .on_click(cx.listener(|this, _, _, cx| this.exportar(cx))),
                    )
                    .child(
                        boton("carpeta", "Abrir carpeta de datos").on_click(cx.listener(
                            |this, _, _, cx| {
                                if let Some(a) = &this.almacen {
                                    let ruta = a.ruta();
                                    let destino = if ruta.exists() {
                                        ruta
                                    } else {
                                        a.carpeta.clone()
                                    };
                                    cx.reveal_path(&destino);
                                }
                            },
                        )),
                    ),
            );

        let columna = div()
            .child(nombres)
            .child(datos)
            .children(self.render_aviso());
        pagina("ajustes-scroll", columna)
    }

    pub(super) fn vista_acerca(&self) -> impl IntoElement {
        let columna = div()
            .items_center()
            .child(img(self.icono.clone()).size(px(72.0)))
            .child(
                div()
                    .text_lg()
                    .font_weight(FontWeight::BOLD)
                    .child("Cuentas Claras"),
            )
            .child(nota(concat!("Versión ", env!("CARGO_PKG_VERSION"))))
            .child(nota(
                "Registro de gastos, sueldo y deudas. Hecha en Rust con GPUI.",
            ))
            .child(nota("Diseño inspirado en Download Any."));
        pagina("acerca-scroll", columna)
    }
}
