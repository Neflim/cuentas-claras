//! Estado de la ventana, barra lateral y acciones comunes.

mod ajustes;
mod anotar;
mod deudas;
mod piezas;
mod plata;
mod resumen;

use crate::almacen::Almacen;
use crate::fechas::{self, Urgencia};
use crate::modelo::{Deuda, Libro, Persona, TipoIngreso};
use anotar::Fuente;
use chrono::NaiveDate;
use gpui::prelude::*;
use gpui::*;
use gpui_component::input::{InputEvent, InputState};
use piezas::*;
use std::collections::HashMap;
use std::sync::Arc;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
enum Vista {
    Anotar,
    Resumen,
    Plata,
    Deudas,
    Ajustes,
    Acerca,
}

/// Lo que se puede borrar. Borrar pide un segundo clic de confirmación.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
enum Borrable {
    Gasto(u64),
    Ingreso(u64),
    Ajuste(u64),
    Pago(u64),
    Deuda(u64),
    Pase(u64),
    Cuenta(u64),
}

type Accion = fn(&mut CuentasApp, &mut Window, &mut Context<CuentasApp>);

/// Datos derivados del libro: se recalculan solo cuando cambia el libro o el día.
struct Cache {
    saldos: HashMap<u64, i64>,
    deudas_por_gasto: HashMap<u64, usize>,
    deuda_total: i64,
    alerta_deudas: Option<u32>,
    alerta_dia: NaiveDate,
}

impl Cache {
    fn calcular(libro: &Libro, hoy: NaiveDate) -> Self {
        let saldos = libro.saldos();
        let deudas_por_gasto = libro
            .deudas
            .iter()
            .enumerate()
            .filter_map(|(i, d)| d.gasto_id.map(|id| (id, i)))
            .collect();
        let deuda_total = libro.deuda_total();
        let alerta_deudas = calcular_alerta_de_deudas(libro, hoy);
        Self {
            saldos,
            deudas_por_gasto,
            deuda_total,
            alerta_deudas,
            alerta_dia: hoy,
        }
    }
}

/// Punto de alerta en «Deudas»: rojo si hay vencidas, ámbar si vencen pronto.
fn calcular_alerta_de_deudas(libro: &Libro, hoy: NaiveDate) -> Option<u32> {
    let mut pronto = false;
    for d in &libro.deudas {
        if d.restante() <= 0 {
            continue;
        }
        if let Some(v) = d.proximo_vence() {
            match fechas::vencimiento(v, hoy).1 {
                Urgencia::Vencida => return Some(ROJO),
                Urgencia::Pronto => pronto = true,
                Urgencia::Tranqui => {}
            }
        }
    }
    pronto.then_some(AMBAR)
}

#[derive(Debug, Clone)]
enum EstadoActualizacion {
    SinRevisar,
    Buscando,
    AlDia,
    Disponible(crate::actualizar::Disponible),
    Descargando,
    Error(String),
}

pub struct CuentasApp {
    libro: Libro,
    cache: Cache,
    /// `None` si no se pudieron abrir los datos: no se escribe nada.
    almacen: Option<Almacen>,
    error_de_inicio: String,
    icono: Arc<Image>,
    vista: Vista,
    /// Mensaje del último movimiento: `Ok` en verde, `Err` en rojo.
    aviso: Option<Result<String, String>>,
    a_confirmar: Option<Borrable>,
    actualizacion: EstadoActualizacion,

    gasto: anotar::Formulario,
    resumen: resumen::Estado,
    plata: plata::Formulario,
    deudas: deudas::Formulario,
    nombre_ella: Entity<InputState>,
    nombre_yo: Entity<InputState>,

    _subs: Vec<Subscription>,
}

