//! Las cuentas: qué se guarda y cómo se calcula. No sabe nada de la interfaz.
//!
//! El formato del archivo (versión 2) es el mismo que usa la versión de
//! Android, así una copia de una se abre en la otra.

use crate::dinero::{MAXIMO, formatear};
use chrono::{Datelike, Days, Months, NaiveDate, NaiveDateTime};
use serde::{Deserialize, Serialize};
use std::collections::HashMap;

/// Máximo de cuotas que se aceptan.
pub const MAX_CUOTAS: u32 = 99;

#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Serialize, Deserialize)]
pub enum Persona {
    Ella,
    Yo,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum TipoCuenta {
    Efectivo,
    Banco,
    Billetera,
    /// No tiene saldo: lo que se compra con ella queda como deuda, en cuotas.
    Tarjeta,
}

impl TipoCuenta {
    pub const TODOS: [TipoCuenta; 4] = [Self::Efectivo, Self::Banco, Self::Billetera, Self::Tarjeta];

    pub fn etiqueta(self) -> &'static str {
        match self {
            Self::Efectivo => "Efectivo",
            Self::Banco => "Banco",
            Self::Billetera => "Billetera virtual",
            Self::Tarjeta => "Tarjeta de crédito",
        }
    }
}

/// Un lugar donde está la plata de alguien, con el nombre que le pongan
/// («Mercado Pago», «Ualá»…).
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct Cuenta {
    pub id: u64,
    pub nombre: String,
    pub tipo: TipoCuenta,
    pub dueno: Persona,
}

impl Cuenta {
    pub fn es_tarjeta(&self) -> bool {
        self.tipo == TipoCuenta::Tarjeta
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum TipoIngreso {
    Sueldo,
    Otro,
    /// Plata que ya se tenía al empezar a usar la app.
    SaldoInicial,
}

impl TipoIngreso {
    pub fn etiqueta(self) -> &'static str {
        match self {
            Self::Sueldo => "Sueldo",
            Self::Otro => "Otro ingreso",
            Self::SaldoInicial => "Ya tenía",
        }
    }
}

/// Cuánto salió de una cuenta en una compra.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub struct Parte {
    pub cuenta: u64,
    pub monto: i64,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct Gasto {
    pub id: u64,
    pub fecha: NaiveDateTime,
    pub detalle: String,
    pub lugar: String,
    /// Solo las cuentas que pusieron algo.
    pub salio: Vec<Parte>,
    pub prestado: i64,
}

impl Gasto {
    pub fn de(&self, cuenta: u64) -> i64 {
        self.salio.iter().filter(|p| p.cuenta == cuenta).map(|p| p.monto).sum()
    }

    pub fn total(&self) -> i64 {
        self.salio.iter().map(|p| p.monto).sum::<i64>() + self.prestado
    }
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct Ingreso {
    pub id: u64,
    pub fecha: NaiveDateTime,
    pub cuenta: u64,
    pub tipo: TipoIngreso,
    pub monto: i64,
    pub nota: String,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct Pago {
    pub id: u64,
    pub fecha: NaiveDateTime,
    pub monto: i64,
    pub de: u64,
}

fn una() -> u32 {
    1
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct Deuda {
    pub id: u64,
    pub fecha: NaiveDateTime,
    pub acreedor: String,
    pub motivo: String,
    /// El total de todas las cuotas.
    pub monto: i64,
    /// Cuándo vence la primera cuota que quedaba por pagar al anotarla.
    pub vence: Option<NaiveDate>,
    /// Si nació de una compra con plata prestada o con tarjeta.
    pub gasto_id: Option<u64>,
    /// Si la plata prestada se sumó a alguna cuenta.
    pub entro_a: Option<u64>,
    /// La tarjeta, si es una compra con tarjeta de crédito.
    #[serde(default)]
    pub tarjeta: Option<u64>,
    #[serde(default = "una")]
    pub cuotas: u32,
    /// Cuotas que ya estaban pagadas antes de anotarla: no salen de ningún saldo.
    #[serde(default, rename = "cuotas_previas")]
    pub previas: u32,
    pub pagos: Vec<Pago>,
}

impl Deuda {
    pub fn en_cuotas(&self) -> bool {
        self.cuotas > 1
    }

    /// La última cuota puede ser un poco menor, para que el total dé justo.
    pub fn valor_cuota(&self) -> i64 {
        let n = i64::from(self.cuotas.max(1));
        self.monto.saturating_add(n - 1) / n
    }

    pub fn pagado_antes(&self) -> i64 {
        self.monto
            .min(self.valor_cuota().saturating_mul(i64::from(self.previas)))
    }

    pub fn pagado(&self) -> i64 {
        self.pagos.iter().map(|p| p.monto).sum()
    }

    pub fn restante(&self) -> i64 {
        (self.monto - self.pagado_antes() - self.pagado()).max(0)
    }

    fn pagadas_en_app(&self) -> u32 {
        match self.valor_cuota() {
            v if v <= 0 => 0,
            v => u32::try_from(self.pagado() / v).unwrap_or(u32::MAX),
        }
    }

    /// La cuota que toca pagar ahora (1, 2, …).
    pub fn cuota_actual(&self) -> u32 {
        self.cuotas
            .max(1)
            .min(self.previas.saturating_add(self.pagadas_en_app()).saturating_add(1))
    }

    /// Las cuotas vencen una por mes.
    pub fn proximo_vence(&self) -> Option<NaiveDate> {
        if self.en_cuotas() {
            self.vence
                .and_then(|v| v.checked_add_months(Months::new(self.pagadas_en_app())))
        } else {
            self.vence
        }
    }

    /// Lo que falta de la cuota que toca (o de toda la deuda, si es sin cuotas).
    pub fn a_pagar_ahora(&self) -> i64 {
        if self.en_cuotas() {
            let v = self.valor_cuota();
            if v <= 0 {
                return self.restante();
            }
            self.restante().min(v - self.pagado() % v)
        } else {
            self.restante()
        }
    }
}

/// Diferencia entre la plata contada y la que dice la app.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct Ajuste {
    pub id: u64,
    pub fecha: NaiveDateTime,
    pub cuenta: u64,
    /// Negativo: faltó plata. Positivo: sobró.
    pub monto: i64,
}

/// Plata que cambia de lugar (sacar del cajero, cargar la billetera): no es
/// gasto ni ingreso.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct Pase {
    pub id: u64,
    pub fecha: NaiveDateTime,
    pub de: u64,
    pub a: u64,
    pub monto: i64,
}

/// Lo que se completa en el formulario de «Anotar».
pub struct DatosGasto {
    pub fecha: NaiveDateTime,
    pub detalle: String,
    pub lugar: String,
    /// Cuánto salió de cada cuenta. Puede repetir cuentas: se suman.
    pub salio: Vec<(u64, i64)>,
    pub prestado: i64,
    pub acreedor: String,
    pub vence: Option<NaiveDate>,
    /// Para la parte con tarjeta o prestada.
    pub cuotas: u32,
}

#[derive(Debug, Default, PartialEq)]
pub struct Resumen {
    pub total: i64,
    /// Lo que salió de las cuentas de cada uno (tarjetas incluidas).
    pub de_ella: i64,
    pub mio: i64,
    pub prestado: i64,
    pub por_cuenta: HashMap<u64, i64>,
    pub ingresos_ella: i64,
    pub ingresos_yo: i64,
    pub perdido: i64,
    /// Un elemento por día del período, con lo gastado.
    pub por_dia: Vec<(NaiveDate, i64)>,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(default)]
pub struct Libro {
    pub version: u32,
    pub ultimo_id: u64,
    pub nombre_ella: String,
    pub nombre_yo: String,
    pub cuentas: Vec<Cuenta>,
    pub gastos: Vec<Gasto>,
    pub ingresos: Vec<Ingreso>,
    pub deudas: Vec<Deuda>,
    pub ajustes: Vec<Ajuste>,
    pub pases: Vec<Pase>,
}

impl Default for Libro {
    /// Arranca con una cuenta de efectivo para cada uno; el resto las agregan.
    fn default() -> Self {
        let efectivo = |id, dueno| Cuenta {
            id,
            nombre: "Efectivo".into(),
            tipo: TipoCuenta::Efectivo,
            dueno,
        };
        Self {
            version: 2,
            ultimo_id: 2,
            nombre_ella: "Ella".into(),
            nombre_yo: "Yo".into(),
            cuentas: vec![efectivo(1, Persona::Ella), efectivo(2, Persona::Yo)],
            gastos: Vec::new(),
            ingresos: Vec::new(),
            deudas: Vec::new(),
            ajustes: Vec::new(),
            pases: Vec::new(),
        }
    }
}

impl Libro {
    fn nuevo_id(&mut self) -> u64 {
        self.ultimo_id += 1;
        self.ultimo_id
    }

