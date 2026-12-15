//! Ventana principal: anotar una compra a mano.

use super::piezas::*;
use super::*;
use crate::dinero::{self, formatear};
use crate::modelo::{DatosGasto, Gasto};
use chrono::NaiveDate;

/// De dónde salió una parte de la plata.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub(super) enum Fuente {
    Cuenta(u64),
    Prestada,
}

/// Una parte de lo que se pagó: de dónde y cuánto.
pub(super) struct ParteForm {
    pub(super) fuente: Fuente,
    monto: Entity<InputState>,
    /// Se libera automáticamente cuando esta parte se quita del formulario.
    _sub: Subscription,
}

pub(super) struct Formulario {
    detalle: Entity<InputState>,
    lugar: Entity<InputState>,
    /// Casi siempre una sola; con «+ Otra» se suman más.
    pub(super) partes: Vec<ParteForm>,
    cuotas: Entity<InputState>,
    acreedor: Entity<InputState>,
    vence: Entity<InputState>,
    fecha: Entity<InputState>,
    hora: Entity<InputState>,
    /// Gasto que se está corrigiendo, si hay uno.
    pub(super) editando: Option<u64>,
}

impl Formulario {
    pub(super) fn new(
        subs: &mut Vec<Subscription>,
        fuente: Fuente,
        window: &mut Window,
        cx: &mut Context<CuentasApp>,
    ) -> Self {
        let (monto, sub) = entrada_con_sub("0", CuentasApp::anotar, window, cx);
        let mut nueva = |ayuda| entrada(subs, ayuda, CuentasApp::anotar, window, cx);
        Self {
            detalle: nueva("¿Qué compraste?"),
            lugar: nueva("¿Dónde?"),
            partes: vec![ParteForm {
                fuente,
                monto,
                _sub: sub,
            }],
            cuotas: nueva("1"),
            acreedor: nueva("Nombre"),
            vence: nueva("día/mes (opcional)"),
            fecha: nueva("hoy"),
            hora: nueva("ahora"),
            editando: None,
        }
    }

    pub(super) fn enfocar(&self, window: &mut Window, cx: &mut Context<CuentasApp>) {
        self.detalle.update(cx, |c, cx| c.focus(window, cx));
    }
}

impl CuentasApp {
    fn nueva_parte(&mut self, fuente: Fuente, monto: String, window: &mut Window, cx: &mut Context<Self>) {
        let (campo, sub) = entrada_con_sub("0", Self::anotar, window, cx);
        poner(&campo, monto, window, cx);
        self.gasto.partes.push(ParteForm {
            fuente,
            monto: campo,
            _sub: sub,
        });
    }

    fn agregar_parte(&mut self, window: &mut Window, cx: &mut Context<Self>) {
        // La segunda parte arranca en otra cuenta, que es lo más probable.
        let usadas: Vec<Fuente> = self.gasto.partes.iter().map(|p| p.fuente).collect();
        let fuente = self
            .libro
            .cuentas_con_saldo()
            .map(|c| Fuente::Cuenta(c.id))
            .find(|f| !usadas.contains(f))
            .unwrap_or(Fuente::Prestada);
        self.nueva_parte(fuente, String::new(), window, cx);
        cx.notify();
    }

    pub(super) fn limpiar_gasto(&mut self, window: &mut Window, cx: &mut Context<Self>) {
        let f = &mut self.gasto;
        f.editando = None;
        f.partes.truncate(1);
        for campo in [
            &f.detalle, &f.lugar, &f.partes[0].monto, &f.cuotas, &f.acreedor, &f.vence, &f.fecha,
            &f.hora,
        ] {
            poner(campo, String::new(), window, cx);
        }
        self.gasto.enfocar(window, cx);
    }