impl CuentasApp {
    pub fn new(recien_actualizada: bool, window: &mut Window, cx: &mut Context<Self>) -> Self {
        let (almacen, libro, error_de_inicio) = match Almacen::abrir(Almacen::carpeta_por_defecto())
        {
            Ok((a, l)) => (Some(a), l, String::new()),
            Err(e) => (None, Libro::default(), format!("{e:#}")),
        };

        let mut subs = Vec::new();
        let fuente = Fuente::Cuenta(libro.cuentas_con_saldo().next().map_or(0, |c| c.id));
        let gasto = anotar::Formulario::new(&mut subs, fuente, window, cx);
        let plata = plata::Formulario::new(&mut subs, window, cx);
        let deudas = deudas::Formulario::new(&mut subs, window, cx);
        let nombre_ella = entrada(&mut subs, "Nombre", Self::guardar_nombres, window, cx);
        let nombre_yo = entrada(&mut subs, "Tu nombre", Self::guardar_nombres, window, cx);
        poner(&nombre_ella, libro.nombre_ella.clone(), window, cx);
        poner(&nombre_yo, libro.nombre_yo.clone(), window, cx);
        gasto.enfocar(window, cx);
        let cache = Cache::calcular(&libro, fechas::hoy());

        Self {
            libro,
            cache,
            almacen,
            error_de_inicio,
            icono: Arc::new(Image::from_bytes(
                ImageFormat::Png,
                crate::ICONO_PNG.to_vec(),
            )),
            vista: Vista::Anotar,
            aviso: recien_actualizada.then(|| {
                Ok(format!(
                    "Cuentas Claras quedó actualizada a la versión {}",
                    crate::actualizar::VERSION_ACTUAL
                ))
            }),
            a_confirmar: None,
            actualizacion: EstadoActualizacion::SinRevisar,
            gasto,
            resumen: resumen::Estado::default(),
            plata,
            deudas,
            nombre_ella,
            nombre_yo,
            _subs: subs,
        }
    }

    /// Aplica un cambio y lo guarda en disco. Si algo falla, no cambia nada.
    fn modificar(
        &mut self,
        cx: &mut Context<Self>,
        cambio: impl FnOnce(&mut Libro) -> Result<String, String>,
    ) -> bool {
        let Some(almacen) = &self.almacen else {
            return false;
        };
        let mut nuevo = self.libro.clone();
        let resultado = cambio(&mut nuevo).and_then(|mensaje| {
            almacen
                .guardar(&nuevo)
                .map_err(|e| format!("No se pudo guardar: {e:#}"))?;
            Ok(mensaje)
        });
        let salio_bien = resultado.is_ok();
        if salio_bien {
            self.libro = nuevo;
            self.cache = Cache::calcular(&self.libro, fechas::hoy());
        }
        self.aviso = Some(resultado);
        self.a_confirmar = None;
        cx.notify();
        salio_bien
    }

    fn saldo_cuenta(&self, id: u64) -> i64 {
        self.cache.saldos.get(&id).copied().unwrap_or(0)
    }

    fn saldo_persona(&self, persona: Persona) -> i64 {
        self.libro
            .cuentas_con_saldo()
            .filter(|c| c.dueno == persona && self.libro.tiene_plata_cargada(c.id))
            .map(|c| self.saldo_cuenta(c.id))
            .sum()
    }

    fn deuda_de_gasto(&self, gasto_id: u64) -> Option<&Deuda> {
        self.cache
            .deudas_por_gasto
            .get(&gasto_id)
            .and_then(|&i| self.libro.deudas.get(i))
    }

    fn mostrar_error(&mut self, error: String, cx: &mut Context<Self>) {
        self.aviso = Some(Err(error));
        cx.notify();
    }

    fn ir_a(&mut self, vista: Vista, cx: &mut Context<Self>) {
        self.vista = vista;
        self.aviso = None;
        self.a_confirmar = None;
        cx.notify();
    }

    fn guardar_nombres(&mut self, _: &mut Window, cx: &mut Context<Self>) {
        let ella = texto(&self.nombre_ella, cx);
        let yo = texto(&self.nombre_yo, cx);
        self.modificar(cx, |l| {
            if ella.is_empty() || yo.is_empty() {
                return Err("Los dos nombres tienen que tener algo escrito".into());
            }
            l.nombre_ella = ella;
            l.nombre_yo = yo;
            Ok("Nombres guardados".into())
        });
    }

