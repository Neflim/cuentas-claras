//! Cuánto se debe, a quién y para cuándo.

use super::piezas::*;
use super::*;
use crate::dinero::{self, formatear};
use crate::modelo::Deuda;

pub(super) struct Formulario {
    acreedor: Entity<InputState>,
    motivo: Entity<InputState>,
    monto: Entity<InputState>,
    vence: Entity<InputState>,
    entro_a: Option<Persona>,
    /// Deuda a la que se le está anotando un pago.
    pagando: Option<u64>,
    pago: Entity<InputState>,
    pago_de: Persona,
}

impl Formulario {
    pub(super) fn new(
        subs: &mut Vec<Subscription>,
        window: &mut Window,
        cx: &mut Context<CuentasApp>,
    ) -> Self {
        let pago = entrada(subs, "Cuánto pagaste", CuentasApp::pagar, window, cx);
        let mut nueva = |ayuda| entrada(subs, ayuda, CuentasApp::nueva_deuda, window, cx);
        Self {
            acreedor: nueva("Nombre"),
            motivo: nueva("opcional"),
            monto: nueva("0"),
            vence: nueva("día/mes"),
            entro_a: None,
            pagando: None,
            pago,
            pago_de: Persona::Yo,
        }
    }
}

impl CuentasApp {
    fn nueva_deuda(&mut self, window: &mut Window, cx: &mut Context<Self>) {
        let f = &self.deudas;
        let leido = dinero::parsear(&texto(&f.monto, cx)).and_then(|monto| {
            let vence = fechas::parsear_vencimiento(&texto(&f.vence, cx), fechas::hoy())?;
            Ok((monto, vence))
        });
        let (monto, vence) = match leido {
            Ok(v) => v,
            Err(e) => return self.mostrar_error(e, cx),
        };
        let acreedor = texto(&f.acreedor, cx);
        let motivo = texto(&f.motivo, cx);
        let entro_a = f.entro_a;
        let salio_bien = self.modificar(cx, |l| {
            l.agregar_deuda(fechas::ahora(), &acreedor, &motivo, monto, vence, entro_a)?;
            Ok(format!("Deuda anotada: {} a {acreedor}", formatear(monto)))
        });
        if salio_bien {
            let f = &self.deudas;
            for campo in [&f.acreedor, &f.motivo, &f.monto, &f.vence] {
                poner(campo, String::new(), window, cx);
            }
            self.deudas.entro_a = None;
        }
    }

    fn pagar(&mut self, window: &mut Window, cx: &mut Context<Self>) {
        let Some(id) = self.deudas.pagando else {
            return;
        };
        let monto = match dinero::parsear(&texto(&self.deudas.pago, cx)) {
            Ok(v) => v,
            Err(e) => return self.mostrar_error(e, cx),
        };
        let de = self.deudas.pago_de;
        let salio_bien = self.modificar(cx, |l| {
            l.pagar_deuda(id, fechas::ahora(), monto, de)?;
            Ok(format!("Pago anotado: {}", formatear(monto)))
        });
        if salio_bien {
            self.deudas.pagando = None;
            poner(&self.deudas.pago, String::new(), window, cx);
        }
    }

    fn tarjeta_deuda(&self, d: &Deuda, cx: &mut Context<Self>) -> Div {
        let id = d.id;
        let restante = d.restante();
        let saldada = restante == 0;

        let (cuando, color) = match d.vence {
            _ if saldada => ("Pagada".to_string(), VERDE),
            Some(v) => {
                let (texto, urgencia) = fechas::vencimiento(v, fechas::hoy());
                let color = match urgencia {
                    Urgencia::Vencida => ROJO,
                    Urgencia::Pronto => AMBAR,
                    Urgencia::Tranqui => GRIS,
                };
                (texto, color)
            }
            None => ("Sin fecha de pago".to_string(), GRIS),
        };

        let mut detalle = format!("Desde {}", fechas::corta(d.fecha.date()));
        if !d.motivo.is_empty() {
            detalle = format!("{} · {detalle}", d.motivo);
        }

        let cabecera = div()
            .flex()
            .items_center()
            .gap_3()
            .child(
                div()
                    .flex_1()
                    .min_w_0()
                    .flex()
                    .flex_col()
                    .gap_1()
                    .child(titulo(d.acreedor.clone()))
                    .child(nota(detalle))
                    .child(div().text_xs().text_color(rgb(color)).child(cuando)),
            )
            .child(
                div()
                    .flex()
                    .flex_col()
                    .items_end()
                    .child(titulo(formatear(if saldada { d.monto } else { restante })))
                    .when(!saldada && d.pagado() > 0, |c| {
                        c.child(nota(format!("de {}", formatear(d.monto))))
                    }),
            )
            .when(!saldada && self.deudas.pagando != Some(id), |fila| {
                fila.child(
                    boton(SharedString::from(format!("pagar-{id}")), "Pagar").on_click(
                        cx.listener(move |this, _, window, cx| {
                            let resto = this
                                .libro
                                .deudas
                                .iter()
                                .find(|d| d.id == id)
                                .map_or(0, Deuda::restante);
                            this.deudas.pagando = Some(id);
                            poner(&this.deudas.pago, dinero::para_editar(resto), window, cx);
                            this.aviso = None;
                            cx.notify();
                        }),
                    ),
                )
            })
            .when(d.gasto_id.is_none(), |fila| {
                fila.child(self.boton_borrar(Borrable::Deuda(id), cx))
            });

        let formulario_pago = (!saldada && self.deudas.pagando == Some(id)).then(|| {
            div()
                .flex()
                .items_center()
                .flex_wrap()
                .gap_2()
                .child(campo(&self.deudas.pago))
                .child(nota("sale de"))
                .child(self.selector_persona(
                    "pago",
                    self.deudas.pago_de,
                    |this, p| this.deudas.pago_de = p,
                    cx,
                ))
                .child(
                    boton_principal("confirmar-pago", "Confirmar pago")
                        .on_click(cx.listener(|this, _, window, cx| this.pagar(window, cx))),
                )
                .child(boton("cancelar-pago", "Cancelar").on_click(cx.listener(
                    |this, _, _, cx| {
                        this.deudas.pagando = None;
                        cx.notify();
                    },
                )))
        });

        let pagos: Vec<Div> = d
            .pagos
            .iter()
            .map(|p| {
                div()
                    .flex()
                    .items_center()
                    .justify_between()
                    .pl_3()
                    .border_l_2()
                    .border_color(rgb(BORDE))
                    .child(nota(format!(
                        "Pagado {} · {} · {}",
                        formatear(p.monto),
                        fechas::corta(p.fecha.date()),
                        self.libro.nombre(p.de)
                    )))
                    .child(self.boton_borrar(Borrable::Pago(p.id), cx))
            })
            .collect();

        tarjeta()
            .gap_2()
            .child(cabecera)
            .children(formulario_pago)
            .children(pagos)
    }