    pub fn nombre(&self, persona: Persona) -> &str {
        match persona {
            Persona::Ella => &self.nombre_ella,
            Persona::Yo => &self.nombre_yo,
        }
    }

    // ---- Cuentas ----

    pub fn cuenta(&self, id: u64) -> Option<&Cuenta> {
        self.cuentas.iter().find(|c| c.id == id)
    }

    /// Las que tienen saldo: todas menos las tarjetas.
    pub fn cuentas_con_saldo(&self) -> impl Iterator<Item = &Cuenta> {
        self.cuentas.iter().filter(|c| !c.es_tarjeta())
    }

    #[allow(dead_code)]
    pub fn tarjetas(&self) -> impl Iterator<Item = &Cuenta> {
        self.cuentas.iter().filter(|c| c.es_tarjeta())
    }

    /// El nombre para mostrar: si los dos tienen una cuenta que se llama
    /// igual, se agrega de quién es.
    pub fn etiqueta(&self, id: u64) -> String {
        let Some(c) = self.cuenta(id) else {
            return "?".into();
        };
        let nombre = c.nombre.to_lowercase();
        let repetido = self
            .cuentas
            .iter()
            .any(|o| o.id != id && o.nombre.to_lowercase() == nombre);
        if repetido {
            format!("{} ({})", c.nombre, self.nombre(c.dueno))
        } else {
            c.nombre.clone()
        }
    }

    /// Verifica que los datos cargados sean coherentes y evita colisiones de IDs.
    pub fn normalizar_al_cargar(&mut self) -> Result<(), String> {
        if self.cuentas_con_saldo().next().is_none() {
            return Err("El archivo no tiene ninguna cuenta con saldo".into());
        }
        for d in &mut self.deudas {
            if d.cuotas == 0 {
                d.cuotas = 1;
            }
            if d.previas >= d.cuotas {
                d.previas = d.cuotas - 1;
            }
        }
        let max_id = self
            .cuentas
            .iter()
            .map(|c| c.id)
            .chain(self.gastos.iter().map(|g| g.id))
            .chain(self.ingresos.iter().map(|i| i.id))
            .chain(self.deudas.iter().map(|d| d.id))
            .chain(self.deudas.iter().flat_map(|d| d.pagos.iter().map(|p| p.id)))
            .chain(self.ajustes.iter().map(|a| a.id))
            .chain(self.pases.iter().map(|p| p.id))
            .max()
            .unwrap_or(0);
        self.ultimo_id = self.ultimo_id.max(max_id);
        Ok(())
    }

    /// Para lo que mueve plata de verdad: ingresos, pagos, pases, conteos.
    fn con_saldo(&self, id: u64) -> Result<&Cuenta, String> {
        let c = self.cuenta(id).ok_or("Esa cuenta ya no existe")?;
        if c.es_tarjeta() {
            return Err("Con una tarjeta de crédito no se puede hacer eso: elegí otra cuenta".into());
        }
        Ok(c)
    }

    fn validar_nombre(&self, nombre: &str, dueno: Persona, id: Option<u64>) -> Result<(), String> {
        let nombre = nombre.trim();
        if nombre.is_empty() {
            return Err("Ponele un nombre a la cuenta".into());
        }
        let repetido = self.cuentas.iter().any(|c| {
            Some(c.id) != id && c.dueno == dueno && c.nombre.to_lowercase() == nombre.to_lowercase()
        });
        if repetido {
            return Err(format!(
                "{} ya tiene una cuenta que se llama «{nombre}»",
                self.nombre(dueno)
            ));
        }
        Ok(())
    }