    fn borrar(&mut self, que: Borrable, window: &mut Window, cx: &mut Context<Self>) {
        let borrado = self.modificar(cx, |l| {
            match que {
                Borrable::Gasto(id) => l.borrar_gasto(id)?,
                Borrable::Ingreso(id) => l.borrar_ingreso(id),
                Borrable::Ajuste(id) => l.borrar_ajuste(id),
                Borrable::Pago(id) => l.borrar_pago(id),
                Borrable::Deuda(id) => l.borrar_deuda(id)?,
                Borrable::Pase(id) => l.borrar_pase(id),
                Borrable::Cuenta(id) => l.borrar_cuenta(id)?,
            }
            Ok("Borrado".into())
        });
        if !borrado {
            return;
        }
        if let Borrable::Gasto(id) = que
            && self.gasto.editando == Some(id)
        {
            self.limpiar_gasto(window, cx);
        }
        if self
            .deudas
            .pagando
            .is_some_and(|id| !self.libro.deudas.iter().any(|d| d.id == id))
        {
            self.deudas.pagando = None;
        }
        if let Borrable::Cuenta(id) = que
            && self.libro.cuenta(id).is_none()
        {
            self.plata.cerrar_cuenta();
            let otra = self.con_saldo_o(None);
            for parte in &mut self.gasto.partes {
                if parte.fuente == Fuente::Cuenta(id) {
                    parte.fuente = Fuente::Cuenta(otra);
                }
            }
        }
    }

    /// Una cuenta con saldo: la elegida si sigue existiendo, si no la primera.
    fn con_saldo_o(&self, elegida: Option<u64>) -> u64 {
        elegida
            .filter(|id| self.libro.cuentas_con_saldo().any(|c| c.id == *id))
            .or_else(|| self.libro.cuentas_con_saldo().next().map(|c| c.id))
            .unwrap_or(0)
    }

    /// El color de una cuenta es el de su dueño.
    fn color_cuenta(&self, id: u64) -> u32 {
        self.libro.cuenta(id).map_or(GRIS, |c| Self::color(c.dueno))
    }

    /// Pastillas para elegir una cuenta. Bajan de renglón si no entran.
    fn selector_cuenta(
        &self,
        id: &'static str,
        elegida: u64,
        al_elegir: fn(&mut Self, u64),
        cx: &mut Context<Self>,
    ) -> Div {
        div().flex().flex_wrap().gap_1p5().children(
            self.libro
                .cuentas_con_saldo()
                .map(|c| {
                    let cuenta = c.id;
                    pastilla(
                        SharedString::from(format!("{id}-{cuenta}")),
                        self.libro.etiqueta(cuenta),
                        Some(Self::color(c.dueno)),
                        cuenta == elegida,
                    )
                    .on_click(cx.listener(move |this, _, _, cx| {
                        al_elegir(this, cuenta);
                        cx.notify();
                    }))
                })
                .collect::<Vec<_>>(),
        )
    }

    fn boton_borrar(&self, que: Borrable, cx: &mut Context<Self>) -> AnyElement {
        let id = SharedString::from(format!("borrar-{que:?}"));
        if self.a_confirmar == Some(que) {
            boton(id, "¿Borrar?")
                .text_color(rgb(ROJO))
                .border_color(rgb(0x7f2630))
                .bg(rgb(0x241013))
                .on_click(cx.listener(move |this, _, window, cx| this.borrar(que, window, cx)))
                .into_any_element()
        } else {
            boton_icono(id, TACHO)
                .on_click(cx.listener(move |this, _, _, cx| {
                    this.a_confirmar = Some(que);
                    cx.notify();
                }))
                .into_any_element()
        }
    }

    fn color(persona: Persona) -> u32 {
        match persona {
            Persona::Ella => ROSA,
            Persona::Yo => CELESTE,
        }
    }

