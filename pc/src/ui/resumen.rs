//! Cuánto se gastó por semana y por mes.

use super::piezas::*;
use super::*;
use crate::dinero::formatear;
use crate::modelo::{Gasto, Resumen, mes, semana};
use chrono::{Datelike, Days, Months, NaiveDate};

#[derive(Debug, Clone, Copy, Default, PartialEq, Eq)]
enum Periodo {
    #[default]
    Semana,
    Mes,
}

#[derive(Default)]
pub(super) struct Estado {
    periodo: Periodo,
    /// 0 es el período actual, 1 el anterior, y así.
    atras: u32,
}

impl Estado {
    fn rango(&self, atras: u32) -> (NaiveDate, NaiveDate) {
        let hoy = fechas::hoy();
        match self.periodo {
            Periodo::Semana => semana(hoy - Days::new(7 * u64::from(atras))),
            Periodo::Mes => mes(hoy - Months::new(atras)),
        }
    }
}

impl CuentasApp {
    pub(super) fn vista_resumen(&self, cx: &mut Context<Self>) -> impl IntoElement {
        let estado = &self.resumen;
        let (desde, hasta) = estado.rango(estado.atras);
        let r = self.libro.resumen(desde, hasta);
        let (antes_desde, antes_hasta) = estado.rango(estado.atras + 1);
        let antes = self.libro.resumen(antes_desde, antes_hasta).total;

        let nombre_periodo = match estado.periodo {
            Periodo::Semana => format!("{} – {}", fechas::corta(desde), fechas::corta(hasta)),
            Periodo::Mes => fechas::nombre_mes(desde),
        };
        let anterior = match estado.periodo {
            Periodo::Semana => "la semana anterior",
            Periodo::Mes => "el mes anterior",
        };
        let comparacion = match r.total - antes {
            _ if antes == 0 => String::new(),
            0 => format!("Igual que {anterior}"),
            d if d > 0 => format!("{} más que {anterior}", formatear(d)),
            d => format!("{} menos que {anterior}", formatear(-d)),
        };

        let selector_periodo = selector().children(
            [(Periodo::Semana, "Semana"), (Periodo::Mes, "Mes")].map(|(p, nombre)| {
                opcion(nombre, nombre, estado.periodo == p).on_click(cx.listener(
                    move |this, _, _, cx| {
                        this.resumen = Estado {
                            periodo: p,
                            atras: 0,
                        };
                        cx.notify();
                    },
                ))
            }),
        );

        let navegacion = div()
            .flex()
            .items_center()
            .gap_2()
            .child(
                boton_icono("periodo-anterior", ANTERIOR).on_click(cx.listener(
                    |this, _, _, cx| {
                        this.resumen.atras = (this.resumen.atras + 1).min(600);
                        cx.notify();
                    },
                )),
            )
            .child(div().font_family(MONO).text_xs().child(nombre_periodo))
            .child(
                boton_icono("periodo-siguiente", SIGUIENTE).on_click(cx.listener(
                    |this, _, _, cx| {
                        this.resumen.atras = this.resumen.atras.saturating_sub(1);
                        cx.notify();
                    },
                )),
            );

        let total = div()
            .flex()
            .flex_col()
            .items_center()
            .gap_1()
            .child(nota("Gastaste"))
            .child(
                div()
                    .text_3xl()
                    .font_weight(FontWeight::BOLD)
                    .child(formatear(r.total)),
            )
            .child(nota(comparacion));

        let parte = |color: u32, nombre: String, monto: i64| {
            tarjeta()
                .flex_1()
                .gap_1()
                .p_3()
                .child(
                    div()
                        .flex()
                        .items_center()
                        .gap_1p5()
                        .child(punto(color))
                        .child(nota(nombre)),
                )
                .child(titulo(formatear(monto)))
        };
        let partes = div()
            .flex()
            .gap_2()
            .child(parte(ROSA, self.libro.nombre_ella.clone(), r.de_ella))
            .child(parte(CELESTE, self.libro.nombre_yo.clone(), r.mio))
            .child(parte(AMBAR, "Prestada".into(), r.prestado));

        let por_cuenta: Vec<Div> = self
            .libro
            .cuentas
            .iter()
            .filter_map(|c| {
                let monto = r.por_cuenta.get(&c.id).copied().unwrap_or(0);
                (monto > 0).then(|| {
                    chip(
                        Self::color(c.dueno),
                        format!("{} {}", self.libro.etiqueta(c.id), formatear(monto)),
                    )
                })
            })
            .collect();

        let entradas = tarjeta()
            .gap_1()
            .child(nota(format!(
                "Entró: {} {} · {} {}",
                self.libro.nombre_ella,
                formatear(r.ingresos_ella),
                self.libro.nombre_yo,
                formatear(r.ingresos_yo),
            )))
            .child(
                nota(format!("Plata perdida: {}", formatear(r.perdido)))
                    .when(r.perdido > 0, |n| n.text_color(rgb(ROJO))),
            );

        let mut gastos: Vec<&Gasto> = self
            .libro
            .gastos
            .iter()
            .filter(|g| g.fecha.date() >= desde && g.fecha.date() <= hasta)
            .collect();
        gastos.sort_by_key(|g| std::cmp::Reverse(g.fecha));
        let filas: Vec<Div> = gastos.iter().map(|g| self.fila_gasto(g, cx)).collect();

        let columna = div()
            .items_center()
            .child(selector_periodo)
            .child(navegacion)
            .child(total)
            .child(partes.w_full())
            .when(!por_cuenta.is_empty(), |d| {
                d.child(
                    div()
                        .w_full()
                        .flex()
                        .flex_wrap()
                        .justify_center()
                        .gap_1p5()
                        .children(por_cuenta),
                )
            })
            .child(grafico(&r, estado.periodo).w_full())
            .child(entradas.w_full())
            .children(self.render_aviso())
            .when(filas.is_empty(), |d| {
                d.child(nota("No hay compras anotadas en este período."))
            })
            .children(filas.into_iter().map(|f| f.w_full()));

        pagina("resumen-scroll", columna)
    }
}