    /// Lee el formulario. La fecha y la hora vacías significan «ahora» (o las
    /// que ya tenía el gasto, si se está corrigiendo).
    fn leer_gasto(&self, cx: &App) -> Result<DatosGasto, String> {
        let f = &self.gasto;
        let anterior = f
            .editando
            .and_then(|id| self.libro.gastos.iter().find(|g| g.id == id))
            .map(|g| g.fecha);
        let base = anterior.unwrap_or_else(fechas::ahora);
        let dia =
            fechas::parsear_fecha(&texto(&f.fecha, cx), fechas::hoy())?.unwrap_or(base.date());
        let hora = fechas::parsear_hora(&texto(&f.hora, cx))?.unwrap_or(base.time());

        let mut salio = Vec::new();
        let mut prestado = 0;
        for parte in &f.partes {
            let monto = dinero::parsear(&texto(&parte.monto, cx))?;
            match parte.fuente {
                Fuente::Cuenta(id) => salio.push((id, monto)),
                Fuente::Prestada => prestado += monto,
            }
        }
        let con_tarjeta = salio
            .iter()
            .any(|(id, monto)| *monto > 0 && self.libro.cuenta(*id).is_some_and(|c| c.es_tarjeta()));
        // Sin tarjeta ni plata prestada esos campos están ocultos: no tienen que frenar el guardado.
        let financia = con_tarjeta || prestado > 0;
        let (cuotas, vence) = if financia {
            let escrito = texto(&f.cuotas, cx);
            let cuotas = if escrito.is_empty() {
                1
            } else {
                escrito
                    .parse()
                    .map_err(|_| "Escribí cuántas cuotas son, en números".to_string())?
            };
            (cuotas, fechas::parsear_vencimiento(&texto(&f.vence, cx), fechas::hoy())?)
        } else {
            (1, None)
        };
        Ok(DatosGasto {
            fecha: dia.and_time(hora),
            detalle: texto(&f.detalle, cx),
            lugar: texto(&f.lugar, cx),
            salio,
            prestado,
            acreedor: if con_tarjeta {
                String::new()
            } else {
                texto(&f.acreedor, cx)
            },
            vence,
            cuotas,
        })
    }

    fn anotar(&mut self, window: &mut Window, cx: &mut Context<Self>) {
        let datos = match self.leer_gasto(cx) {
            Ok(d) => d,
            Err(e) => return self.mostrar_error(e, cx),
        };
        let editando = self.gasto.editando;
        let mut cuentas: Vec<u64> = Vec::new();
        for &(id, monto) in &datos.salio {
            if monto > 0 && !cuentas.contains(&id) {
                cuentas.push(id);
            }
        }
        let salio_bien = self.modificar(cx, |libro| {
            let total = datos
                .salio
                .iter()
                .fold(datos.prestado, |acc, p| acc.saturating_add(p.1));
            let id = libro.guardar_gasto(editando, datos)?;
            let mut mensaje = if editando.is_some() {
                format!("Cambios guardados ({})", formatear(total))
            } else {
                format!("Anotado: {}", formatear(total))
            };
            if let Some(d) = libro.deudas.iter().find(|d| d.gasto_id == Some(id))
                && d.en_cuotas()
            {
                mensaje.push_str(&format!(
                    ", en {} cuotas de {}",
                    d.cuotas,
                    formatear(d.valor_cuota())
                ));
            }
            // Solo se avisa si hay plata cargada: sin eso el saldo no dice nada.
            for c in cuentas {
                let saldo = libro.saldo(c);
                if saldo < 0 && libro.tiene_plata_cargada(c) {
                    mensaje.push_str(&format!(
                        ". Ojo, saldo en rojo ({}: {})",
                        libro.etiqueta(c),
                        formatear(saldo)
                    ));
                }
            }
            Ok(mensaje)
        });
        if salio_bien {
            self.limpiar_gasto(window, cx);
        }
    }