    pub(super) fn vista_deudas(&self, cx: &mut Context<Self>) -> impl IntoElement {
        let f = &self.deudas;

        let total = div()
            .flex()
            .flex_col()
            .items_center()
            .gap_1()
            .child(nota("Debés en total"))
            .child(
                div()
                    .text_3xl()
                    .font_weight(FontWeight::BOLD)
                    .child(formatear(self.libro.deuda_total())),
            );

        let pendientes: Vec<Div> = self
            .libro
            .deudas_pendientes()
            .into_iter()
            .map(|d| self.tarjeta_deuda(d, cx))
            .collect();

        let mut saldadas: Vec<&Deuda> = self
            .libro
            .deudas
            .iter()
            .filter(|d| d.restante() == 0)
            .collect();
        saldadas.sort_by_key(|d| std::cmp::Reverse(d.fecha));
        let pagadas: Vec<Div> = saldadas
            .into_iter()
            .take(30)
            .map(|d| self.tarjeta_deuda(d, cx))
            .collect();

        let opciones_entrada = [
            (None, "No".to_string()),
            (Some(Persona::Yo), self.libro.nombre_yo.clone()),
            (Some(Persona::Ella), self.libro.nombre_ella.clone()),
        ];
        let selector_entrada = selector().children(opciones_entrada.map(|(valor, nombre)| {
            opcion(
                SharedString::from(format!("entra-{valor:?}")),
                nombre,
                f.entro_a == valor,
            )
            .on_click(cx.listener(move |this, _, _, cx| {
                this.deudas.entro_a = valor;
                cx.notify();
            }))
        }));

        let nueva = tarjeta()
            .child(titulo("Nueva deuda"))
            .child(nota(
                "Las compras con plata prestada se agregan solas. Usá esto para otras deudas.",
            ))
            .child(
                div()
                    .flex()
                    .gap_2()
                    .child(campo_con_nombre("¿A quién?", &f.acreedor))
                    .child(campo_con_nombre("¿Por qué?", &f.motivo)),
            )
            .child(
                div()
                    .flex()
                    .gap_2()
                    .child(campo_con_nombre("Cuánto", &f.monto).child(vista_previa(&f.monto, cx)))
                    .child(campo_con_nombre("¿Cuándo pagar?", &f.vence)),
            )
            .child(
                div()
                    .flex()
                    .items_center()
                    .flex_wrap()
                    .justify_between()
                    .gap_2()
                    .child(
                        div()
                            .flex()
                            .items_center()
                            .gap_2()
                            .child(nota("¿Sumar la plata a un saldo?"))
                            .child(selector_entrada),
                    )
                    .child(
                        boton_principal("anotar-deuda", "Anotar deuda").on_click(
                            cx.listener(|this, _, window, cx| this.nueva_deuda(window, cx)),
                        ),
                    ),
            );

        let columna = div()
            .child(total)
            .children(self.render_aviso())
            .when(pendientes.is_empty(), |d| {
                d.child(nota("No debés nada.").text_center())
            })
            .children(pendientes)
            .child(nueva)
            .when(!pagadas.is_empty(), |d| d.child(titulo("Pagadas").pt_2()))
            .children(pagadas);

        pagina("deudas-scroll", columna)
    }
}
