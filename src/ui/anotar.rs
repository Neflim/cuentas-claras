//! Ventana principal: anotar una compra a mano.

use super::piezas::*;
use super::*;
use crate::dinero::{self, formatear};
use crate::modelo::{DatosGasto, Gasto};
use chrono::NaiveDate;

pub(super) struct Formulario {
    detalle: Entity<InputState>,
    lugar: Entity<InputState>,
    de_ella: Entity<InputState>,
    mio: Entity<InputState>,
    prestado: Entity<InputState>,
    acreedor: Entity<InputState>,
    vence: Entity<InputState>,
    fecha: Entity<InputState>,
    hora: Entity<InputState>,
    /// Gasto que se está corrigiendo, si hay uno.
    editando: Option<u64>,
}

impl Formulario {
    pub(super) fn new(
        subs: &mut Vec<Subscription>,
        window: &mut Window,
        cx: &mut Context<CuentasApp>,
    ) -> Self {
        let mut nueva = |ayuda| entrada(subs, ayuda, CuentasApp::anotar, window, cx);
        Self {
            detalle: nueva("¿Qué compraste?"),
            lugar: nueva("¿Dónde?"),
            de_ella: nueva("0"),
            mio: nueva("0"),
            prestado: nueva("0"),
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

    fn campos(&self) -> [&Entity<InputState>; 9] {
        [
            &self.detalle,
            &self.lugar,
            &self.de_ella,
            &self.mio,
            &self.prestado,
            &self.acreedor,
            &self.vence,
            &self.fecha,
            &self.hora,
        ]
    }
}

impl CuentasApp {
    fn limpiar_gasto(&mut self, window: &mut Window, cx: &mut Context<Self>) {
        self.gasto.editando = None;
        for campo in self.gasto.campos() {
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
        let prestado = dinero::parsear(&texto(&f.prestado, cx))?;
        // Sin plata prestada el campo está oculto: no tiene que frenar el guardado.
        let vence = if prestado > 0 {
            fechas::parsear_vencimiento(&texto(&f.vence, cx), fechas::hoy())?
        } else {
            None
        };
        Ok(DatosGasto {
            fecha: dia.and_time(hora),
            detalle: texto(&f.detalle, cx),
            lugar: texto(&f.lugar, cx),
            de_ella: dinero::parsear(&texto(&f.de_ella, cx))?,
            mio: dinero::parsear(&texto(&f.mio, cx))?,
            prestado,
            acreedor: texto(&f.acreedor, cx),
            vence,
        })
    }

    fn anotar(&mut self, window: &mut Window, cx: &mut Context<Self>) {
        let datos = match self.leer_gasto(cx) {
            Ok(d) => d,
            Err(e) => return self.mostrar_error(e, cx),
        };
        let editando = self.gasto.editando;
        let salio_bien = self.modificar(cx, |libro| {
            let total = datos.de_ella + datos.mio + datos.prestado;
            libro.guardar_gasto(editando, datos)?;
            let mut mensaje = if editando.is_some() {
                format!("Cambios guardados ({})", formatear(total))
            } else {
                format!("Anotado: {}", formatear(total))
            };
            // Solo se avisa si hay ingresos cargados: sin ellos el saldo no dice nada.
            for persona in [Persona::Ella, Persona::Yo] {
                let saldo = libro.saldo(persona);
                if saldo < 0 && libro.tiene_plata_cargada(persona) {
                    mensaje.push_str(&format!(
                        ". Ojo, saldo en rojo ({}: {})",
                        libro.nombre(persona),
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
        let deuda = self.libro.deudas.iter().find(|d| d.gasto_id == Some(id));
        let acreedor = deuda.map(|d| d.acreedor.clone()).unwrap_or_default();
        let vence = deuda
            .and_then(|d| d.vence)
            .map(fechas::completa)
            .unwrap_or_default();
        let valores = [
            g.detalle,
            g.lugar,
            dinero::para_editar(g.de_ella),
            dinero::para_editar(g.mio),
            dinero::para_editar(g.prestado),
            acreedor,
            vence,
            fechas::completa(g.fecha.date()),
            g.fecha.format("%H:%M").to_string(),
        ];
        for (campo, valor) in self.gasto.campos().into_iter().zip(valores) {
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
        let acreedor = self
            .libro
            .deudas
            .iter()
            .find(|d| d.gasto_id == Some(id))
            .map(|d| format!(" ({})", d.acreedor))
            .unwrap_or_default();
        let partes = [
            (g.de_ella, ROSA, self.libro.nombre_ella.clone()),
            (g.mio, CELESTE, self.libro.nombre_yo.clone()),
            (g.prestado, AMBAR, format!("Prestada{acreedor}")),
        ];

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
                        div().flex().flex_wrap().gap_1p5().children(
                            partes
                                .into_iter()
                                .filter(|p| p.0 > 0)
                                .map(|(monto, color, nombre)| {
                                    chip(color, format!("{nombre} {}", formatear(monto)))
                                }),
                        ),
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
                let cargada = libro.tiene_plata_cargada(p);
                let saldo = libro.saldo(p);
                let cuanto = if cargada {
                    formatear(saldo)
                } else {
                    "sin cargar".into()
                };
                chip(Self::color(p), format!("{}: {cuanto}", libro.nombre(p)))
                    .when(cargada && saldo < 0, |c| c.text_color(rgb(ROJO)))
            }),
        );
        let deuda = libro.deuda_total();
        if deuda > 0 {
            barra = barra.child(chip(AMBAR, format!("Debés {}", formatear(deuda))));
        }
        barra
    }

    pub(super) fn vista_anotar(&self, cx: &mut Context<Self>) -> impl IntoElement {
        let f = &self.gasto;
        let hoy: NaiveDate = fechas::hoy();

        let montos = [&f.de_ella, &f.mio, &f.prestado];
        let total: i64 = montos
            .iter()
            .filter_map(|c| dinero::parsear(&texto(c, cx)).ok())
            .sum();
        let con_prestamo = !texto(&f.prestado, cx).is_empty();

        let columna_monto = |nombre: String, color: u32, estado: &Entity<InputState>| {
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
                        .child(punto(color))
                        .child(nota(nombre)),
                )
                .child(campo(estado).flex_none().w_full().font_family(MONO))
                .child(vista_previa(estado, cx))
        };

        let formulario = tarjeta()
            .child(titulo("¿De dónde salió la plata?"))
            .child(
                div()
                    .flex()
                    .gap_2()
                    .child(columna_monto(
                        self.libro.nombre_ella.clone(),
                        ROSA,
                        &f.de_ella,
                    ))
                    .child(columna_monto(self.libro.nombre_yo.clone(), CELESTE, &f.mio))
                    .child(columna_monto("Prestada".into(), AMBAR, &f.prestado)),
            )
            .when(con_prestamo, |t| {
                t.child(
                    div()
                        .flex()
                        .gap_2()
                        .child(campo_con_nombre("¿Quién te prestó?", &f.acreedor))
                        .child(campo_con_nombre("¿Cuándo hay que devolver?", &f.vence)),
                )
            })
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

        let columna = div()
            .child(self.barra_de_saldos())
            .when(!self.libro.tiene_plata_cargada(Persona::Ella), |d| {
                d.child(
                    nota("Para ver cuánto les queda, cargá en «Plata» cuánto tienen hoy.")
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