    fn cuentas_con_saldo_de(&self, dueno: Persona) -> usize {
        self.cuentas_con_saldo().filter(|c| c.dueno == dueno).count()
    }

    pub fn agregar_cuenta(
        &mut self,
        nombre: &str,
        tipo: TipoCuenta,
        dueno: Persona,
    ) -> Result<u64, String> {
        self.validar_nombre(nombre, dueno, None)?;
        let id = self.nuevo_id();
        self.cuentas.push(Cuenta {
            id,
            nombre: nombre.trim().to_string(),
            tipo,
            dueno,
        });
        Ok(id)
    }

    pub fn cambiar_cuenta(
        &mut self,
        id: u64,
        nombre: &str,
        tipo: TipoCuenta,
        dueno: Persona,
    ) -> Result<(), String> {
        let vieja = self.cuenta(id).ok_or("Esa cuenta ya no existe")?.clone();
        self.validar_nombre(nombre, dueno, Some(id))?;
        let pasa_a_tarjeta = tipo == TipoCuenta::Tarjeta;
        if vieja.es_tarjeta() != pasa_a_tarjeta && self.en_uso(id) {
            return Err(
                "Esa cuenta ya tiene movimientos: no puede pasar a ser tarjeta ni dejar de serlo".into(),
            );
        }
        if !vieja.es_tarjeta()
            && (pasa_a_tarjeta || dueno != vieja.dueno)
            && self.cuentas_con_saldo_de(vieja.dueno) == 1
        {
            return Err(format!(
                "{} tiene que quedarse con al menos una cuenta que no sea tarjeta",
                self.nombre(vieja.dueno)
            ));
        }
        let nombre = nombre.trim().to_string();
        for c in &mut self.cuentas {
            if c.id == id {
                c.nombre = nombre.clone();
                c.tipo = tipo;
                c.dueno = dueno;
            }
        }
        // Las deudas de una tarjeta llevan su nombre.
        for d in &mut self.deudas {
            if d.tarjeta == Some(id) {
                d.acreedor = nombre.clone();
            }
        }
        Ok(())
    }

    /// Si alguna vez se usó en algo. Las cuentas usadas no se pueden borrar.
    pub fn en_uso(&self, id: u64) -> bool {
        self.gastos.iter().any(|g| g.salio.iter().any(|p| p.cuenta == id))
            || self.ingresos.iter().any(|i| i.cuenta == id)
            || self.ajustes.iter().any(|a| a.cuenta == id)
            || self.pases.iter().any(|p| p.de == id || p.a == id)
            || self.deudas.iter().any(|d| {
                d.entro_a == Some(id) || d.tarjeta == Some(id) || d.pagos.iter().any(|p| p.de == id)
            })
    }

    pub fn borrar_cuenta(&mut self, id: u64) -> Result<(), String> {
        let Some(c) = self.cuenta(id).cloned() else {
            return Ok(());
        };
        if self.en_uso(id) {
            return Err(format!(
                "«{}» tiene movimientos anotados: no se puede borrar",
                c.nombre
            ));
        }
        if !c.es_tarjeta() && self.cuentas_con_saldo_de(c.dueno) == 1 {
            return Err(format!(
                "{} tiene que quedarse con al menos una cuenta",
                self.nombre(c.dueno)
            ));
        }
        self.cuentas.retain(|c| c.id != id);
        Ok(())
    }

    // ---- Gastos ----

    /// Crea (`id = None`) o corrige un gasto, junto con la deuda que genere.
    pub fn guardar_gasto(&mut self, id: Option<u64>, d: DatosGasto) -> Result<u64, String> {
        if d.detalle.trim().is_empty() {
            return Err("Escribí qué compraste".into());
        }
        // Junta las partes de la misma cuenta, en el orden en que aparecen.
        let mut salio: Vec<Parte> = Vec::new();
        for (cuenta, monto) in d.salio {
            if monto < 0 {
                return Err("Los montos no pueden ser negativos".into());
            }
            match salio.iter_mut().find(|p| p.cuenta == cuenta) {
                Some(p) => {
                    p.monto = p
                        .monto
                        .checked_add(monto)
                        .filter(|&v| v <= MAXIMO)
                        .ok_or("Ese monto es demasiado grande")?;
                }
                None => salio.push(Parte { cuenta, monto }),
            }
        }
        salio.retain(|p| p.monto != 0);
        if d.prestado < 0 {
            return Err("Los montos no pueden ser negativos".into());
        }
        let total = salio
            .iter()
            .try_fold(d.prestado, |acc, p| acc.checked_add(p.monto))
            .filter(|&t| t <= MAXIMO)
            .ok_or("Ese monto es demasiado grande")?;
        if total == 0 {
            return Err("Poné cuánto se gastó".into());
        }
        if salio.iter().any(|p| self.cuenta(p.cuenta).is_none()) {
            return Err("Esa cuenta ya no existe".into());
        }
        let tarjetas: Vec<&Parte> = salio
            .iter()
            .filter(|p| self.cuenta(p.cuenta).is_some_and(Cuenta::es_tarjeta))
            .collect();
        if tarjetas.len() > 1 {
            return Err("Una compra puede ir a una sola tarjeta".into());
        }
        let tarjeta = tarjetas.first().map(|p| (p.cuenta, p.monto));
        if tarjeta.is_some() && d.prestado > 0 {
            return Err("Una compra no puede ser con tarjeta y con plata prestada a la vez".into());
        }
        if d.prestado > 0 && d.acreedor.trim().is_empty() {
            return Err("Escribí quién te prestó la plata".into());
        }
        if !(1..=MAX_CUOTAS).contains(&d.cuotas) {
            return Err(format!("Las cuotas van de 1 a {MAX_CUOTAS}"));
        }
        if id.is_some_and(|id| !self.gastos.iter().any(|g| g.id == id)) {
            return Err("Ese gasto ya no existe".into());
        }

        // Lo que no se pagó en el momento: queda como deuda.
        let financiado = tarjeta.map_or(d.prestado, |t| t.1);
        let acreedor = match tarjeta {
            Some((t, _)) => self.cuenta(t).map(|c| c.nombre.clone()).unwrap_or_default(),
            None => d.acreedor.trim().to_string(),
        };
        let deuda = id.and_then(|id| self.deudas.iter().position(|x| x.gasto_id == Some(id)));
        let pagado = deuda.map_or(0, |i| self.deudas[i].pagado());
        if financiado < pagado {
            return Err(format!(
                "De esa deuda ya pagaste {}. No puede quedar en menos",
                formatear(pagado)
            ));
        }
        let cuotas = if financiado > 0 { d.cuotas } else { 1 };

        let id = id.unwrap_or_else(|| self.nuevo_id());
        let gasto = Gasto {
            id,
            fecha: d.fecha,
            detalle: d.detalle.trim().to_string(),
            lugar: d.lugar.trim().to_string(),
            salio,
            prestado: d.prestado,
        };

        match (deuda, financiado > 0) {
            (Some(i), true) => {
                let x = &mut self.deudas[i];
                x.fecha = gasto.fecha;
                x.acreedor = acreedor;
                x.motivo = gasto.detalle.clone();
                x.monto = financiado;
                x.vence = d.vence;
                x.tarjeta = tarjeta.map(|t| t.0);
                x.cuotas = cuotas;
            }
            (Some(i), false) => {
                self.deudas.remove(i);
            }
            (None, true) => {
                let deuda_id = self.nuevo_id();
                self.deudas.push(Deuda {
                    id: deuda_id,
                    fecha: gasto.fecha,
                    acreedor,
                    motivo: gasto.detalle.clone(),
                    monto: financiado,
                    vence: d.vence,
                    gasto_id: Some(id),
                    entro_a: None,
                    tarjeta: tarjeta.map(|t| t.0),
                    cuotas,
                    previas: 0,
                    pagos: Vec::new(),
                });
            }
            (None, false) => {}
        }

        match self.gastos.iter_mut().find(|g| g.id == id) {
            Some(g) => *g = gasto,
            None => self.gastos.push(gasto),
        }
        Ok(id)
    }

