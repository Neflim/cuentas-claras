//! Piezas visuales que se repiten: colores, íconos, botones, campos.

use gpui::prelude::*;
use gpui::*;
use gpui_component::Icon;
use gpui_component::input::{Input, InputState};

// ---- Colores (tema oscuro, como Download Any) ----
pub const FONDO: u32 = 0x000000;
pub const PANEL: u32 = 0x111111;
pub const BORDE: u32 = 0x262626;
pub const TEXTO: u32 = 0xededed;
pub const GRIS: u32 = 0x8a8a8a;
pub const ROSA: u32 = 0xf472b6;
pub const CELESTE: u32 = 0x4cb8ff;
pub const AMBAR: u32 = 0xf5b942;
pub const VIOLETA: u32 = 0xb084f5;
pub const ROJO: u32 = 0xff8c97;
pub const VERDE: u32 = 0x6ee7a8;

#[cfg(windows)]
pub const MONO: &str = "Consolas";
#[cfg(not(windows))]
pub const MONO: &str = "monospace";

// ---- Íconos (trazos de Lucide, licencia ISC) ----
macro_rules! icono {
    ($nombre:ident, $trazos:literal) => {
        pub const $nombre: &[u8] = concat!(
            r#"<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">"#,
            $trazos,
            "</svg>"
        )
        .as_bytes();
    };
}

