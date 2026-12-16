//! Nombres, exportación y datos de la app.

use super::piezas::*;
use super::*;

impl CuentasApp {
    fn guardar_copia(&mut self, cx: &mut Context<Self>) {
        let carpeta = dirs::download_dir().unwrap_or_else(Almacen::carpeta_por_defecto);
        let archivo = carpeta.join(format!("cuentas-claras-{}.json", fechas::hoy()));
        let resultado = serde_json::to_vec_pretty(&self.libro)
            .map_err(|e| e.to_string())
            .and_then(|bytes| std::fs::write(&archivo, bytes).map_err(|e| e.to_string()));
        match resultado {
            Ok(()) => {
                cx.reveal_path(&archivo);
                self.aviso = Some(Ok(format!("Copia guardada en {}", archivo.display())));
                cx.notify();
            }
            Err(e) => self.mostrar_error(format!("No se pudo guardar la copia ({e})"), cx),
        }
    }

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

    fn buscar_actualizaciones(&mut self, cx: &mut Context<Self>) {
        if matches!(
            self.actualizacion,
            EstadoActualizacion::Buscando | EstadoActualizacion::Descargando
        ) {
            return;
        }
        self.actualizacion = EstadoActualizacion::Buscando;
        cx.notify();
        cx.spawn(async move |this, cx| {
            let resultado = cx
                .background_executor()
                .spawn(async move { crate::actualizar::consultar() })
                .await;
            let _ = this.update(cx, |this, cx| {
                this.actualizacion = match resultado {
                    Ok(Some(nueva)) => EstadoActualizacion::Disponible(nueva),
                    Ok(None) => EstadoActualizacion::AlDia,
                    Err(e) => EstadoActualizacion::Error(e),
                };
                cx.notify();
            });
        })
        .detach();
    }

    fn instalar_actualizacion(
        &mut self,
        disponible: crate::actualizar::Disponible,
        cx: &mut Context<Self>,
    ) {
        if matches!(self.actualizacion, EstadoActualizacion::Descargando) {
            return;
        }
        if disponible.url_binario.is_none() {
            cx.open_url(crate::actualizar::URL_PAGINA);
            return;
        }
        self.actualizacion = EstadoActualizacion::Descargando;
        cx.notify();
        cx.spawn(async move |this, cx| {
            let resultado = cx
                .background_executor()
                .spawn(async move { crate::actualizar::descargar_e_instalar(&disponible) })
                .await;
            match resultado {
                Ok(exe) => {
                    let _ = std::process::Command::new(&exe).arg("--actualizada").spawn();
                    let _ = this.update(cx, |_, cx| cx.quit());
                }
                Err(e) => {
                    let _ = this.update(cx, |this, cx| {
                        this.actualizacion = EstadoActualizacion::Error(e);
                        cx.notify();
                    });
                }
            }
        })
        .detach();
    }

    fn tarjeta_actualizaciones(&self, sufijo: &'static str, cx: &mut Context<Self>) -> Div {
        let id_buscar = SharedString::from(format!("buscar-upd-{sufijo}"));
        let id_instalar = SharedString::from(format!("instalar-upd-{sufijo}"));
        let id_web = SharedString::from(format!("web-upd-{sufijo}"));
        let mut t = tarjeta().child(titulo("Actualizaciones")).child(nota(format!(
            "Versión actual: v{}. Solo se conecta a internet cuando tocás el botón.",
            crate::actualizar::VERSION_ACTUAL
        )));
        match &self.actualizacion {
            EstadoActualizacion::SinRevisar => {
                t = t.child(div().flex().gap_2().child(
                    boton(id_buscar, "Buscar actualizaciones")
                        .on_click(cx.listener(|this, _, _, cx| this.buscar_actualizaciones(cx))),
                ));
            }
            EstadoActualizacion::Buscando => {
                t = t.child(nota("Buscando actualizaciones…"));
            }
            EstadoActualizacion::AlDia => {
                t = t
                    .child(
                        div()
                            .text_xs()
                            .text_color(rgb(VERDE))
                            .child("Ya tenés la última versión."),
                    )
                    .child(div().flex().gap_2().child(
                        boton(id_buscar, "Volver a comprobar").on_click(
                            cx.listener(|this, _, _, cx| this.buscar_actualizaciones(cx)),
                        ),
                    ));
            }
            EstadoActualizacion::Disponible(nueva) => {
                let copia = nueva.clone();
                let mensaje = format!(
                    "Hay una versión nueva disponible: v{}. Se descarga y reinicia sola.",
                    nueva.version
                );
                t = t
                    .child(div().text_xs().text_color(rgb(VERDE)).child(mensaje))
                    .child(
                        div()
                            .flex()
                            .flex_wrap()
                            .gap_2()
                            .child(
                                boton_principal(id_instalar, "Actualizar ahora").on_click(
                                    cx.listener(move |this, _, _, cx| {
                                        this.instalar_actualizacion(copia.clone(), cx);
                                    }),
                                ),
                            )
                            .child(
                                boton(id_web, "Abrir página de descarga").on_click(
                                    cx.listener(|_, _, _, cx| {
                                        cx.open_url(crate::actualizar::URL_PAGINA);
                                    }),
                                ),
                            ),
                    );
            }
            EstadoActualizacion::Descargando => {
                t = t.child(
                    div()
                        .text_xs()
                        .text_color(rgb(AMBAR))
                        .child("Descargando e instalando nueva versión…"),
                );
            }
            EstadoActualizacion::Error(err) => {
                t = t
                    .child(div().text_xs().text_color(rgb(ROJO)).child(err.clone()))
                    .child(
                        div()
                            .flex()
                            .flex_wrap()
                            .gap_2()
                            .child(boton(id_buscar, "Reintentar").on_click(
                                cx.listener(|this, _, _, cx| this.buscar_actualizaciones(cx)),
                            ))
                            .child(
                                boton(id_web, "Abrir página de descarga").on_click(
                                    cx.listener(|_, _, _, cx| {
                                        cx.open_url(crate::actualizar::URL_PAGINA);
                                    }),
                                ),
                            ),
                    );
            }
        }
        t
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
                    .flex_wrap()
                    .gap_2()
                    .child(
                        boton("copia", "Guardar copia (JSON)")
                            .on_click(cx.listener(|this, _, _, cx| this.guardar_copia(cx))),
                    )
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

        let actualizaciones = self.tarjeta_actualizaciones("ajustes", cx);

        let columna = div()
            .child(nombres)
            .child(datos)
            .child(actualizaciones)
            .children(self.render_aviso());
        pagina("ajustes-scroll", columna)
    }

    pub(super) fn vista_acerca(&self, cx: &mut Context<Self>) -> impl IntoElement {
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
            .child(nota("Diseño inspirado en Download Any."))
            .child(self.tarjeta_actualizaciones("acerca", cx));
        pagina("acerca-scroll", columna)
    }
}