    pub fn borrar_gasto(&mut self, id: u64) -> Result<(), String> {
        if self
            .deudas
            .iter()
            .any(|x| x.gasto_id == Some(id) && !x.pagos.is_empty())
        {
            return Err(
                "Esa compra tiene pagos de deuda. Borrá primero los pagos en Deudas".into(),
            );
        }
        self.deudas.retain(|x| x.gasto_id != Some(id));
        self.gastos.retain(|g| g.id != id);
        Ok(())
    }

    // ---- Ingresos ----

    pub fn agregar_ingreso(
        &mut self,
        fecha: NaiveDateTime,
        cuenta: u64,
        tipo: TipoIngreso,
        monto: i64,
        nota: &str,
    ) -> Result<(), String> {
        self.con_saldo(cuenta)?;
        if monto <= 0 {
            return Err("Poné cuánta plata entró".into());
        }
        let id = self.nuevo_id();
        self.ingresos.push(Ingreso {
            id,
            fecha,
            cuenta,
            tipo,
            monto,
            nota: nota.trim().to_string(),
        });
        Ok(())
    }

    pub fn borrar_ingreso(&mut self, id: u64) {
        self.ingresos.retain(|i| i.id != id);
    }

    // ---- Pases entre cuentas ----

    pub fn pasar_plata(
        &mut self,
        fecha: NaiveDateTime,
        de: u64,
        a: u64,
        monto: i64,
    ) -> Result<(), String> {
        self.con_saldo(de)?;
        self.con_saldo(a)?;
        if de == a {
            return Err("Elegí dos cuentas distintas".into());
        }
        if monto <= 0 {
            return Err("Poné cuánta plata pasaste".into());
        }
        let id = self.nuevo_id();
        self.pases.push(Pase {
            id,
            fecha,
            de,
            a,
            monto,
        });
        Ok(())
    }

    pub fn borrar_pase(&mut self, id: u64) {
        self.pases.retain(|p| p.id != id);
    }

    // ---- Deudas ----

    /// Una deuda anotada a mano. En cuotas, `monto` es el total y `previas`
    /// las cuotas que ya estaban pagadas.
    #[allow(clippy::too_many_arguments)]
    pub fn agregar_deuda(
        &mut self,
        fecha: NaiveDateTime,
        acreedor: &str,
        motivo: &str,
        monto: i64,
        vence: Option<NaiveDate>,
        entro_a: Option<u64>,
        cuotas: u32,
        previas: u32,
    ) -> Result<(), String> {
        if acreedor.trim().is_empty() {
            return Err("Escribí a quién le debés".into());
        }
        if monto <= 0 {
            return Err("Poné cuánto debés".into());
        }
        if monto > MAXIMO {
            return Err("Ese monto es demasiado grande".into());
        }
        if !(1..=MAX_CUOTAS).contains(&cuotas) {
            return Err(format!("Las cuotas van de 1 a {MAX_CUOTAS}"));
        }
        if previas >= cuotas {
            return Err(format!("La cuota en la que vas tiene que ser de 1 a {cuotas}"));
        }
        if let Some(c) = entro_a {
            self.con_saldo(c)?;
        }
        let id = self.nuevo_id();
        self.deudas.push(Deuda {
            id,
            fecha,
            acreedor: acreedor.trim().to_string(),
            motivo: motivo.trim().to_string(),
            monto,
            vence,
            gasto_id: None,
            entro_a,
            tarjeta: None,
            cuotas,
            previas,
            pagos: Vec::new(),
        });
        Ok(())
    }

    /// Pagar una deuda baja el saldo, pero no cuenta como gasto nuevo: la
    /// compra ya se anotó el día que se hizo.
    pub fn pagar_deuda(
        &mut self,
        deuda_id: u64,
        fecha: NaiveDateTime,
        monto: i64,
        de: u64,
    ) -> Result<(), String> {
        self.con_saldo(de)?;
        let idx = self
            .deudas
            .iter()
            .position(|x| x.id == deuda_id)
            .ok_or("Esa deuda ya no existe")?;
        if monto <= 0 {
            return Err("Poné cuánto pagaste".into());
        }
        let restante = self.deudas[idx].restante();
        if monto > restante {
            return Err(format!("Solo quedan {}", formatear(restante)));
        }
        let id = self.nuevo_id();
        self.deudas[idx].pagos.push(Pago {
            id,
            fecha,
            monto,
            de,
        });
        Ok(())
    }