    pub(super) fn editar_gasto(&mut self, id: u64, window: &mut Window, cx: &mut Context<Self>) {
        let Some(g) = self.libro.gastos.iter().find(|g| g.id == id).cloned() else {
            return;
        };
        let deuda = self
            .libro
            .deudas
            .iter()
            .find(|d| d.gasto_id == Some(id))
            .cloned();

        // Las partes del formulario, igual que en el gasto.
        let mut partes: Vec<(Fuente, String)> = g
            .salio
            .iter()
            .map(|p| (Fuente::Cuenta(p.cuenta), dinero::para_editar(p.monto)))
            .collect();
        if g.prestado > 0 {
            partes.push((Fuente::Prestada, dinero::para_editar(g.prestado)));
        }
        self.gasto.partes.clear();
        for (fuente, monto) in partes {
            self.nueva_parte(fuente, monto, window, cx);
        }
        if self.gasto.partes.is_empty() {
            let fuente = Fuente::Cuenta(self.con_saldo_o(None));
            self.nueva_parte(fuente, String::new(), window, cx);
        }

        let f = &self.gasto;
        let acreedor = deuda
            .as_ref()
            .filter(|d| d.tarjeta.is_none())
            .map(|d| d.acreedor.clone())
            .unwrap_or_default();
        let cuotas = deuda
            .as_ref()
            .filter(|d| d.en_cuotas())
            .map(|d| d.cuotas.to_string())
            .unwrap_or_default();
        let vence = deuda
            .as_ref()
            .and_then(|d| d.vence)
            .map(fechas::completa)
            .unwrap_or_default();
        let valores = [
            (&f.detalle, g.detalle),
            (&f.lugar, g.lugar),
            (&f.acreedor, acreedor),
            (&f.cuotas, cuotas),
            (&f.vence, vence),
            (&f.fecha, fechas::completa(g.fecha.date())),
            (&f.hora, g.fecha.format("%H:%M").to_string()),
        ];
        for (campo, valor) in valores {
            poner(campo, valor, window, cx);
        }
        self.gasto.editando = Some(id);
        self.ir_a(Vista::Anotar, cx);
        self.gasto.enfocar(window, cx);
    }

    /// Una compra en una lista, con sus botones de corregir y borrar.
    pub(super) fn fila_gasto(&self, g: &Gasto, cx: &mut Context<Self>) -> Div {
        let id = g.id;
        let mut cuando = format!(
            "{} {}",
            fechas::corta(g.fecha.date()),
            g.fecha.format("%H:%M")
        );
        if !g.lugar.is_empty() {
            cuando.push_str(&format!(" · {}", g.lugar));
        }
        let deuda = self.deuda_de_gasto(id);
        let en_cuotas = deuda
            .filter(|d| d.en_cuotas())
            .map(|d| format!(" · {} cuotas", d.cuotas))
            .unwrap_or_default();
        let mut partes: Vec<(u32, String)> = g
            .salio
            .iter()
            .map(|p| {
                let extra = if self.libro.cuenta(p.cuenta).is_some_and(|c| c.es_tarjeta()) {
                    en_cuotas.as_str()
                } else {
                    ""
                };
                (
                    self.color_cuenta(p.cuenta),
                    format!("{} {}{extra}", self.libro.etiqueta(p.cuenta), formatear(p.monto)),
                )
            })
            .collect();
        if g.prestado > 0 {
            let acreedor = deuda.map(|d| d.acreedor.clone()).unwrap_or_default();
            partes.push((
                AMBAR,
                format!("Prestada ({acreedor}) {}{en_cuotas}", formatear(g.prestado)),
            ));
        }

        div()
            .flex()
            .items_center()
            .gap_3()
            .px_3p5()
            .py_2p5()
            .rounded_xl()
            .bg(rgb(PANEL))
            .border_1()
            .border_color(rgb(0x222222))
            .child(
                div()
                    .flex_1()
                    .min_w_0()
                    .flex()
                    .flex_col()
                    .gap_1()
                    .child(div().text_sm().child(g.detalle.clone()))
                    .child(nota(cuando))
                    .child(
                        div()
                            .flex()
                            .flex_wrap()
                            .gap_1p5()
                            .children(partes.into_iter().map(|(color, t)| chip(color, t))),
                    ),
            )
            .child(
                div()
                    .text_sm()
                    .font_weight(FontWeight::SEMIBOLD)
                    .child(formatear(g.total())),
            )
            .child(
                boton_icono(SharedString::from(format!("editar-{id}")), LAPIZ).on_click(
                    cx.listener(move |this, _, window, cx| this.editar_gasto(id, window, cx)),
                ),
            )
            .child(self.boton_borrar(Borrable::Gasto(id), cx))
    }