    /// Selector `[ Ella | Yo ]`.
    fn selector_persona(
        &self,
        id: &'static str,
        elegida: Persona,
        al_elegir: fn(&mut Self, Persona),
        cx: &mut Context<Self>,
    ) -> Div {
        selector().children([Persona::Ella, Persona::Yo].map(|p| {
            opcion(
                SharedString::from(format!("{id}-{p:?}")),
                self.libro.nombre(p).to_string(),
                p == elegida,
            )
            .on_click(cx.listener(move |this, _, _, cx| {
                al_elegir(this, p);
                cx.notify();
            }))
        }))
    }

    fn render_aviso(&self) -> Option<Div> {
        let (texto, color, fondo, borde) = match self.aviso.as_ref()? {
            Ok(t) => (t, VERDE, 0x0e1f16, 0x1d4d34),
            Err(t) => (t, ROJO, 0x241013, 0x5c2028),
        };
        Some(
            div()
                .w_full()
                .px_3p5()
                .py_2()
                .rounded_xl()
                .bg(rgb(fondo))
                .border_1()
                .border_color(rgb(borde))
                .text_xs()
                .text_color(rgb(color))
                .child(texto.clone()),
        )
    }

    /// Punto de alerta en «Deudas»: rojo si hay vencidas, ámbar si vencen pronto.
    fn alerta_de_deudas(&self) -> Option<u32> {
        self.cache.alerta_deudas
    }

    fn item_lateral(
        &self,
        icono_datos: &'static [u8],
        nombre: &'static str,
        destino: Vista,
        alerta: Option<u32>,
        cx: &mut Context<Self>,
    ) -> impl IntoElement {
        let activo = self.vista == destino;
        div()
            .id(nombre)
            .relative()
            .w(px(72.0))
            .py_2()
            .rounded_xl()
            .flex()
            .flex_col()
            .items_center()
            .gap_1()
            .cursor_pointer()
            .bg(if activo {
                rgb(0xf2f2f2)
            } else {
                rgba(0x00000000)
            })
            .hover(move |s| s.bg(if activo { rgb(0xffffff) } else { rgb(0x202020) }))
            .on_click(cx.listener(move |this, _, _, cx| this.ir_a(destino, cx)))
            .child(icono(
                icono_datos,
                19.0,
                if activo { 0x0a0a0a } else { 0xb0b0b0 },
            ))
            .child(
                div()
                    .text_xs()
                    .text_color(rgb(if activo { 0x0a0a0a } else { 0x8e8e8e }))
                    .child(nombre),
            )
            .children(alerta.map(|c| punto(c).absolute().top_1p5().right_3()))
    }

    fn barra_lateral(&self, cx: &mut Context<Self>) -> impl IntoElement {
        div()
            .w(px(86.0))
            .h_full()
            .flex_shrink_0()
            .bg(rgb(0x141414))
            .border_r_1()
            .border_color(rgb(0x1e1e1e))
            .py_3()
            .flex()
            .flex_col()
            .items_center()
            .justify_between()
            .child(
                div()
                    .flex()
                    .flex_col()
                    .items_center()
                    .gap_1()
                    .child(img(self.icono.clone()).size(px(36.0)).mb_2())
                    .child(self.item_lateral(MAS, "Anotar", Vista::Anotar, None, cx))
                    .child(self.item_lateral(BARRAS, "Resumen", Vista::Resumen, None, cx))
                    .child(self.item_lateral(BILLETERA, "Plata", Vista::Plata, None, cx))
                    .child(self.item_lateral(
                        CALENDARIO,
                        "Deudas",
                        Vista::Deudas,
                        self.alerta_de_deudas(),
                        cx,
                    )),
            )
            .child(
                div()
                    .flex()
                    .flex_col()
                    .items_center()
                    .gap_1()
                    .child(self.item_lateral(AJUSTES, "Ajustes", Vista::Ajustes, None, cx))
                    .child(self.item_lateral(INFO, "Acerca de", Vista::Acerca, None, cx)),
            )
    }
}

