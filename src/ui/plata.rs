//! La plata que entra (sueldo y demás) y el control de que no falte.

use super::piezas::*;
use super::*;
use crate::dinero::{self, formatear};
use chrono::NaiveDateTime;

pub(super) struct Formulario {
    persona: Persona,
    tipo: TipoIngreso,
    monto: Entity<InputState>,
    detalle: Entity<InputState>,
    fecha: Entity<InputState>,
    contar_persona: Persona,
    contado: Entity<InputState>,
}

impl Formulario {
    pub(super) fn new(
        subs: &mut Vec<Subscription>,
        window: &mut Window,
        cx: &mut Context<CuentasApp>,
    ) -> Self {
        let contado = entrada(
            subs,
            "Contá y escribí el total",
            CuentasApp::contar,
            window,
            cx,
        );
        let mut nueva = |ayuda| entrada(subs, ayuda, CuentasApp::ingresar, window, cx);
        Self {
            persona: Persona::Ella,
            tipo: TipoIngreso::Sueldo,
            monto: nueva("0"),
            detalle: nueva("opcional"),
            fecha: nueva("hoy"),
            contar_persona: Persona::Yo,
            contado,
        }
    }
}

impl CuentasApp {
    fn ingresar(&mut self, window: &mut Window, cx: &mut Context<Self>) {
        let f = &self.plata;
        let ahora = fechas::ahora();
        let leido = dinero::parsear(&texto(&f.monto, cx)).and_then(|monto| {
            let dia = fechas::parsear_fecha(&texto(&f.fecha, cx), fechas::hoy())?;
            Ok((monto, dia.unwrap_or(ahora.date()).and_time(ahora.time())))
        });
        let (monto, fecha) = match leido {
            Ok(v) => v,
            Err(e) => return self.mostrar_error(e, cx),
        };
        let (persona, tipo) = (f.persona, f.tipo);
        let detalle = texto(&f.detalle, cx);
        let salio_bien = self.modificar(cx, |l| {
            l.agregar_ingreso(fecha, persona, tipo, monto, &detalle)?;
            Ok(format!(
                "Anotado: {} ({})",
                formatear(monto),
                l.nombre(persona)
            ))
        });
        if salio_bien {
            for campo in [&self.plata.monto, &self.plata.detalle, &self.plata.fecha] {
                poner(campo, String::new(), window, cx);
            }
        }
    }

    fn contar(&mut self, window: &mut Window, cx: &mut Context<Self>) {
        let escrito = texto(&self.plata.contado, cx);
        if escrito.is_empty() {
            return self.mostrar_error("Escribí cuánta plata hay".into(), cx);
        }
        let contado = match dinero::parsear(&escrito) {
            Ok(v) => v,
            Err(e) => return self.mostrar_error(e, cx),
        };
        let persona = self.plata.contar_persona;
        let salio_bien = self.modificar(cx, |l| {
            Ok(l.contar_plata(fechas::ahora(), persona, contado))
        });
        if salio_bien {
            poner(&self.plata.contado, String::new(), window, cx);
        }
    }