    pub fn borrar_pago(&mut self, pago_id: u64) {
        for deuda in &mut self.deudas {
            deuda.pagos.retain(|p| p.id != pago_id);
        }
    }

    pub fn borrar_deuda(&mut self, id: u64) -> Result<(), String> {
        let Some(deuda) = self.deudas.iter().find(|x| x.id == id) else {
            return Ok(());
        };
        if deuda.gasto_id.is_some() {
            return Err("Esta deuda viene de una compra: corregí o borrá la compra".into());
        }
        if !deuda.pagos.is_empty() {
            return Err("Borrá primero los pagos de esta deuda".into());
        }
        self.deudas.retain(|x| x.id != id);
        Ok(())
    }

    pub fn deuda_total(&self) -> i64 {
        self.deudas.iter().map(Deuda::restante).sum()
    }

    /// Lo que se debe con una tarjeta.
    pub fn deuda_de_tarjeta(&self, tarjeta: u64) -> i64 {
        self.deudas
            .iter()
            .filter(|d| d.tarjeta == Some(tarjeta))
            .map(Deuda::restante)
            .sum()
    }

    /// Primero las que vencen antes; las que no tienen fecha, al final.
    pub fn deudas_pendientes(&self) -> Vec<&Deuda> {
        let mut v: Vec<&Deuda> = self.deudas.iter().filter(|x| x.restante() > 0).collect();
        v.sort_by_key(|x| (x.proximo_vence().is_none(), x.proximo_vence(), x.fecha));
        v
    }

    // ---- Saldos ----

    pub fn saldo(&self, cuenta: u64) -> i64 {
        let ingresos: i64 = self
            .ingresos
            .iter()
            .filter(|i| i.cuenta == cuenta)
            .map(|i| i.monto)
            .sum();
        let gastos: i64 = self.gastos.iter().map(|g| g.de(cuenta)).sum();
        let pagos: i64 = self
            .deudas
            .iter()
            .flat_map(|x| &x.pagos)
            .filter(|p| p.de == cuenta)
            .map(|p| p.monto)
            .sum();
        let prestamos: i64 = self
            .deudas
            .iter()
            .filter(|x| x.entro_a == Some(cuenta))
            .map(|x| x.monto)
            .sum();
        let ajustes: i64 = self
            .ajustes
            .iter()
            .filter(|a| a.cuenta == cuenta)
            .map(|a| a.monto)
            .sum();
        let recibidos: i64 = self.pases.iter().filter(|p| p.a == cuenta).map(|p| p.monto).sum();
        let enviados: i64 = self.pases.iter().filter(|p| p.de == cuenta).map(|p| p.monto).sum();
        ingresos + prestamos + ajustes + recibidos - enviados - gastos - pagos
    }

    /// Saldos de todas las cuentas con saldo en una sola pasada.
    pub fn saldos(&self) -> HashMap<u64, i64> {
        let mut mapa: HashMap<u64, i64> = self.cuentas_con_saldo().map(|c| (c.id, 0)).collect();
        for i in &self.ingresos {
            if let Some(s) = mapa.get_mut(&i.cuenta) {
                *s += i.monto;
            }
        }
        for d in &self.deudas {
            if let Some(s) = d.entro_a.and_then(|c| mapa.get_mut(&c)) {
                *s += d.monto;
            }
            for p in &d.pagos {
                if let Some(s) = mapa.get_mut(&p.de) {
                    *s -= p.monto;
                }
            }
        }
        for a in &self.ajustes {
            if let Some(s) = mapa.get_mut(&a.cuenta) {
                *s += a.monto;
            }
        }
        for p in &self.pases {
            if let Some(s) = mapa.get_mut(&p.a) {
                *s += p.monto;
            }
            if let Some(s) = mapa.get_mut(&p.de) {
                *s -= p.monto;
            }
        }
        for g in &self.gastos {
            for parte in &g.salio {
                if let Some(s) = mapa.get_mut(&parte.cuenta) {
                    *s -= parte.monto;
                }
            }
        }
        mapa
    }

    /// Los pases no cuentan: mover plata no dice cuánta había antes.
    pub fn tiene_punto_de_partida(&self, cuenta: u64) -> bool {
        self.ingresos.iter().any(|i| i.cuenta == cuenta)
            || self.ajustes.iter().any(|a| a.cuenta == cuenta)
            || self.deudas.iter().any(|x| x.entro_a == Some(cuenta))
    }

    /// Si alguna vez se le cargó plata. Sin eso, el saldo no dice nada.
    pub fn tiene_plata_cargada(&self, cuenta: u64) -> bool {
        self.tiene_punto_de_partida(cuenta) || self.pases.iter().any(|p| p.a == cuenta)
    }

    /// Lo de una persona: la suma de sus cuentas con plata cargada.
    #[allow(dead_code)]
    pub fn saldo_de(&self, persona: Persona) -> i64 {
        self.cuentas_con_saldo()
            .filter(|c| c.dueno == persona && self.tiene_plata_cargada(c.id))
            .map(|c| self.saldo(c.id))
            .sum()
    }

    pub fn persona_cargada(&self, persona: Persona) -> bool {
        self.cuentas_con_saldo()
            .any(|c| c.dueno == persona && self.tiene_plata_cargada(c.id))
    }