/// Una barra por día.
fn grafico(r: &Resumen, periodo: Periodo) -> Div {
    const ALTO: f32 = 90.0;
    let maximo = r.por_dia.iter().map(|d| d.1).max().unwrap_or(0).max(1);
    let semanal = periodo == Periodo::Semana;
    let hoy = fechas::hoy();

    let barras = r.por_dia.iter().map(|(dia, monto)| {
        let alto = if *monto == 0 {
            2.0
        } else {
            (ALTO * (*monto as f32 / maximo as f32)).max(4.0)
        };
        let etiqueta = if semanal {
            fechas::corta(*dia)
        } else if dia.day() == 1 || dia.day() % 5 == 0 {
            dia.day().to_string()
        } else {
            " ".into()
        };
        div()
            .flex_1()
            .min_w_0()
            .flex()
            .flex_col()
            .items_center()
            .justify_end()
            .gap_1()
            .when(semanal, |d| {
                d.child(nota(if *monto > 0 {
                    formatear(*monto)
                } else {
                    " ".into()
                }))
            })
            .child(
                div()
                    .w_full()
                    .max_w(px(34.0))
                    .h(px(alto))
                    .rounded_sm()
                    .bg(rgb(if *monto == 0 {
                        0x262626
                    } else if *dia == hoy {
                        AMBAR
                    } else {
                        VIOLETA
                    })),
            )
            .child(
                div()
                    .h(px(16.0))
                    .whitespace_nowrap()
                    .text_xs()
                    .text_color(rgb(GRIS))
                    .child(etiqueta),
            )
    });

    tarjeta().child(
        div()
            .flex()
            .items_end()
            .gap(px(if semanal { 6.0 } else { 2.0 }))
            .children(barras),
    )
}