icono!(MAS, r#"<path d="M5 12h14"/><path d="M12 5v14"/>"#);
icono!(
    BARRAS,
    r#"<path d="M3 3v16a2 2 0 0 0 2 2h16"/><path d="M18 17V9"/><path d="M13 17V5"/><path d="M8 17v-3"/>"#
);
icono!(
    BILLETERA,
    r#"<path d="M19 7V4a1 1 0 0 0-1-1H5a2 2 0 0 0 0 4h15a1 1 0 0 1 1 1v4h-3a2 2 0 0 0 0 4h3a1 1 0 0 0 1-1v-2a1 1 0 0 0-1-1"/><path d="M3 5v14a2 2 0 0 0 2 2h15a1 1 0 0 0 1-1v-4"/>"#
);
icono!(
    CALENDARIO,
    r#"<path d="M8 2v4"/><path d="M16 2v4"/><rect width="18" height="18" x="3" y="4" rx="2"/><path d="M3 10h18"/><path d="M8 14h.01"/><path d="M12 14h.01"/>"#
);
icono!(
    AJUSTES,
    r#"<line x1="21" x2="14" y1="4" y2="4"/><line x1="10" x2="3" y1="4" y2="4"/><line x1="21" x2="12" y1="12" y2="12"/><line x1="8" x2="3" y1="12" y2="12"/><line x1="21" x2="16" y1="20" y2="20"/><line x1="12" x2="3" y1="20" y2="20"/><line x1="14" x2="14" y1="2" y2="6"/><line x1="8" x2="8" y1="10" y2="14"/><line x1="16" x2="16" y1="18" y2="22"/>"#
);
icono!(
    INFO,
    r#"<circle cx="12" cy="12" r="10"/><path d="M12 16v-4"/><path d="M12 8h.01"/>"#
);
icono!(
    CARRITO,
    r#"<circle cx="8" cy="21" r="1"/><circle cx="19" cy="21" r="1"/><path d="M2.05 2.05h2l2.66 12.42a2 2 0 0 0 2 1.58h9.78a2 2 0 0 0 1.95-1.57l1.65-7.43H5.12"/>"#
);
icono!(
    LUGAR,
    r#"<path d="M20 10c0 5-5.539 10.193-7.399 11.799a1 1 0 0 1-1.202 0C9.539 20.193 4 15 4 10a8 8 0 0 1 16 0"/><circle cx="12" cy="10" r="3"/>"#
);
icono!(
    LAPIZ,
    r#"<path d="M21.174 6.812a1 1 0 0 0-3.986-3.987L3.842 16.174a2 2 0 0 0-.5.83l-1.321 4.352a.5.5 0 0 0 .623.622l4.353-1.32a2 2 0 0 0 .83-.497z"/><path d="m15 5 4 4"/>"#
);
icono!(
    TACHO,
    r#"<path d="M3 6h18"/><path d="M19 6v14c0 1-1 2-2 2H7c-1 0-2-1-2-2V6"/><path d="M8 6V4c0-1 1-2 2-2h4c1 0 2 1 2 2v2"/>"#
);
icono!(ANTERIOR, r#"<path d="m15 18-6-6 6-6"/>"#);
icono!(SIGUIENTE, r#"<path d="m9 18 6-6-6-6"/>"#);

pub fn icono(datos: &'static [u8], tam: f32, color: u32) -> impl IntoElement {
    Icon::default()
        .data(datos)
        .size(px(tam))
        .text_color(rgb(color))
}

/// Contenedor con scroll y columna centrada: el esqueleto de cada ventana.
pub fn pagina(id: &'static str, columna: Div) -> impl IntoElement {
    div().id(id).size_full().overflow_y_scroll().child(
        div().w_full().px_6().child(
            columna
                .w_full()
                .max_w(px(580.0))
                .mx_auto()
                .py_6()
                .flex()
                .flex_col()
                .gap_3(),
        ),
    )
}

pub fn tarjeta() -> Div {
    div()
        .flex()
        .flex_col()
        .gap_3()
        .p_4()
        .rounded_xl()
        .bg(rgb(PANEL))
        .border_1()
        .border_color(rgb(0x222222))
}

pub fn titulo(texto: impl Into<SharedString>) -> Div {
    div()
        .text_sm()
        .font_weight(FontWeight::SEMIBOLD)
        .child(texto.into())
}

pub fn nota(texto: impl Into<SharedString>) -> Div {
    div().text_xs().text_color(rgb(GRIS)).child(texto.into())
}

pub fn punto(color: u32) -> Div {
    div()
        .w(px(7.0))
        .h(px(7.0))
        .flex_shrink_0()
        .rounded_full()
        .bg(rgb(color))
}

/// Píldora con un puntito de color: `● Ella $40.000`.
pub fn chip(color: u32, texto: String) -> Div {
    div()
        .flex()
        .items_center()
        .gap_1p5()
        .px_2p5()
        .py_1()
        .rounded_full()
        .bg(rgb(0x141414))
        .border_1()
        .border_color(rgb(BORDE))
        .text_xs()
        .child(punto(color))
        .child(texto)
}

pub fn campo(estado: &Entity<InputState>) -> Div {
    div()
        .flex_1()
        .min_w_0()
        .px_3()
        .py_1p5()
        .rounded_lg()
        .bg(rgb(0x090909))
        .border_1()
        .border_color(rgb(0x2c2c2c))
        .child(Input::new(estado).appearance(false))
}

/// Campo de plata, con «$» adelante para que quede claro qué se escribe.
pub fn campo_plata(estado: &Entity<InputState>) -> Div {
    div()
        .flex_1()
        .min_w_0()
        .px_3()
        .py_1p5()
        .rounded_lg()
        .bg(rgb(0x090909))
        .border_1()
        .border_color(rgb(0x2c2c2c))
        .flex()
        .items_center()
        .gap_1p5()
        .font_family(MONO)
        .child(div().text_sm().text_color(rgb(GRIS)).child("$"))
        .child(div().flex_1().min_w_0().child(Input::new(estado).appearance(false)))
}

/// Campo de plata con su nombre arriba.
pub fn campo_plata_con_nombre(nombre: impl Into<SharedString>, estado: &Entity<InputState>) -> Div {
    div()
        .flex_1()
        .min_w_0()
        .flex()
        .flex_col()
        .gap_1()
        .child(self::nota(nombre))
        .child(campo_plata(estado).flex_none().w_full())
}

/// Campo con su nombre arriba.
pub fn campo_con_nombre(nombre: impl Into<SharedString>, estado: &Entity<InputState>) -> Div {
    div()
        .flex_1()
        .min_w_0()
        .flex()
        .flex_col()
        .gap_1()
        .child(self::nota(nombre))
        .child(campo(estado).flex_none().w_full())
}

/// El campo grande y destacado, como el del enlace en Download Any.
pub fn campo_grande(icono_datos: &'static [u8], estado: &Entity<InputState>) -> Div {
    div()
        .w_full()
        .h(px(46.0))
        .px_3p5()
        .rounded_xl()
        .bg(rgb(0x050505))
        .border_1()
        .border_color(rgb(0xb8b8b8))
        .flex()
        .items_center()
        .gap_2p5()
        .child(icono(icono_datos, 16.0, 0x9a9a9a))
        .child(
            div()
                .flex_1()
                .font_family(MONO)
                .child(Input::new(estado).appearance(false)),
        )
}

/// Botón principal: blanco con texto negro.
pub fn boton_principal(id: impl Into<ElementId>, texto: &'static str) -> Stateful<Div> {
    div()
        .id(id.into())
        .flex()
        .items_center()
        .justify_center()
        .px_4()
        .py_2()
        .rounded_xl()
        .cursor_pointer()
        .bg(rgb(0xf2f2f2))
        .hover(|s| s.bg(rgb(0xffffff)))
        .text_sm()
        .font_weight(FontWeight::SEMIBOLD)
        .text_color(rgb(0x0a0a0a))
        .child(texto)
}

pub fn boton(id: impl Into<ElementId>, texto: impl Into<SharedString>) -> Stateful<Div> {
    div()
        .id(id.into())
        .flex()
        .items_center()
        .justify_center()
        .px_3()
        .py_1p5()
        .rounded_lg()
        .cursor_pointer()
        .border_1()
        .border_color(rgb(0x2c2c2c))
        .bg(rgb(0x191919))
        .hover(|s| s.bg(rgb(0x262626)))
        .text_xs()
        .text_color(rgb(0xd4d4d4))
        .child(texto.into())
}

pub fn boton_icono(id: impl Into<ElementId>, datos: &'static [u8]) -> Stateful<Div> {
    div()
        .id(id.into())
        .w(px(28.0))
        .h(px(28.0))
        .flex_shrink_0()
        .flex()
        .items_center()
        .justify_center()
        .rounded_lg()
        .cursor_pointer()
        .hover(|s| s.bg(rgb(0x242424)))
        .child(icono(datos, 14.0, 0x9a9a9a))
}

/// Una opción dentro de un selector `[ A | B | C ]`.
pub fn opcion(
    id: impl Into<ElementId>,
    texto: impl Into<SharedString>,
    elegida: bool,
) -> Stateful<Div> {
    div()
        .id(id.into())
        .px_3p5()
        .py_1p5()
        .rounded_xl()
        .cursor_pointer()
        .bg(if elegida {
            rgb(0xf2f2f2)
        } else {
            rgba(0x00000000)
        })
        .hover(move |s| {
            s.bg(if elegida {
                rgb(0xffffff)
            } else {
                rgb(0x242424)
            })
        })
        .font_family(MONO)
        .text_xs()
        .text_color(if elegida {
            rgb(0x0a0a0a)
        } else {
            rgb(0xb8b8b8)
        })
        .child(texto.into())
}

/// Pastilla para elegir entre opciones que pueden ser muchas (las cuentas).
pub fn pastilla(
    id: impl Into<ElementId>,
    texto: impl Into<SharedString>,
    color: Option<u32>,
    elegida: bool,
) -> Stateful<Div> {
    div()
        .id(id.into())
        .flex()
        .items_center()
        .gap_1p5()
        .px_3()
        .py_1()
        .rounded_full()
        .cursor_pointer()
        .border_1()
        .border_color(rgb(if elegida { 0xf2f2f2 } else { BORDE }))
        .bg(if elegida { rgb(0xf2f2f2) } else { rgb(0x191919) })
        .hover(move |s| s.bg(if elegida { rgb(0xffffff) } else { rgb(0x242424) }))
        .text_xs()
        .text_color(if elegida { rgb(0x0a0a0a) } else { rgb(0xcfcfcf) })
        .children(color.map(punto))
        .child(texto.into())
}

pub fn selector() -> Div {
    div()
        .flex()
        .flex_shrink_0()
        .items_center()
        .rounded_xl()
        .bg(rgb(0x191919))
        .border_1()
        .border_color(rgb(BORDE))
}