    pub(super) fn vista_plata(&self, cx: &mut Context<Self>) -> impl IntoElement {
        let f = &self.plata;

        let saldos = div()
            .flex()
            .gap_2()
            .children([Persona::Ella, Persona::Yo].map(|p| {
                let cargada = self.libro.tiene_plata_cargada(p);
                let saldo = self.libro.saldo(p);
                tarjeta()
                    .flex_1()
                    .gap_1()
                    .child(
                        div()
                            .flex()
                            .items_center()
                            .gap_1p5()
                            .child(punto(Self::color(p)))
                            .child(nota(self.libro.nombre(p).to_string())),
                    )
                    .child(
                        div()
                            .text_2xl()
                            .font_weight(FontWeight::BOLD)
                            .when(cargada && saldo < 0, |d| d.text_color(rgb(ROJO)))
                            .child(if cargada {
                                formatear(saldo)
                            } else {
                                "—".into()
                            }),
                    )
            }));

        let selector_tipo = selector().children(TIPOS.map(|t| {
            opcion(t.etiqueta(), t.etiqueta(), f.tipo == t).on_click(cx.listener(
                move |this, _, _, cx| {
                    this.plata.tipo = t;
                    cx.notify();
                },
            ))
        }));

        let nuevo_ingreso = tarjeta()
            .child(titulo("Anotar plata que entró"))
            .child(
                div()
                    .flex()
                    .flex_wrap()
                    .gap_2()
                    .child(self.selector_persona(
                        "ingreso",
                        f.persona,
                        |this, p| this.plata.persona = p,
                        cx,
                    ))
                    .child(selector_tipo),
            )
            .child(
                div()
                    .flex()
                    .gap_2()
                    .child(campo_con_nombre("Cuánto", &f.monto).child(vista_previa(&f.monto, cx)))
                    .child(campo_con_nombre("Nota", &f.detalle))
                    .child(campo_con_nombre("Fecha", &f.fecha)),
            )
            .child(
                div().flex().justify_end().child(
                    boton_principal("anotar-ingreso", "Anotar ingreso")
                        .on_click(cx.listener(|this, _, window, cx| this.ingresar(window, cx))),
                ),
            );

        let segun_app = self.libro.saldo(f.contar_persona);
        let diferencia = match dinero::parsear(&texto(&f.contado, cx)) {
            _ if !self.libro.tiene_plata_cargada(f.contar_persona) => {
                "La primera vez, lo que escribas queda como saldo inicial.".to_string()
            }
            _ if texto(&f.contado, cx).is_empty() => {
                format!("Según la app tiene que haber {}", formatear(segun_app))
            }
            Ok(c) if c == segun_app => format!("Cuadra justo: {}", formatear(c)),
            Ok(c) if c < segun_app => format!(
                "La app dice {}. Faltan {}",
                formatear(segun_app),
                formatear(segun_app - c)
            ),
            Ok(c) => format!(
                "La app dice {}. Sobran {}",
                formatear(segun_app),
                formatear(c - segun_app)
            ),
            Err(e) => e,
        };

        let control = tarjeta()
            .child(titulo("¿Cuadra la plata?"))
            .child(nota(
                "Contá lo que hay de verdad. Si falta, queda anotado como plata perdida.",
            ))
            .child(
                div()
                    .flex()
                    .items_center()
                    .gap_2()
                    .child(self.selector_persona(
                        "contar",
                        f.contar_persona,
                        |this, p| this.plata.contar_persona = p,
                        cx,
                    ))
                    .child(campo(&f.contado))
                    .child(
                        boton("contar-plata", "Guardar")
                            .on_click(cx.listener(|this, _, window, cx| this.contar(window, cx))),
                    ),
            )
            .child(nota(diferencia));

        let columna = div()
            .child(saldos)
            .children(self.render_aviso())
            .child(nuevo_ingreso)
            .child(control)
            .child(titulo("Movimientos").pt_2())
            .children(self.movimientos(cx));

        pagina("plata-scroll", columna)
    }

    /// Ingresos y diferencias de caja, del más nuevo al más viejo.
    fn movimientos(&self, cx: &mut Context<Self>) -> Vec<Div> {
        let libro = &self.libro;
        let mut lista: Vec<(NaiveDateTime, Borrable, Persona, String, i64)> = libro
            .ingresos
            .iter()
            .map(|i| {
                let mut nombre = i.tipo.etiqueta().to_string();
                if !i.nota.is_empty() {
                    nombre = format!("{nombre} · {}", i.nota);
                }
                (i.fecha, Borrable::Ingreso(i.id), i.persona, nombre, i.monto)
            })
            .chain(libro.ajustes.iter().map(|a| {
                let nombre = if a.monto < 0 {
                    "Plata perdida"
                } else {
                    "Sobrante"
                };
                (
                    a.fecha,
                    Borrable::Ajuste(a.id),
                    a.persona,
                    nombre.to_string(),
                    a.monto,
                )
            }))
            .collect();
        lista.sort_by_key(|m| std::cmp::Reverse(m.0));

        if lista.is_empty() {
            return vec![nota("Todavía no hay ingresos anotados.")];
        }
        lista
            .into_iter()
            .take(60)
            .map(|(fecha, que, persona, nombre, monto)| {
                div()
                    .flex()
                    .items_center()
                    .gap_3()
                    .px_3p5()
                    .py_2()
                    .rounded_xl()
                    .bg(rgb(PANEL))
                    .border_1()
                    .border_color(rgb(0x222222))
                    .child(punto(Self::color(persona)))
                    .child(
                        div()
                            .flex_1()
                            .min_w_0()
                            .child(div().text_sm().child(nombre))
                            .child(nota(format!(
                                "{} · {}",
                                fechas::corta(fecha.date()),
                                libro.nombre(persona)
                            ))),
                    )
                    .child(
                        div()
                            .text_sm()
                            .text_color(rgb(if monto < 0 { ROJO } else { VERDE }))
                            .child(formatear(monto)),
                    )
                    .child(self.boton_borrar(que, cx))
            })
            .collect()
    }
}
