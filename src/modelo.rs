//! Las cuentas: qué se guarda y cómo se calcula. No sabe nada de la interfaz.

use crate::dinero::formatear;
use chrono::{Datelike, Days, Months, NaiveDate, NaiveDateTime};
use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum Persona {
    Ella,
    Yo,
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

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct Gasto {
    pub id: u64,
    pub fecha: NaiveDateTime,
    pub detalle: String,
    pub lugar: String,
    pub de_ella: i64,
    pub mio: i64,
    pub prestado: i64,
}

impl Gasto {
    pub fn total(&self) -> i64 {
        self.de_ella + self.mio + self.prestado
    }
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct Ingreso {
    pub id: u64,
    pub fecha: NaiveDateTime,
    pub persona: Persona,
    pub tipo: TipoIngreso,
    pub monto: i64,
    pub nota: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct Pago {
    pub id: u64,
    pub fecha: NaiveDateTime,
    pub monto: i64,
    pub de: Persona,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct Deuda {
    pub id: u64,
    pub fecha: NaiveDateTime,
    pub acreedor: String,
    pub motivo: String,
    pub monto: i64,
    pub vence: Option<NaiveDate>,
    /// Si nació de una compra hecha con plata prestada.
    pub gasto_id: Option<u64>,
    /// Si la plata prestada se sumó al saldo de alguien.
    pub entro_a: Option<Persona>,
    pub pagos: Vec<Pago>,
}

impl Deuda {
    pub fn pagado(&self) -> i64 {
        self.pagos.iter().map(|p| p.monto).sum()
    }

    pub fn restante(&self) -> i64 {
        self.monto - self.pagado()
    }
}

/// Diferencia entre la plata contada y la que dice la app.
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct Ajuste {
    pub id: u64,
    pub fecha: NaiveDateTime,
    pub persona: Persona,
    /// Negativo: faltó plata. Positivo: sobró.
    pub monto: i64,
}

/// Lo que se completa en el formulario de «Anotar».
pub struct DatosGasto {
    pub fecha: NaiveDateTime,
    pub detalle: String,
    pub lugar: String,
    pub de_ella: i64,
    pub mio: i64,
    pub prestado: i64,
    pub acreedor: String,
    pub vence: Option<NaiveDate>,
}

#[derive(Debug, Default, PartialEq)]
pub struct Resumen {
    pub total: i64,
    pub de_ella: i64,
    pub mio: i64,
    pub prestado: i64,
    pub ingresos_ella: i64,
    pub ingresos_yo: i64,
    pub perdido: i64,
    /// Un elemento por día del período, con lo gastado.
    pub por_dia: Vec<(NaiveDate, i64)>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(default)]
pub struct Libro {
    pub version: u32,
    pub ultimo_id: u64,
    pub nombre_ella: String,
    pub nombre_yo: String,
    pub gastos: Vec<Gasto>,
    pub ingresos: Vec<Ingreso>,
    pub deudas: Vec<Deuda>,
    pub ajustes: Vec<Ajuste>,
}

impl Default for Libro {
    fn default() -> Self {
        Self {
            version: 1,
            ultimo_id: 0,
            nombre_ella: "Ella".into(),
            nombre_yo: "Yo".into(),
            gastos: Vec::new(),
            ingresos: Vec::new(),
            deudas: Vec::new(),
            ajustes: Vec::new(),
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

    // ---- Gastos ----

    /// Crea (`id = None`) o corrige un gasto, junto con la deuda que genere.
    pub fn guardar_gasto(&mut self, id: Option<u64>, d: DatosGasto) -> Result<u64, String> {
        if d.detalle.trim().is_empty() {
            return Err("Escribí qué compraste".into());
        }
        if d.de_ella < 0 || d.mio < 0 || d.prestado < 0 {
            return Err("Los montos no pueden ser negativos".into());
        }
        if d.de_ella + d.mio + d.prestado == 0 {
            return Err("Poné cuánto se gastó".into());
        }
        if d.prestado > 0 && d.acreedor.trim().is_empty() {
            return Err("Escribí quién te prestó la plata".into());
        }
        if id.is_some_and(|id| !self.gastos.iter().any(|g| g.id == id)) {
            return Err("Ese gasto ya no existe".into());
        }

        let deuda = id.and_then(|id| self.deudas.iter().position(|x| x.gasto_id == Some(id)));
        let pagado = deuda.map_or(0, |i| self.deudas[i].pagado());
        if d.prestado < pagado {
            return Err(format!(
                "De esa deuda ya pagaste {}. Lo prestado no puede ser menos",
                formatear(pagado)
            ));
        }

        let id = id.unwrap_or_else(|| self.nuevo_id());
        let gasto = Gasto {
            id,
            fecha: d.fecha,
            detalle: d.detalle.trim().to_string(),
            lugar: d.lugar.trim().to_string(),
            de_ella: d.de_ella,
            mio: d.mio,
            prestado: d.prestado,
        };

        match (deuda, d.prestado > 0) {
            (Some(i), true) => {
                let x = &mut self.deudas[i];
                x.fecha = gasto.fecha;
                x.acreedor = d.acreedor.trim().to_string();
                x.motivo = gasto.detalle.clone();
                x.monto = d.prestado;
                x.vence = d.vence;
            }
            (Some(i), false) => {
                self.deudas.remove(i);
            }
            (None, true) => {
                let deuda_id = self.nuevo_id();
                self.deudas.push(Deuda {
                    id: deuda_id,
                    fecha: gasto.fecha,
                    acreedor: d.acreedor.trim().to_string(),
                    motivo: gasto.detalle.clone(),
                    monto: d.prestado,
                    vence: d.vence,
                    gasto_id: Some(id),
                    entro_a: None,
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
        persona: Persona,
        tipo: TipoIngreso,
        monto: i64,
        nota: &str,
    ) -> Result<(), String> {
        if monto <= 0 {
            return Err("Poné cuánta plata entró".into());
        }
        let id = self.nuevo_id();
        self.ingresos.push(Ingreso {
            id,
            fecha,
            persona,
            tipo,
            monto,
            nota: nota.trim().to_string(),
        });
        Ok(())
    }

    pub fn borrar_ingreso(&mut self, id: u64) {
        self.ingresos.retain(|i| i.id != id);
    }

    // ---- Deudas ----

    pub fn agregar_deuda(
        &mut self,
        fecha: NaiveDateTime,
        acreedor: &str,
        motivo: &str,
        monto: i64,
        vence: Option<NaiveDate>,
        entro_a: Option<Persona>,
    ) -> Result<(), String> {
        if acreedor.trim().is_empty() {
            return Err("Escribí a quién le debés".into());
        }
        if monto <= 0 {
            return Err("Poné cuánto debés".into());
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
        de: Persona,
    ) -> Result<(), String> {
        let id = self.nuevo_id();
        let deuda = self
            .deudas
            .iter_mut()
            .find(|x| x.id == deuda_id)
            .ok_or("Esa deuda ya no existe")?;
        if monto <= 0 {
            return Err("Poné cuánto pagaste".into());
        }
        if monto > deuda.restante() {
            return Err(format!("Solo quedan {}", formatear(deuda.restante())));
        }
        deuda.pagos.push(Pago {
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

    /// Primero las que vencen antes; las que no tienen fecha, al final.
    pub fn deudas_pendientes(&self) -> Vec<&Deuda> {
        let mut v: Vec<&Deuda> = self.deudas.iter().filter(|x| x.restante() > 0).collect();
        v.sort_by_key(|x| (x.vence.is_none(), x.vence, x.fecha));
        v
    }

    // ---- Saldos ----

    pub fn saldo(&self, persona: Persona) -> i64 {
        let ingresos: i64 = self
            .ingresos
            .iter()
            .filter(|i| i.persona == persona)
            .map(|i| i.monto)
            .sum();
        let gastos: i64 = self
            .gastos
            .iter()
            .map(|g| match persona {
                Persona::Ella => g.de_ella,
                Persona::Yo => g.mio,
            })
            .sum();
        let pagos: i64 = self
            .deudas
            .iter()
            .flat_map(|x| &x.pagos)
            .filter(|p| p.de == persona)
            .map(|p| p.monto)
            .sum();
        let prestamos: i64 = self
            .deudas
            .iter()
            .filter(|x| x.entro_a == Some(persona))
            .map(|x| x.monto)
            .sum();
        let ajustes: i64 = self
            .ajustes
            .iter()
            .filter(|a| a.persona == persona)
            .map(|a| a.monto)
            .sum();
        ingresos + prestamos + ajustes - gastos - pagos
    }

    /// Si alguna vez se le cargó plata. Sin eso, el saldo no dice nada.
    pub fn tiene_plata_cargada(&self, persona: Persona) -> bool {
        self.ingresos.iter().any(|i| i.persona == persona)
            || self.ajustes.iter().any(|a| a.persona == persona)
            || self.deudas.iter().any(|x| x.entro_a == Some(persona))
    }

    /// Compara la plata contada con el saldo y anota la diferencia.
    /// La primera vez no es plata perdida ni ganada: es el saldo inicial.
    pub fn contar_plata(&mut self, fecha: NaiveDateTime, persona: Persona, contado: i64) -> String {
        let diferencia = contado - self.saldo(persona);
        if diferencia == 0 {
            return "Cuadra justo, no falta nada".into();
        }
        if diferencia > 0 && !self.tiene_plata_cargada(persona) {
            // Si ya había compras anotadas, el saldo inicial las incluye.
            let _ = self.agregar_ingreso(fecha, persona, TipoIngreso::SaldoInicial, diferencia, "");
            return format!("Saldo inicial anotado: ahora hay {}", formatear(contado));
        }
        let id = self.nuevo_id();
        self.ajustes.push(Ajuste {
            id,
            fecha,
            persona,
            monto: diferencia,
        });
        if diferencia < 0 {
            format!(
                "Faltan {}: quedó como plata perdida",
                formatear(-diferencia)
            )
        } else {
            format!("Sobran {}: saldo corregido", formatear(diferencia))
        }
    }

    pub fn borrar_ajuste(&mut self, id: u64) {
        self.ajustes.retain(|a| a.id != id);
    }

    // ---- Resúmenes ----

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
            r.de_ella += g.de_ella;
            r.mio += g.mio;
            r.prestado += g.prestado;
            let dia = (g.fecha.date() - desde).num_days() as usize;
            r.por_dia[dia].1 += g.total();
        }
        for i in self.ingresos.iter().filter(|i| dentro(i.fecha)) {
            if i.tipo != TipoIngreso::SaldoInicial {
                match i.persona {
                    Persona::Ella => r.ingresos_ella += i.monto,
                    Persona::Yo => r.ingresos_yo += i.monto,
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
            de_ella: 1_000_000,
            mio: 0,
            prestado: 600_000,
            acreedor: "Juan".into(),
            vence: Some(dia(20)),
        }
    }

    #[test]
    fn la_compra_de_ejemplo_genera_la_deuda() {
        let mut l = Libro::default();
        l.agregar_ingreso(hora(1), Persona::Ella, TipoIngreso::Sueldo, 5_000_000, "")
            .unwrap();
        l.guardar_gasto(None, compra()).unwrap();

        assert_eq!(l.saldo(Persona::Ella), 4_000_000);
        assert_eq!(l.saldo(Persona::Yo), 0, "lo prestado ya se gastó");
        assert_eq!(l.deuda_total(), 600_000);
        let r = l.resumen(dia(7), dia(13));
        assert_eq!(
            (r.total, r.de_ella, r.prestado),
            (1_600_000, 1_000_000, 600_000)
        );
    }

    #[test]
    fn pagar_la_deuda_baja_el_saldo_sin_contar_dos_veces() {
        let mut l = Libro::default();
        l.agregar_ingreso(hora(1), Persona::Yo, TipoIngreso::Otro, 1_000_000, "")
            .unwrap();
        l.guardar_gasto(None, compra()).unwrap();
        let deuda = l.deudas[0].id;

        assert!(
            l.pagar_deuda(deuda, hora(13), 700_000, Persona::Yo)
                .is_err()
        );
        l.pagar_deuda(deuda, hora(13), 200_000, Persona::Yo)
            .unwrap();
        assert_eq!(l.deuda_total(), 400_000);
        assert_eq!(l.saldo(Persona::Yo), 800_000);
        assert_eq!(l.resumen(dia(1), dia(31)).total, 1_600_000);
    }

    #[test]
    fn corregir_o_borrar_la_compra_actualiza_la_deuda() {
        let mut l = Libro::default();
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

        let deuda = l.deudas[0].id;
        assert!(l.borrar_deuda(deuda).is_err());
        l.pagar_deuda(deuda, hora(13), 100_000, Persona::Yo)
            .unwrap();
        assert!(l.borrar_gasto(id).is_err());
        let sin_prestamo = DatosGasto {
            prestado: 0,
            ..compra()
        };
        assert!(l.guardar_gasto(Some(id), sin_prestamo).is_err());

        let pago = l.deudas[0].pagos[0].id;
        l.borrar_pago(pago);
        l.borrar_gasto(id).unwrap();
        assert!(l.gastos.is_empty() && l.deudas.is_empty());
    }

    #[test]
    fn un_error_no_deja_nada_a_medias() {
        let mut l = Libro::default();
        let sin_nombre = DatosGasto {
            acreedor: " ".into(),
            ..compra()
        };
        assert!(l.guardar_gasto(None, sin_nombre).is_err());
        assert!(l.gastos.is_empty() && l.deudas.is_empty());
    }

    #[test]
    fn prestamo_que_entra_al_saldo() {
        let mut l = Libro::default();
        l.agregar_deuda(hora(2), "Juan", "", 900_000, None, Some(Persona::Yo))
            .unwrap();
        assert_eq!(l.saldo(Persona::Yo), 900_000);
        assert_eq!(l.deuda_total(), 900_000);
    }

    #[test]
    fn contar_la_plata_detecta_lo_perdido() {
        let mut l = Libro::default();
        l.contar_plata(hora(1), Persona::Yo, 2_000_000);
        assert!(l.ajustes.is_empty(), "la primera vez es el saldo inicial");
        assert_eq!(l.resumen(dia(1), dia(31)).ingresos_yo, 0);

        l.contar_plata(hora(5), Persona::Yo, 1_700_000);
        assert_eq!(l.saldo(Persona::Yo), 1_700_000);
        assert_eq!(l.resumen(dia(1), dia(31)).perdido, 300_000);
    }

    #[test]
    fn el_primer_conteo_despues_de_comprar_no_es_un_sobrante() {
        let mut l = Libro::default();
        l.guardar_gasto(None, compra()).unwrap();
        l.contar_plata(hora(13), Persona::Ella, 3_000_000);
        assert_eq!(l.saldo(Persona::Ella), 3_000_000);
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
        let mut l = Libro::default();
        for (quien, vence) in [
            ("sin fecha", None),
            ("tarde", Some(dia(30))),
            ("pronto", Some(dia(14))),
        ] {
            l.agregar_deuda(hora(1), quien, "", 100, vence, None)
                .unwrap();
        }
        let orden: Vec<&str> = l
            .deudas_pendientes()
            .iter()
            .map(|x| x.acreedor.as_str())
            .collect();
        assert_eq!(orden, ["pronto", "tarde", "sin fecha"]);
    }
}