    /// Compara la plata contada con el saldo y anota la diferencia.
    /// La primera vez no es plata perdida ni ganada: es el saldo inicial.
    pub fn contar_plata(
        &mut self,
        fecha: NaiveDateTime,
        cuenta: u64,
        contado: i64,
    ) -> Result<String, String> {
        self.con_saldo(cuenta)?;
        let diferencia = contado - self.saldo(cuenta);
        if diferencia == 0 {
            return Ok("Cuadra justo, no falta nada".into());
        }
        if diferencia > 0 && !self.tiene_punto_de_partida(cuenta) {
            // Si ya había compras anotadas, el saldo inicial las incluye.
            self.agregar_ingreso(fecha, cuenta, TipoIngreso::SaldoInicial, diferencia, "")?;
            return Ok(format!("Saldo inicial anotado: ahora hay {}", formatear(contado)));
        }
        let id = self.nuevo_id();
        self.ajustes.push(Ajuste {
            id,
            fecha,
            cuenta,
            monto: diferencia,
        });
        Ok(if diferencia < 0 {
            format!("Faltan {}: quedó como plata perdida", formatear(-diferencia))
        } else {
            format!("Sobran {}: saldo corregido", formatear(diferencia))
        })
    }

    pub fn borrar_ajuste(&mut self, id: u64) {
        self.ajustes.retain(|a| a.id != id);
    }

    // ---- Resúmenes ----

    fn dueno(&self, cuenta: u64) -> Option<Persona> {
        self.cuenta(cuenta).map(|c| c.dueno)
    }

    /// Totales entre dos fechas, incluidas.
    pub fn resumen(&self, desde: NaiveDate, hasta: NaiveDate) -> Resumen {
        let dentro = |f: NaiveDateTime| f.date() >= desde && f.date() <= hasta;
        let mut r = Resumen {
            por_dia: desde
                .iter_days()
                .take_while(|d| *d <= hasta)
                .map(|d| (d, 0))
                .collect(),
            ..Default::default()
        };
        for g in self.gastos.iter().filter(|g| dentro(g.fecha)) {
            r.total += g.total();
            r.prestado += g.prestado;
            for p in &g.salio {
                *r.por_cuenta.entry(p.cuenta).or_default() += p.monto;
                match self.dueno(p.cuenta) {
                    Some(Persona::Ella) => r.de_ella += p.monto,
                    Some(Persona::Yo) => r.mio += p.monto,
                    None => {}
                }
            }
            let dia = (g.fecha.date() - desde).num_days() as usize;
            r.por_dia[dia].1 += g.total();
        }
        for i in self.ingresos.iter().filter(|i| dentro(i.fecha)) {
            if i.tipo != TipoIngreso::SaldoInicial {
                match self.dueno(i.cuenta) {
                    Some(Persona::Ella) => r.ingresos_ella += i.monto,
                    Some(Persona::Yo) => r.ingresos_yo += i.monto,
                    None => {}
                }
            }
        }
        r.perdido = self
            .ajustes
            .iter()
            .filter(|a| dentro(a.fecha) && a.monto < 0)
            .map(|a| -a.monto)
            .sum();
        r
    }
}

/// Semana de lunes a domingo que contiene `dia`.
pub fn semana(dia: NaiveDate) -> (NaiveDate, NaiveDate) {
    let lunes = dia - Days::new(dia.weekday().num_days_from_monday().into());
    (lunes, lunes + Days::new(6))
}

pub fn mes(dia: NaiveDate) -> (NaiveDate, NaiveDate) {
    let primero = dia.with_day(1).expect("el día 1 siempre existe");
    (primero, primero + Months::new(1) - Days::new(1))
}

#[cfg(test)]
mod tests {
    use super::*;

    const EFECTIVO_ELLA: u64 = 1;
    const EFECTIVO_YO: u64 = 2;

    fn dia(d: u32) -> NaiveDate {
        NaiveDate::from_ymd_opt(2026, 12, d).unwrap()
    }

    fn hora(d: u32) -> NaiveDateTime {
        dia(d).and_hms_opt(13, 0, 0).unwrap()
    }

    fn compra() -> DatosGasto {
        DatosGasto {
            fecha: hora(12),
            detalle: "2 Maruchan, 1 Monster, 2 Aquarius".into(),
            lugar: "Kiosco".into(),
            salio: vec![(EFECTIVO_ELLA, 1_000_000)],
            prestado: 600_000,
            acreedor: "Juan".into(),
            vence: Some(dia(20)),
            cuotas: 1,
        }
    }

    /// Con Mercado Pago de ella (3) y una Visa tuya (4).
    fn libro() -> Libro {
        let mut l = Libro::default();
        l.agregar_cuenta("Mercado Pago", TipoCuenta::Billetera, Persona::Ella)
            .unwrap();
        l.agregar_cuenta("Visa", TipoCuenta::Tarjeta, Persona::Yo)
            .unwrap();
        l
    }

    #[test]
    fn la_compra_de_ejemplo_genera_la_deuda() {
        let mut l = libro();
        l.agregar_ingreso(hora(1), EFECTIVO_ELLA, TipoIngreso::Sueldo, 5_000_000, "")
            .unwrap();
        l.guardar_gasto(None, compra()).unwrap();

        assert_eq!(l.saldo(EFECTIVO_ELLA), 4_000_000);
        assert_eq!(l.saldo_de(Persona::Ella), 4_000_000);
        assert_eq!(l.saldo(EFECTIVO_YO), 0, "lo prestado ya se gastó");
        assert_eq!(l.deuda_total(), 600_000);
        let r = l.resumen(dia(7), dia(13));
        assert_eq!(
            (r.total, r.de_ella, r.prestado),
            (1_600_000, 1_000_000, 600_000)
        );
    }

    #[test]
    fn cuentas_con_nombre() {
        let mut l = libro();
        assert!(
            l.agregar_cuenta("mercado pago", TipoCuenta::Billetera, Persona::Ella)
                .is_err()
        );
        // Los dos pueden tener una cuenta con el mismo nombre.
        let mp_mio = l
            .agregar_cuenta("Mercado Pago", TipoCuenta::Billetera, Persona::Yo)
            .unwrap();
        assert_eq!(l.etiqueta(mp_mio), "Mercado Pago (Yo)");
        assert_eq!(l.etiqueta(4), "Visa");
        l.agregar_ingreso(hora(1), 3, TipoIngreso::Otro, 100, "").unwrap();
        assert!(l.borrar_cuenta(3).is_err(), "usada no se borra");
        assert!(l.cambiar_cuenta(3, "MP", TipoCuenta::Tarjeta, Persona::Ella).is_err());
        l.cambiar_cuenta(3, "MP", TipoCuenta::Billetera, Persona::Ella)
            .unwrap();
        l.borrar_cuenta(mp_mio).unwrap();
        // Cada uno se queda con al menos una cuenta con saldo.
        assert!(l.borrar_cuenta(EFECTIVO_YO).is_err());
        assert!(
            l.cambiar_cuenta(EFECTIVO_YO, "Efectivo", TipoCuenta::Efectivo, Persona::Ella)
                .is_err()
        );
    }

