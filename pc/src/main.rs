#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

mod actualizar;
mod almacen;
mod dinero;
mod exportar;
mod fechas;
mod formato;
mod modelo;
mod ui;

use gpui::*;
use gpui_component::Root;
use gpui_component::theme::{Theme, ThemeMode};
use std::sync::Arc;

pub(crate) const ICONO_PNG: &[u8] = include_bytes!("../assets/icon.png");
const ID_APP: &str = "io.github.neflim.cuentasclaras";

fn icono_de_ventana() -> Option<Arc<image::RgbaImage>> {
    image::load_from_memory_with_format(ICONO_PNG, image::ImageFormat::Png)
        .ok()
        .map(|img| Arc::new(img.to_rgba8()))
}

fn main() {
    let recien_actualizada = std::env::args().any(|a| a == "--actualizada");
    actualizar::limpiar_restos(recien_actualizada);

    let app = Application::with_platform(gpui_platform::current_platform(false));

    app.run(move |cx| {
        gpui_component::init(cx);
        Theme::change(ThemeMode::Dark, None, cx);
        // Sin esto, al cerrar la ventana el proceso podría quedar vivo y no
        // dejar abrir la app de nuevo.
        cx.on_window_closed(|cx, _| {
            if cx.windows().is_empty() {
                cx.quit();
            }
        })
        .detach();

        let bounds = Bounds::centered(None, size(px(920.0), px(680.0)), cx);

        cx.spawn(async move |cx| {
            let options = WindowOptions {
                window_bounds: Some(WindowBounds::Windowed(bounds)),
                window_min_size: Some(size(px(760.0), px(520.0))),
                app_id: Some(ID_APP.to_string()),
                icon: icono_de_ventana(),
                titlebar: Some(TitlebarOptions {
                    title: Some(SharedString::from("Cuentas Claras")),
                    ..Default::default()
                }),
                ..Default::default()
            };

            cx.open_window(options, move |window, cx| {
                let vista = cx.new(|cx| ui::CuentasApp::new(recien_actualizada, window, cx));
                cx.new(|cx| Root::new(vista, window, cx))
            })
            .await?;

            Ok::<_, anyhow::Error>(())
        })
        .detach();
    });
}
