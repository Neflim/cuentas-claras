//! Las cuentas de cada uno, la plata que entra y el control de que no falte.

use super::piezas::*;
use super::*;
use crate::dinero::{self, formatear};
use crate::modelo::{Cuenta, TipoCuenta};
use chrono::NaiveDateTime;

pub(super) struct Formulario {
    ingreso_a: Option<u64>,
    tipo: TipoIngreso,
    monto: Entity<InputState>,
    detalle: Entity<InputState>,
    fecha: Entity<InputState>,
    contar_cuenta: Option<u64>,
    contado: Entity<InputState>,
    pase_de: Option<u64>,
    pase_a: Option<u64>,
    pase_monto: Entity<InputState>,
    /// El formulario de cuentas: cerrado, nueva (`None`) o cambiando una.
    cuenta_abierta: bool,
    cuenta_editando: Option<u64>,
    cuenta_nombre: Entity<InputState>,
    cuenta_tipo: TipoCuenta,
    cuenta_dueno: Persona,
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
        let pase_monto = entrada(subs, "0", CuentasApp::pasar, window, cx);
        let cuenta_nombre = entrada(
            subs,
            "Mercado Pago, Ualá, Visa…",
            CuentasApp::guardar_cuenta,
            window,
            cx,
        );
        let mut nueva = |ayuda| entrada(subs, ayuda, CuentasApp::ingresar, window, cx);
        Self {
            ingreso_a: None,
            tipo: TipoIngreso::Sueldo,
            monto: nueva("0"),
            detalle: nueva("opcional"),
            fecha: nueva("hoy"),
            contar_cuenta: None,
            contado,
            pase_de: None,
            pase_a: None,
            pase_monto,
            cuenta_abierta: false,
            cuenta_editando: None,
            cuenta_nombre,
            cuenta_tipo: TipoCuenta::Billetera,
            cuenta_dueno: Persona::Yo,
        }
    }

    pub(super) fn cerrar_cuenta(&mut self) {
        self.cuenta_abierta = false;
        self.cuenta_editando = None;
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
        let cuenta = self.con_saldo_o(f.ingreso_a);
        let tipo = f.tipo;
        let detalle = texto(&f.detalle, cx);
        let salio_bien = self.modificar(cx, |l| {
            l.agregar_ingreso(fecha, cuenta, tipo, monto, &detalle)?;
            Ok(format!("Anotado: {} ({})", formatear(monto), l.etiqueta(cuenta)))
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
        let cuenta = self.con_saldo_o(self.plata.contar_cuenta);
        let salio_bien = self.modificar(cx, |l| l.contar_plata(fechas::ahora(), cuenta, contado));
        if salio_bien {
            poner(&self.plata.contado, String::new(), window, cx);
        }
    }

    /// Adónde va un pase: la elegida, o la primera distinta de la de origen.
    fn pase_a(&self) -> u64 {
        let de = self.con_saldo_o(self.plata.pase_de);
        self.plata
            .pase_a
            .filter(|id| self.libro.cuentas_con_saldo().any(|c| c.id == *id))
            .or_else(|| self.libro.cuentas_con_saldo().map(|c| c.id).find(|id| *id != de))
            .unwrap_or(de)
    }

    fn pasar(&mut self, window: &mut Window, cx: &mut Context<Self>) {
        let monto = match dinero::parsear(&texto(&self.plata.pase_monto, cx)) {
            Ok(v) => v,
            Err(e) => return self.mostrar_error(e, cx),
        };
        let de = self.con_saldo_o(self.plata.pase_de);
        let a = self.pase_a();
        let salio_bien = self.modificar(cx, |l| {
            l.pasar_plata(fechas::ahora(), de, a, monto)?;
            Ok(format!(
                "Pasaste {} de {} a {}",
                formatear(monto),
                l.etiqueta(de),
                l.etiqueta(a)
            ))
        });
        if salio_bien {
            poner(&self.plata.pase_monto, String::new(), window, cx);
        }
    }

    fn abrir_cuenta(&mut self, id: Option<u64>, window: &mut Window, cx: &mut Context<Self>) {
        let cuenta = id.and_then(|id| self.libro.cuenta(id)).cloned();
        let f = &mut self.plata;
        f.cuenta_abierta = true;
        f.cuenta_editando = id;
        f.cuenta_tipo = cuenta.as_ref().map_or(TipoCuenta::Billetera, |c| c.tipo);
        f.cuenta_dueno = cuenta.as_ref().map_or(Persona::Yo, |c| c.dueno);
        let nombre = cuenta.map(|c| c.nombre).unwrap_or_default();
        poner(&self.plata.cuenta_nombre, nombre, window, cx);
        self.plata
            .cuenta_nombre
            .update(cx, |c, cx| c.focus(window, cx));
        self.aviso = None;
        cx.notify();
    }

    fn guardar_cuenta(&mut self, window: &mut Window, cx: &mut Context<Self>) {
        let f = &self.plata;
        if !f.cuenta_abierta {
            return;
        }
        let nombre = texto(&f.cuenta_nombre, cx);
        let (editando, tipo, dueno) = (f.cuenta_editando, f.cuenta_tipo, f.cuenta_dueno);
        let salio_bien = self.modificar(cx, |l| match editando {
            Some(id) => {
                l.cambiar_cuenta(id, &nombre, tipo, dueno)?;
                Ok("Cuenta guardada".into())
            }
            None => {
                l.agregar_cuenta(&nombre, tipo, dueno)?;
                Ok(format!("Cuenta agregada: {nombre}"))
            }
        });
        if salio_bien {
            self.plata.cerrar_cuenta();
            poner(&self.plata.cuenta_nombre, String::new(), window, cx);
        }
    }

    fn fila_cuenta(&self, c: &Cuenta, cx: &mut Context<Self>) -> Div {
        let id = c.id;
        let (cuanto, color) = if c.es_tarjeta() {
            match self.libro.deuda_de_tarjeta(id) {
                0 => ("Sin deuda".to_string(), GRIS),
                d => (format!("Deben {}", formatear(d)), AMBAR),
            }
        } else if self.libro.tiene_plata_cargada(id) {
            let saldo = self.saldo_cuenta(id);
            (formatear(saldo), if saldo < 0 { ROJO } else { TEXTO })
        } else {
            ("sin cargar".to_string(), GRIS)
        };
        div()
            .flex()
            .items_center()
            .gap_2()
            .child(div().flex_1().min_w_0().text_sm().child(c.nombre.clone()))
            .when(c.es_tarjeta(), |d| d.child(nota("tarjeta")))
            .child(
                div()
                    .text_sm()
                    .font_weight(FontWeight::SEMIBOLD)
                    .text_color(rgb(color))
                    .child(cuanto),
            )
            .child(
                boton_icono(SharedString::from(format!("cuenta-{id}")), LAPIZ).on_click(
                    cx.listener(move |this, _, window, cx| {
                        this.abrir_cuenta(Some(id), window, cx)
                    }),
                ),
            )
    }

    fn formulario_cuenta(&self, cx: &mut Context<Self>) -> Div {
        let f = &self.plata;
        let tipos = div().flex().flex_wrap().gap_1p5().children(TipoCuenta::TODOS.map(|t| {
            pastilla(t.etiqueta(), t.etiqueta(), None, f.cuenta_tipo == t).on_click(cx.listener(
                move |this, _, _, cx| {
                    this.plata.cuenta_tipo = t;
                    cx.notify();
                },
            ))
        }));
        let duenos = self.selector_persona(
            "dueno",
            f.cuenta_dueno,
            |this, p| this.plata.cuenta_dueno = p,
            cx,
        );
        tarjeta()
            .child(titulo(if f.cuenta_editando.is_some() {
                "Cambiar cuenta"
            } else {
                "Nueva cuenta"
            }))
            .child(
                div()
                    .flex()
                    .items_end()
                    .gap_2()
                    .child(campo_con_nombre("Nombre", &f.cuenta_nombre))
                    .child(div().flex().flex_col().gap_1().child(nota("¿De quién?")).child(duenos)),
            )
            .child(tipos)
            .when(f.cuenta_tipo == TipoCuenta::Tarjeta, |d| {
                d.child(nota(
                    "Lo que se compre con la tarjeta queda en Deudas, en las cuotas que elijan.",
                ))
            })
            .child(
                div()
                    .flex()
                    .justify_end()
                    .items_center()
                    .gap_2()
                    .child(boton("cancelar-cuenta", "Cancelar").on_click(cx.listener(
                        |this, _, _, cx| {
                            this.plata.cerrar_cuenta();
                            cx.notify();
                        },
                    )))
                    .children(
                        f.cuenta_editando
                            .map(|id| self.boton_borrar(Borrable::Cuenta(id), cx)),
                    )
                    .child(
                        boton_principal("guardar-cuenta", "Guardar")
                            .on_click(cx.listener(|this, _, window, cx| this.guardar_cuenta(window, cx))),
                    ),
            )
    }

    pub(super) fn vista_plata(&self, cx: &mut Context<Self>) -> impl IntoElement {
        let f = &self.plata;

        let saldos = div().flex().gap_2().children([Persona::Ella, Persona::Yo].map(|p| {
            let cargada = self.libro.persona_cargada(p);
            let saldo = self.saldo_persona(p);
            let mut cuentas: Vec<&Cuenta> = self
                .libro
                .cuentas
                .iter()
                .filter(|c| c.dueno == p)
                .collect();
            // Primero las que tienen saldo; las tarjetas al final.
            cuentas.sort_by_key(|c| c.es_tarjeta());
            tarjeta()
                .flex_1()
                .gap_2()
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
                .children(cuentas.into_iter().map(|c| self.fila_cuenta(c, cx)))
        }));

        let cuentas = if f.cuenta_abierta {
            self.formulario_cuenta(cx)
        } else {
            div().flex().child(
                boton("agregar-cuenta", "+ Agregar cuenta").on_click(
                    cx.listener(|this, _, window, cx| this.abrir_cuenta(None, window, cx)),
                ),
            )
        };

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
            .child(div().flex().child(selector_tipo))
            .child(nota("Entró a"))
            .child(self.selector_cuenta(
                "ingreso",
                self.con_saldo_o(f.ingreso_a),
                |this, c| this.plata.ingreso_a = Some(c),
                cx,
            ))
            .child(
                div()
                    .flex()
                    .gap_2()
                    .child(
                        campo_plata_con_nombre("Cuánto", &f.monto)
                            .child(vista_previa(&f.monto, cx)),
                    )
                    .child(campo_con_nombre("Nota", &f.detalle))
                    .child(campo_con_nombre("Fecha", &f.fecha)),
            )
            .child(
                div().flex().justify_end().child(
                    boton_principal("anotar-ingreso", "Anotar ingreso")
                        .on_click(cx.listener(|this, _, window, cx| this.ingresar(window, cx))),
                ),
            );

        let pase = tarjeta()
            .child(titulo("Pasar plata"))
            .child(nota(
                "Sacaron del cajero, cargaron la billetera, se pasaron plata entre ustedes… \
                 No cuenta como gasto.",
            ))
            .child(nota("De"))
            .child(self.selector_cuenta(
                "pase-de",
                self.con_saldo_o(f.pase_de),
                |this, c| this.plata.pase_de = Some(c),
                cx,
            ))
            .child(nota("A"))
            .child(self.selector_cuenta(
                "pase-a",
                self.pase_a(),
                |this, c| this.plata.pase_a = Some(c),
                cx,
            ))
            .child(
                div()
                    .flex()
                    .items_center()
                    .gap_2()
                    .child(campo_plata(&f.pase_monto).max_w(px(220.0)))
                    .child(vista_previa(&f.pase_monto, cx))
                    .child(div().flex_1())
                    .child(
                        boton("pasar", "Pasar")
                            .on_click(cx.listener(|this, _, window, cx| this.pasar(window, cx))),
                    ),
            );

        let contar_cuenta = self.con_saldo_o(f.contar_cuenta);
        let segun_app = self.saldo_cuenta(contar_cuenta);
        let escrito_contado = texto(&f.contado, cx);
        let sin_inicio = !self.libro.tiene_punto_de_partida(contar_cuenta);
        let diferencia = if escrito_contado.is_empty() {
            if sin_inicio && !self.libro.tiene_plata_cargada(contar_cuenta) {
                "La primera vez, lo que escribas queda como saldo inicial.".to_string()
            } else {
                format!("Según la app tiene que haber {}", formatear(segun_app))
            }
        } else {
            match dinero::parsear(&escrito_contado) {
                Err(e) => e,
                Ok(c) if c == segun_app => format!("Cuadra justo: {}", formatear(c)),
                Ok(c) if c > segun_app && sin_inicio => {
                    format!("Queda como saldo inicial: ahora hay {}", formatear(c))
                }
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
            }
        };

        let control = tarjeta()
            .child(titulo("¿Cuadra la plata?"))
            .child(nota(
                "Contá lo que hay de verdad. Si falta, queda anotado como plata perdida.",
            ))
            .child(self.selector_cuenta(
                "contar",
                contar_cuenta,
                |this, c| this.plata.contar_cuenta = Some(c),
                cx,
            ))
            .child(
                div()
                    .flex()
                    .items_center()
                    .gap_2()
                    .child(campo_plata(&f.contado))
                    .child(
                        boton("contar-plata", "Guardar")
                            .on_click(cx.listener(|this, _, window, cx| this.contar(window, cx))),
                    ),
            )
            .child(nota(diferencia));

        let varias = self.libro.cuentas_con_saldo().count() > 1;
        let columna = div()
            .child(saldos)
            .child(cuentas)
            .children(self.render_aviso())
            .child(nuevo_ingreso)
            .when(varias, |d| d.child(pase))
            .child(control)
            .child(titulo("Movimientos").pt_2())
            .children(self.movimientos(cx));

        pagina("plata-scroll", columna)
    }

    /// Ingresos, pases y diferencias de caja, del más nuevo al más viejo.
    fn movimientos(&self, cx: &mut Context<Self>) -> Vec<Div> {
        let libro = &self.libro;
        // Fecha, qué se borra, color, nombre, dónde, monto, color del monto.
        type Fila = (NaiveDateTime, Borrable, u32, String, String, i64, u32);
        let entra_o_falta = |m: i64| if m < 0 { ROJO } else { VERDE };
        let mut lista: Vec<Fila> = libro
            .ingresos
            .iter()
            .map(|i| {
                let mut nombre = i.tipo.etiqueta().to_string();
                if !i.nota.is_empty() {
                    nombre = format!("{nombre} · {}", i.nota);
                }
                (
                    i.fecha,
                    Borrable::Ingreso(i.id),
                    self.color_cuenta(i.cuenta),
                    nombre,
                    libro.etiqueta(i.cuenta),
                    i.monto,
                    entra_o_falta(i.monto),
                )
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
                    self.color_cuenta(a.cuenta),
                    nombre.to_string(),
                    libro.etiqueta(a.cuenta),
                    a.monto,
                    entra_o_falta(a.monto),
                )
            }))
            .chain(libro.pases.iter().map(|p| {
                (
                    p.fecha,
                    Borrable::Pase(p.id),
                    self.color_cuenta(p.a),
                    "Pase".to_string(),
                    format!("{} → {}", libro.etiqueta(p.de), libro.etiqueta(p.a)),
                    p.monto,
                    GRIS,
                )
            }))
            .collect();
        lista.sort_by_key(|m| std::cmp::Reverse(m.0));

        if lista.is_empty() {
            return vec![nota("Todavía no hay movimientos.")];
        }
        lista
            .into_iter()
            .take(60)
            .map(|(fecha, que, color, nombre, donde, monto, color_monto)| {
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
                    .child(punto(color))
                    .child(
                        div()
                            .flex_1()
                            .min_w_0()
                            .child(div().text_sm().child(nombre))
                            .child(nota(format!("{} · {donde}", fechas::corta(fecha.date())))),
                    )
                    .child(
                        div()
                            .text_sm()
                            .text_color(rgb(color_monto))
                            .child(formatear(monto)),
                    )
                    .child(self.boton_borrar(que, cx))
            })
            .collect()
    }
}