    #[test]
    fn compra_con_tarjeta_en_cuotas() {
        let mut l = libro();
        l.agregar_ingreso(hora(1), EFECTIVO_YO, TipoIngreso::Sueldo, 10_000_000, "")
            .unwrap();
        let primera = NaiveDate::from_ymd_opt(2027, 1, 10).unwrap();
        l.guardar_gasto(
            None,
            DatosGasto {
                detalle: "Zapatillas".into(),
                salio: vec![(4, 9_000_000)],
                prestado: 0,
                vence: Some(primera),
                cuotas: 3,
                ..compra()
            },
        )
        .unwrap();
        assert_eq!(l.resumen(dia(1), dia(31)).total, 9_000_000);
        assert_eq!(l.resumen(dia(1), dia(31)).mio, 9_000_000);
        assert_eq!(l.saldo(EFECTIVO_YO), 10_000_000);
        let d = l.deudas[0].clone();
        assert_eq!((d.tarjeta, d.acreedor.as_str()), (Some(4), "Visa"));
        assert_eq!((d.valor_cuota(), d.cuota_actual()), (3_000_000, 1));

        l.pagar_deuda(d.id, hora(20), 3_000_000, EFECTIVO_YO).unwrap();
        assert_eq!(l.deudas[0].cuota_actual(), 2);
        assert_eq!(
            l.deudas[0].proximo_vence(),
            NaiveDate::from_ymd_opt(2027, 2, 10)
        );
        assert!(l.pagar_deuda(d.id, hora(21), 100, 4).is_err());
        l.cambiar_cuenta(4, "Visa Galicia", TipoCuenta::Tarjeta, Persona::Yo)
            .unwrap();
        assert_eq!(l.deudas[0].acreedor, "Visa Galicia");
    }

    #[test]
    fn deuda_en_cuotas_que_ya_venia() {
        let mut l = libro();
        l.agregar_deuda(hora(1), "Frávega", "Heladera", 12_000_000, Some(dia(15)), None, 12, 3)
            .unwrap();
        let d = l.deudas[0].clone();
        assert_eq!((d.cuota_actual(), d.restante()), (4, 9_000_000));
        assert_eq!(d.a_pagar_ahora(), 1_000_000);
        assert!(
            l.clone()
                .agregar_deuda(hora(1), "X", "", 100, None, None, 3, 3)
                .is_err()
        );
        l.pagar_deuda(d.id, hora(2), 400_000, EFECTIVO_YO).unwrap();
        assert_eq!(l.deudas[0].cuota_actual(), 4, "un pago parcial no salta de cuota");
        assert_eq!(l.deudas[0].a_pagar_ahora(), 600_000);
    }

    #[test]
    fn una_sola_tarjeta_y_no_junto_con_prestada() {
        let mut l = libro();
        let master = l
            .agregar_cuenta("Master", TipoCuenta::Tarjeta, Persona::Ella)
            .unwrap();
        let dos = DatosGasto {
            salio: vec![(4, 100), (master, 100)],
            prestado: 0,
            ..compra()
        };
        assert!(l.guardar_gasto(None, dos).is_err());
        let mezclada = DatosGasto {
            salio: vec![(4, 100)],
            ..compra()
        };
        assert!(l.guardar_gasto(None, mezclada).is_err());
        assert!(
            l.agregar_ingreso(hora(1), 4, TipoIngreso::Sueldo, 100, "")
                .is_err()
        );
    }

    #[test]
    fn pagar_la_deuda_baja_el_saldo_sin_contar_dos_veces() {
        let mut l = libro();
        l.agregar_ingreso(hora(1), EFECTIVO_YO, TipoIngreso::Otro, 1_000_000, "")
            .unwrap();
        l.guardar_gasto(None, compra()).unwrap();
        let deuda = l.deudas[0].id;

        assert!(l.pagar_deuda(deuda, hora(13), 700_000, EFECTIVO_YO).is_err());
        l.pagar_deuda(deuda, hora(13), 200_000, EFECTIVO_YO).unwrap();
        assert_eq!(l.deuda_total(), 400_000);
        assert_eq!(l.saldo(EFECTIVO_YO), 800_000);
        assert_eq!(l.resumen(dia(1), dia(31)).total, 1_600_000);
    }

    #[test]
    fn corregir_o_borrar_la_compra_actualiza_la_deuda() {
        let mut l = libro();
        let id = l.guardar_gasto(None, compra()).unwrap();

        let corregida = DatosGasto {
            prestado: 650_000,
            ..compra()
        };
        l.guardar_gasto(Some(id), corregida).unwrap();
        assert_eq!(
            (l.gastos.len(), l.deudas.len(), l.deuda_total()),
            (1, 1, 650_000)
        );
        // La parte prestada pasa a la tarjeta, en 6 cuotas.
        let con_tarjeta = DatosGasto {
            salio: vec![(EFECTIVO_ELLA, 1_000_000), (4, 650_000)],
            prestado: 0,
            cuotas: 6,
            ..compra()
        };
        l.guardar_gasto(Some(id), con_tarjeta).unwrap();
        assert_eq!((l.deudas[0].tarjeta, l.deudas[0].cuotas), (Some(4), 6));

        let deuda = l.deudas[0].id;
        assert!(l.borrar_deuda(deuda).is_err());
        l.pagar_deuda(deuda, hora(13), 100_000, EFECTIVO_YO).unwrap();
        assert!(l.borrar_gasto(id).is_err());
        let sin_deuda = DatosGasto {
            prestado: 0,
            ..compra()
        };
        assert!(l.guardar_gasto(Some(id), sin_deuda).is_err());

        let pago = l.deudas[0].pagos[0].id;
        l.borrar_pago(pago);
        l.borrar_gasto(id).unwrap();
        assert!(l.gastos.is_empty() && l.deudas.is_empty());
    }