    fn barra_de_saldos(&self) -> Div {
        let libro = &self.libro;
        let mut barra = div().flex().flex_wrap().justify_center().gap_2().children(
            [Persona::Ella, Persona::Yo].map(|p| {
                let cargada = libro.persona_cargada(p);
                let saldo = self.saldo_persona(p);
                let cuanto = if cargada {
                    formatear(saldo)
                } else {
                    "sin cargar".into()
                };
                chip(Self::color(p), format!("{}: {cuanto}", libro.nombre(p)))
                    .when(cargada && saldo < 0, |c| c.text_color(rgb(ROJO)))
            }),
        );
        let deuda = self.cache.deuda_total;
        if deuda > 0 {
            barra = barra.child(chip(AMBAR, format!("Deben {}", formatear(deuda))));
        }
        barra
    }

    /// Las pastillas para elegir de dónde salió una parte: cuentas, tarjetas y «Prestada».
    fn selector_fuente(&self, indice: usize, elegida: Fuente, cx: &mut Context<Self>) -> Div {
        let mut opciones: Vec<(Fuente, String, u32)> = self
            .libro
            .cuentas
            .iter()
            .map(|c| (Fuente::Cuenta(c.id), self.libro.etiqueta(c.id), Self::color(c.dueno)))
            .collect();
        opciones.push((Fuente::Prestada, "Prestada".into(), AMBAR));
        div().flex().flex_wrap().gap_1p5().children(opciones.into_iter().map(
            |(fuente, nombre, color)| {
                pastilla(
                    SharedString::from(format!("fuente-{indice}-{fuente:?}")),
                    nombre,
                    Some(color),
                    fuente == elegida,
                )
                .on_click(cx.listener(move |this, _, _, cx| {
                    if let Some(p) = this.gasto.partes.get_mut(indice) {
                        p.fuente = fuente;
                    }
                    cx.notify();
                }))
            },
        ))
    }