impl Render for CuentasApp {
    fn render(&mut self, _: &mut Window, cx: &mut Context<Self>) -> impl IntoElement {
        let hoy = fechas::hoy();
        if self.cache.alerta_dia != hoy {
            self.cache.alerta_dia = hoy;
            self.cache.alerta_deudas = calcular_alerta_de_deudas(&self.libro, hoy);
        }

        let base = div()
            .size_full()
            .flex()
            .bg(rgb(FONDO))
            .text_color(rgb(TEXTO));

        if self.almacen.is_none() {
            return base
                .flex_col()
                .items_center()
                .justify_center()
                .gap_3()
                .p_8()
                .child(titulo("No se pudieron abrir tus datos"))
                .child(
                    div()
                        .text_sm()
                        .text_color(rgb(ROJO))
                        .child(self.error_de_inicio.clone()),
                )
                .child(boton("abrir-carpeta", "Abrir carpeta de datos").on_click(
                    cx.listener(|_, _, _, cx| cx.reveal_path(&Almacen::carpeta_por_defecto())),
                ));
        }

        let contenido = match self.vista {
            Vista::Anotar => self.vista_anotar(cx).into_any_element(),
            Vista::Resumen => self.vista_resumen(cx).into_any_element(),
            Vista::Plata => self.vista_plata(cx).into_any_element(),
            Vista::Deudas => self.vista_deudas(cx).into_any_element(),
            Vista::Ajustes => self.vista_ajustes(cx).into_any_element(),
            Vista::Acerca => self.vista_acerca(cx).into_any_element(),
        };

        base.child(self.barra_lateral(cx))
            .child(div().flex_1().min_w_0().h_full().child(contenido))
    }
}

// ---- Campos de texto ----

/// Crea un campo y devuelve su suscripción para que el dueño la libere al descartarlo.
fn entrada_con_sub(
    ayuda: &'static str,
    al_enter: Accion,
    window: &mut Window,
    cx: &mut Context<CuentasApp>,
) -> (Entity<InputState>, Subscription) {
    let estado = cx.new(|cx| InputState::new(window, cx).placeholder(ayuda));
    let sub = cx.subscribe_in(
        &estado,
        window,
        move |this: &mut CuentasApp, _, evento: &InputEvent, window, cx| match evento {
            InputEvent::PressEnter { .. } => al_enter(this, window, cx),
            InputEvent::Change => cx.notify(),
            _ => {}
        },
    );
    (estado, sub)
}

/// Crea un campo. Enter ejecuta `al_enter`; escribir redibuja la ventana.
fn entrada(
    subs: &mut Vec<Subscription>,
    ayuda: &'static str,
    al_enter: Accion,
    window: &mut Window,
    cx: &mut Context<CuentasApp>,
) -> Entity<InputState> {
    let (estado, sub) = entrada_con_sub(ayuda, al_enter, window, cx);
    subs.push(sub);
    estado
}

fn texto(campo: &Entity<InputState>, cx: &App) -> String {
    campo.read(cx).value().trim().to_string()
}

fn poner(
    campo: &Entity<InputState>,
    valor: String,
    window: &mut Window,
    cx: &mut Context<CuentasApp>,
) {
    campo.update(cx, |c, cx| c.set_value(valor, window, cx));
}

/// Vista previa de un monto a medio escribir: `10mil` → `= $10.000`.
fn vista_previa(campo: &Entity<InputState>, cx: &App) -> Div {
    let t = texto(campo, cx);
    match crate::dinero::parsear(&t) {
        _ if t.is_empty() => nota(" "),
        Ok(c) => nota(format!("= {}", crate::dinero::formatear(c))),
        Err(_) => nota("monto no válido").text_color(rgb(ROJO)),
    }
}

/// Ingresos que se ofrecen en el selector de tipo.
const TIPOS: [TipoIngreso; 3] = [
    TipoIngreso::Sueldo,
    TipoIngreso::Otro,
    TipoIngreso::SaldoInicial,
];
