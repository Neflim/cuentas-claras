//! Cuánto se debe, a quién y para cuándo.

use super::piezas::*;
use super::*;
use crate::dinero::{self, MAXIMO, formatear};
use crate::modelo::{Deuda, MAX_CUOTAS};

pub(super) struct Formulario {
    acreedor: Entity<InputState>,
    motivo: Entity<InputState>,
    monto: Entity<InputState>,
    vence: Entity<InputState>,
    entro_a: Option<u64>,
    en_cuotas: bool,
    cuotas: Entity<InputState>,
    /// La cuota que toca pagar ahora: 1 si recién empieza.
    cuota_actual: Entity<InputState>,
    /// Deuda a la que se le está anotando un pago.
    pub(super) pagando: Option<u64>,
    pago: Entity<InputState>,
    pago_de: Option<u64>,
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
            en_cuotas: false,
            cuotas: nueva("12"),
            cuota_actual: nueva("1"),
            pagando: None,
            pago,
            pago_de: None,
        }
    }
}

impl CuentasApp {
    fn nueva_deuda(&mut self, window: &mut Window, cx: &mut Context<Self>) {
        let f = &self.deudas;
        let numero = |campo: &Entity<InputState>, vacio: u32, error: &str| {
            let t = texto(campo, cx);
            if t.is_empty() {
                Ok(vacio)
            } else {
                t.parse::<u32>().map_err(|_| error.to_string())
            }
        };
        let leido = (|| {
            let monto = dinero::parsear(&texto(&f.monto, cx))?;
            let vence = fechas::parsear_vencimiento(&texto(&f.vence, cx), fechas::hoy())?;
            if !f.en_cuotas {
                return Ok((monto, vence, 1, 0));
            }
            let cuotas = numero(&f.cuotas, 0, "Escribí cuántas cuotas son, en números")?;
            if cuotas == 0 {
                return Err("Escribí cuántas cuotas son".to_string());
            }
            if cuotas > MAX_CUOTAS {
                return Err(format!("Las cuotas van de 1 a {MAX_CUOTAS}"));
            }
            let actual = numero(&f.cuota_actual, 1, "Escribí en qué cuota vas, en números")?;
            if actual == 0 || actual > cuotas {
                return Err(format!("La cuota en la que vas tiene que ser de 1 a {cuotas}"));
            }
            // En cuotas se escribe lo que vale cada una.
            let total = monto
                .checked_mul(i64::from(cuotas))
                .filter(|&t| t <= MAXIMO)
                .ok_or_else(|| "Ese monto es demasiado grande".to_string())?;
            Ok((total, vence, cuotas, actual - 1))
        })();
        let (monto, vence, cuotas, previas) = match leido {
            Ok(v) => v,
            Err(e) => return self.mostrar_error(e, cx),
        };
        let acreedor = texto(&f.acreedor, cx);
        let motivo = texto(&f.motivo, cx);
        let entro_a = if f.en_cuotas { None } else { f.entro_a };
        let salio_bien = self.modificar(cx, |l| {
            l.agregar_deuda(
                fechas::ahora(),
                &acreedor,
                &motivo,
                monto,
                vence,
                entro_a,
                cuotas,
                previas,
            )?;
            let resta = l.deudas.last().map_or(0, |d| d.restante());
            Ok(format!("Deuda anotada: {} a {acreedor}", formatear(resta)))
        });
        if salio_bien {
            let f = &self.deudas;
            for campo in [&f.acreedor, &f.motivo, &f.monto, &f.vence, &f.cuotas, &f.cuota_actual] {
                poner(campo, String::new(), window, cx);
            }
            self.deudas.entro_a = None;
            self.deudas.en_cuotas = false;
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
        let de = self.con_saldo_o(self.deudas.pago_de);
        let salio_bien = self.modificar(cx, |l| {
            l.pagar_deuda(id, fechas::ahora(), monto, de)?;
            let d = l.deudas.iter().find(|d| d.id == id).ok_or("Esa deuda ya no existe")?;
            Ok(if d.restante() == 0 {
                format!("Pago anotado: {}. ¡Deuda saldada!", formatear(monto))
            } else if d.en_cuotas() {
                format!(
                    "Pago anotado: {}. Ahora van por la cuota {} de {}",
                    formatear(monto),
                    d.cuota_actual(),
                    d.cuotas
                )
            } else {
                format!("Pago anotado: {}", formatear(monto))
            })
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

        let (cuando, color) = match d.proximo_vence() {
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

        let cuando = if !saldada && d.en_cuotas() && d.proximo_vence().is_some() {
            format!("Próxima: {cuando}")
        } else {
            cuando
        };
        let cuotas = d.en_cuotas().then(|| {
            let estado = if saldada {
                format!("{} cuotas pagadas", d.cuotas)
            } else {
                format!("Cuota {} de {}", d.cuota_actual(), d.cuotas)
            };
            div()
                .text_xs()
                .child(format!("{estado} · {} cada una", formatear(d.valor_cuota())))
        });
        let nombre = match d.tarjeta {
            Some(t) => self.libro.etiqueta(t),
            None => d.acreedor.clone(),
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
                    .child(
                        div()
                            .flex()
                            .items_center()
                            .gap_1p5()
                            .children(d.tarjeta.map(|t| punto(self.color_cuenta(t))))
                            .child(titulo(nombre)),
                    )
                    .child(nota(detalle))
                    .children(cuotas)
                    .child(div().text_xs().text_color(rgb(color)).child(cuando)),
            )
            .child(
                div()
                    .flex()
                    .flex_col()
                    .items_end()
                    .child(titulo(formatear(if saldada { d.monto } else { restante })))
                    .when(!saldada && restante < d.monto, |c| {
                        c.child(nota(format!("de {}", formatear(d.monto))))
                    }),
            )
            .when(!saldada && self.deudas.pagando != Some(id), |fila| {
                fila.child(
                    boton(SharedString::from(format!("pagar-{id}")), "Pagar").on_click(
                        cx.listener(move |this, _, window, cx| {
                            let info = this.libro.deudas.iter().find(|d| d.id == id).map(|d| {
                                let cuenta_dueno = d
                                    .tarjeta
                                    .and_then(|t| this.libro.cuenta(t))
                                    .and_then(|t| {
                                        this.libro
                                            .cuentas_con_saldo()
                                            .find(|c| c.dueno == t.dueno)
                                            .map(|c| c.id)
                                    });
                                (d.a_pagar_ahora(), cuenta_dueno)
                            });
                            if let Some((resto, cuenta_dueno)) = info {
                                this.deudas.pagando = Some(id);
                                if let Some(c) = cuenta_dueno {
                                    this.deudas.pago_de = Some(c);
                                }
                                poner(&this.deudas.pago, dinero::para_editar(resto), window, cx);
                                this.aviso = None;
                                cx.notify();
                            }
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
                .child(campo_plata(&self.deudas.pago).max_w(px(180.0)))
                .child(nota("sale de"))
                .child(self.selector_cuenta(
                    "pago",
                    self.con_saldo_o(self.deudas.pago_de),
                    |this, c| this.deudas.pago_de = Some(c),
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
                        self.libro.etiqueta(p.de)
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
                    .child(formatear(self.cache.deuda_total)),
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

        let mut opciones_entrada: Vec<(Option<u64>, String, Option<u32>)> = vec![(None, "No".into(), None)];
        opciones_entrada.extend(self.libro.cuentas_con_saldo().map(|c| {
            (Some(c.id), self.libro.etiqueta(c.id), Some(Self::color(c.dueno)))
        }));
        let selector_entrada = div().flex().flex_wrap().gap_1p5().children(
            opciones_entrada.into_iter().map(|(valor, nombre, color)| {
                pastilla(
                    SharedString::from(format!("entra-{valor:?}")),
                    nombre,
                    color,
                    f.entro_a == valor,
                )
                .on_click(cx.listener(move |this, _, _, cx| {
                    this.deudas.entro_a = valor;
                    cx.notify();
                }))
            }),
        );
        let selector_cuotas = selector().children(
            [(false, "Un solo pago"), (true, "En cuotas")].map(|(valor, nombre)| {
                opcion(nombre, nombre, f.en_cuotas == valor).on_click(cx.listener(
                    move |this, _, _, cx| {
                        this.deudas.en_cuotas = valor;
                        cx.notify();
                    },
                ))
            }),
        );
        let total_cuotas = f.en_cuotas.then(|| {
            let texto_monto = texto(&f.monto, cx);
            if !texto_monto.is_empty() && dinero::parsear(&texto_monto).is_err() {
                return nota("monto no válido").text_color(rgb(ROJO));
            }
            let valor = dinero::parsear(&texto_monto).unwrap_or(0);
            let cuotas: u32 = texto(&f.cuotas, cx).parse().unwrap_or(0);
            if valor > 0 && (1..=MAX_CUOTAS).contains(&cuotas) {
                match valor.checked_mul(i64::from(cuotas)).filter(|&t| t <= MAXIMO) {
                    Some(total) => nota(format!("Total de las cuotas: {}", formatear(total))),
                    None => nota("Ese monto es demasiado grande").text_color(rgb(ROJO)),
                }
            } else {
                nota("Si recién empieza, la que pagan ahora es la 1. Si ya pagaron 3, es la 4.")
            }
        });

        let nueva = tarjeta()
            .child(titulo("Nueva deuda"))
            .child(nota(
                "Las compras con tarjeta o con plata prestada se agregan solas. Usá esto para otras deudas.",
            ))
            .child(
                div()
                    .flex()
                    .gap_2()
                    .child(campo_con_nombre("¿A quién?", &f.acreedor))
                    .child(campo_con_nombre("¿Por qué?", &f.motivo)),
            )
            .child(div().flex().child(selector_cuotas))
            .when(f.en_cuotas, |t| {
                t.child(
                    div()
                        .flex()
                        .gap_2()
                        .child(campo_con_nombre("¿Cuántas cuotas?", &f.cuotas))
                        .child(campo_con_nombre("¿Cuál pagan ahora?", &f.cuota_actual))
                        .child(campo_plata_con_nombre("¿Cuánto es cada una?", &f.monto))
                        .child(campo_con_nombre("¿Cuándo vence esa cuota?", &f.vence)),
                )
            })
            .when(!f.en_cuotas, |t| {
                t.child(
                    div()
                        .flex()
                        .gap_2()
                        .child(
                            campo_plata_con_nombre("Cuánto", &f.monto)
                                .child(vista_previa(&f.monto, cx)),
                        )
                        .child(campo_con_nombre("¿Cuándo pagar?", &f.vence)),
                )
            })
            .children(total_cuotas)
            .child(
                div()
                    .flex()
                    .items_end()
                    .justify_between()
                    .gap_2()
                    .child(div().when(!f.en_cuotas, |d| {
                        d.flex()
                            .flex_col()
                            .gap_1()
                            .child(nota("¿Les dieron la plata? Elegí a qué cuenta entró"))
                            .child(selector_entrada)
                    }))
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