    pub(super) fn vista_anotar(&self, cx: &mut Context<Self>) -> impl IntoElement {
        let f = &self.gasto;
        let hoy: NaiveDate = fechas::hoy();

        let total: i64 = f
            .partes
            .iter()
            .filter_map(|p| dinero::parsear(&texto(&p.monto, cx)).ok())
            .fold(0i64, i64::saturating_add);
        let con_tarjeta = f.partes.iter().find_map(|p| match p.fuente {
            Fuente::Cuenta(id) => self.libro.cuenta(id).filter(|c| c.es_tarjeta()),
            Fuente::Prestada => None,
        });
        let prestada = f.partes.iter().any(|p| p.fuente == Fuente::Prestada);

        let partes: Vec<Div> = f
            .partes
            .iter()
            .enumerate()
            .map(|(i, parte)| {
                div()
                    .flex()
                    .flex_col()
                    .gap_2()
                    .when(i > 0, |d| {
                        d.pt_2().border_t_1().border_color(rgb(BORDE)).child(
                            div()
                                .flex()
                                .items_center()
                                .justify_between()
                                .child(nota("Y otra parte de"))
                                .child(
                                    boton_icono(SharedString::from(format!("quitar-{i}")), TACHO)
                                        .on_click(cx.listener(move |this, _, _, cx| {
                                            if this.gasto.partes.len() > 1 {
                                                this.gasto.partes.remove(i);
                                            }
                                            cx.notify();
                                        })),
                                ),
                        )
                    })
                    .child(self.selector_fuente(i, parte.fuente, cx))
                    .child(
                        div()
                            .flex()
                            .items_center()
                            .gap_3()
                            .child(campo_plata(&parte.monto).max_w(px(220.0)))
                            .child(vista_previa(&parte.monto, cx)),
                    )
            })
            .collect();

        let financiacion = (con_tarjeta.is_some() || prestada).then(|| {
            div()
                .flex()
                .gap_2()
                .when(con_tarjeta.is_none(), |d| {
                    d.child(campo_con_nombre("¿Quién te prestó?", &f.acreedor))
                })
                .child(campo_con_nombre("Cuotas", &f.cuotas).max_w(px(90.0)))
                .child(campo_con_nombre(
                    if con_tarjeta.is_some() {
                        "¿Cuándo vence la primera cuota?"
                    } else {
                        "¿Cuándo hay que devolver?"
                    },
                    &f.vence,
                ))
        });

        let formulario = tarjeta()
            .child(titulo("¿De dónde salió la plata?"))
            .children(partes)
            .child(
                div().flex().child(
                    boton("otra-parte", "+ Pagué una parte con otra cuenta").on_click(
                        cx.listener(|this, _, window, cx| this.agregar_parte(window, cx)),
                    ),
                ),
            )
            .children(financiacion)
            .child(
                div()
                    .flex()
                    .gap_2()
                    .child(campo_con_nombre("Fecha (día/mes)", &f.fecha))
                    .child(campo_con_nombre("Hora", &f.hora)),
            )
            .child(
                div()
                    .flex()
                    .items_center()
                    .justify_between()
                    .gap_2()
                    .child(
                        div()
                            .text_lg()
                            .font_weight(FontWeight::SEMIBOLD)
                            .child(format!("Total {}", formatear(total))),
                    )
                    .child(
                        div()
                            .flex()
                            .gap_2()
                            .when(f.editando.is_some(), |d| {
                                d.child(boton("cancelar-edicion", "Cancelar").on_click(
                                    cx.listener(|this, _, window, cx| {
                                        this.limpiar_gasto(window, cx);
                                        this.aviso = None;
                                        cx.notify();
                                    }),
                                ))
                            })
                            .child(
                                boton_principal(
                                    "anotar-gasto",
                                    if f.editando.is_some() {
                                        "Guardar cambios"
                                    } else {
                                        "Anotar gasto"
                                    },
                                )
                                .on_click(
                                    cx.listener(|this, _, window, cx| this.anotar(window, cx)),
                                ),
                            ),
                    ),
            );

        let mut de_hoy: Vec<&Gasto> = self
            .libro
            .gastos
            .iter()
            .filter(|g| g.fecha.date() == hoy)
            .collect();
        de_hoy.sort_by_key(|g| std::cmp::Reverse(g.fecha));
        let gastado_hoy: i64 = de_hoy.iter().map(|g| g.total()).sum();
        let filas: Vec<Div> = de_hoy.iter().map(|g| self.fila_gasto(g, cx)).collect();

        let sin_cargar =
            !self.libro.persona_cargada(Persona::Ella) && !self.libro.persona_cargada(Persona::Yo);
        let columna = div()
            .child(self.barra_de_saldos())
            .when(sin_cargar, |d| {
                d.child(
                    nota(
                        "Para ver cuánto les queda, cargá en «Plata» cuánto tienen hoy y agreguen \
                         sus cuentas (Mercado Pago, banco, tarjeta…).",
                    )
                    .text_center(),
                )
            })
            .child(campo_grande(CARRITO, &f.detalle))
            .child(campo_grande(LUGAR, &f.lugar))
            .child(formulario)
            .children(self.render_aviso())
            .child(
                div()
                    .pt_2()
                    .flex()
                    .justify_between()
                    .child(titulo(format!("Hoy, {}", fechas::corta(hoy))))
                    .child(titulo(formatear(gastado_hoy))),
            )
            .when(filas.is_empty(), |d| {
                d.child(nota("Todavía no anotaste nada hoy."))
            })
            .children(filas);

        pagina("anotar-scroll", columna)
    }
}