    #[test]
    fn un_error_no_deja_nada_a_medias() {
        let mut l = libro();
        let sin_nombre = DatosGasto {
            acreedor: " ".into(),
            ..compra()
        };
        assert!(l.guardar_gasto(None, sin_nombre).is_err());
        assert!(l.gastos.is_empty() && l.deudas.is_empty());
    }

    #[test]
    fn prestamo_que_entra_al_saldo() {
        let mut l = libro();
        l.agregar_deuda(hora(2), "Juan", "", 900_000, None, Some(EFECTIVO_YO), 1, 0)
            .unwrap();
        assert_eq!(l.saldo(EFECTIVO_YO), 900_000);
        assert_eq!(l.deuda_total(), 900_000);
    }

    #[test]
    fn pasar_plata_entre_cuentas() {
        let mut l = libro();
        l.agregar_ingreso(hora(1), 3, TipoIngreso::Sueldo, 5_000_000, "")
            .unwrap();
        l.pasar_plata(hora(2), 3, EFECTIVO_ELLA, 1_000_000).unwrap();
        assert_eq!((l.saldo(3), l.saldo(EFECTIVO_ELLA)), (4_000_000, 1_000_000));
        assert_eq!(l.saldo_de(Persona::Ella), 5_000_000);
        assert_eq!(l.resumen(dia(1), dia(31)).total, 0);
        assert!(l.pasar_plata(hora(3), 3, 3, 100).is_err());
        assert!(l.pasar_plata(hora(3), 3, 4, 100).is_err());
        let pase = l.pases[0].id;
        l.borrar_pase(pase);
        assert_eq!(l.saldo(3), 5_000_000);
    }

    #[test]
    fn contar_la_plata_detecta_lo_perdido() {
        let mut l = libro();
        l.contar_plata(hora(1), EFECTIVO_YO, 2_000_000).unwrap();
        assert!(l.ajustes.is_empty(), "la primera vez es el saldo inicial");
        assert_eq!(l.resumen(dia(1), dia(31)).ingresos_yo, 0);

        l.contar_plata(hora(5), EFECTIVO_YO, 1_700_000).unwrap();
        assert_eq!(l.saldo(EFECTIVO_YO), 1_700_000);
        assert_eq!(l.resumen(dia(1), dia(31)).perdido, 300_000);
    }

    #[test]
    fn el_primer_conteo_despues_de_comprar_no_es_un_sobrante() {
        let mut l = libro();
        l.guardar_gasto(None, compra()).unwrap();
        l.contar_plata(hora(13), EFECTIVO_ELLA, 3_000_000).unwrap();
        assert_eq!(l.saldo(EFECTIVO_ELLA), 3_000_000);
        assert!(l.ajustes.is_empty());
        assert_eq!(l.ingresos[0].tipo, TipoIngreso::SaldoInicial);
    }

    #[test]
    fn semanas_de_lunes_a_domingo_y_meses_completos() {
        // El 12/12/2026 es sábado.
        assert_eq!(semana(dia(12)), (dia(7), dia(13)));
        assert_eq!(semana(dia(7)), (dia(7), dia(13)));
        assert_eq!(mes(dia(12)), (dia(1), dia(31)));
        let feb = NaiveDate::from_ymd_opt(2028, 2, 10).unwrap();
        assert_eq!(mes(feb).1.day(), 29);
    }

    #[test]
    fn las_deudas_sin_fecha_van_al_final() {
        let mut l = libro();
        for (quien, vence) in [
            ("sin fecha", None),
            ("tarde", Some(dia(30))),
            ("pronto", Some(dia(14))),
        ] {
            l.agregar_deuda(hora(1), quien, "", 100, vence, None, 1, 0)
                .unwrap();
        }
        let orden: Vec<&str> = l
            .deudas_pendientes()
            .iter()
            .map(|x| x.acreedor.as_str())
            .collect();
        assert_eq!(orden, ["pronto", "tarde", "sin fecha"]);
    }

    #[test]
    fn saldos_en_una_pasada_coinciden_y_casos_borde_no_explotan() {
        let mut l = libro();
        l.agregar_ingreso(hora(1), EFECTIVO_ELLA, TipoIngreso::Sueldo, 5_000_000, "")
            .unwrap();
        l.agregar_deuda(hora(2), "Juan", "Préstamo", 400_000, None, Some(3), 1, 0)
            .unwrap();
        l.pasar_plata(hora(3), EFECTIVO_ELLA, EFECTIVO_YO, 1_000_000)
            .unwrap();
        l.guardar_gasto(None, compra()).unwrap();
        let mapa = l.saldos();
        for c in l.cuentas_con_saldo() {
            assert_eq!(mapa.get(&c.id).copied(), Some(l.saldo(c.id)));
        }

        // Etiqueta con tildes sin distinguir mayúsculas/minúsculas.
        let c1 = l
            .agregar_cuenta("Crédito", TipoCuenta::Tarjeta, Persona::Ella)
            .unwrap();
        let c2 = l
            .agregar_cuenta("crédito", TipoCuenta::Tarjeta, Persona::Yo)
            .unwrap();
        assert_eq!(l.etiqueta(c1), "Crédito (Ella)");
        assert_eq!(l.etiqueta(c2), "crédito (Yo)");

        // Un error al pagar no desperdicia IDs.
        let id_antes = l.ultimo_id;
        assert!(l.pagar_deuda(999_999, hora(4), 100, EFECTIVO_YO).is_err());
        assert_eq!(l.ultimo_id, id_antes);

        // Una deuda con monto 0 o cuotas 0 no divide por cero.
        let cero = Deuda {
            id: 99,
            fecha: hora(1),
            acreedor: "X".into(),
            motivo: String::new(),
            monto: 0,
            vence: None,
            gasto_id: None,
            entro_a: None,
            tarjeta: None,
            cuotas: 3,
            previas: 0,
            pagos: Vec::new(),
        };
        assert_eq!(cero.a_pagar_ahora(), 0);
        assert_eq!(cero.restante(), 0);
    }
}
