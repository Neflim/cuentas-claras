//! Lee el archivo de datos, también el de la primera versión.
//!
//! La versión 1 tenía un solo saldo por persona. Al abrirla, cada uno pasa a
//! tener una cuenta «Efectivo» con todo lo que tenía anotado.

use crate::modelo::{
    Ajuste, Cuenta, Deuda, Gasto, Ingreso, Libro, Pago, Parte, Persona, TipoCuenta, TipoIngreso,
};
use chrono::{NaiveDate, NaiveDateTime};
use serde::Deserialize;

pub fn leer(texto: &str) -> Result<Libro, String> {
    let valor: serde_json::Value =
        serde_json::from_str(texto).map_err(|e| format!("No es un archivo válido ({e})"))?;
    if valor.get("app").is_some() {
        return Err("Ese archivo es de Cuentas Claras Individual, no de esta app".into());
    }
    let version = valor.get("version").and_then(|v| v.as_u64()).unwrap_or(1);
    let mut libro = match version {
        1 => {
            let viejo: V1 = serde_json::from_value(valor).map_err(|e| e.to_string())?;
            viejo.pasar()
        }
        2 => serde_json::from_value(valor).map_err(|e| e.to_string())?,
        0 => return Err("No es un archivo válido".into()),
        _ => {
            return Err(
                "Esos datos son de una versión más nueva de la app: actualizala primero".into(),
            );
        }
    };
    libro.normalizar_al_cargar()?;
    Ok(libro)
}

#[derive(Deserialize)]
struct V1 {
    #[serde(default)]
    ultimo_id: u64,
    #[serde(default = "ella")]
    nombre_ella: String,
    #[serde(default = "yo")]
    nombre_yo: String,
    #[serde(default)]
    gastos: Vec<GastoV1>,
    #[serde(default)]
    ingresos: Vec<IngresoV1>,
    #[serde(default)]
    deudas: Vec<DeudaV1>,
    #[serde(default)]
    ajustes: Vec<AjusteV1>,
}

fn ella() -> String {
    "Ella".into()
}

fn yo() -> String {
    "Yo".into()
}

#[derive(Deserialize)]
struct GastoV1 {
    id: u64,
    fecha: NaiveDateTime,
    detalle: String,
    lugar: String,
    de_ella: i64,
    mio: i64,
    prestado: i64,
}

#[derive(Deserialize)]
struct IngresoV1 {
    id: u64,
    fecha: NaiveDateTime,
    persona: Persona,
    tipo: TipoIngreso,
    monto: i64,
    nota: String,
}

#[derive(Deserialize)]
struct PagoV1 {
    id: u64,
    fecha: NaiveDateTime,
    monto: i64,
    de: Persona,
}

#[derive(Deserialize)]
struct DeudaV1 {
    id: u64,
    fecha: NaiveDateTime,
    acreedor: String,
    motivo: String,
    monto: i64,
    vence: Option<NaiveDate>,
    gasto_id: Option<u64>,
    entro_a: Option<Persona>,
    pagos: Vec<PagoV1>,
}

#[derive(Deserialize)]
struct AjusteV1 {
    id: u64,
    fecha: NaiveDateTime,
    persona: Persona,
    monto: i64,
}

impl V1 {
    fn pasar(self) -> Libro {
        // Ids nuevos, después de los que ya había (aunque ultimo_id haya quedado bajo).
        let max_existente = self
            .gastos
            .iter()
            .map(|g| g.id)
            .chain(self.ingresos.iter().map(|i| i.id))
            .chain(self.deudas.iter().map(|d| d.id))
            .chain(self.deudas.iter().flat_map(|d| d.pagos.iter().map(|p| p.id)))
            .chain(self.ajustes.iter().map(|a| a.id))
            .max()
            .unwrap_or(0);
        let base = self.ultimo_id.max(max_existente);
        let id_ella = base + 1;
        let id_yo = base + 2;
        let cuenta = |p: Persona| match p {
            Persona::Ella => id_ella,
            Persona::Yo => id_yo,
        };
        let efectivo = |id, dueno| Cuenta {
            id,
            nombre: "Efectivo".into(),
            tipo: TipoCuenta::Efectivo,
            dueno,
        };
        Libro {
            version: 2,
            ultimo_id: id_yo,
            nombre_ella: self.nombre_ella,
            nombre_yo: self.nombre_yo,
            cuentas: vec![efectivo(id_ella, Persona::Ella), efectivo(id_yo, Persona::Yo)],
            gastos: self
                .gastos
                .into_iter()
                .map(|g| Gasto {
                    id: g.id,
                    fecha: g.fecha,
                    detalle: g.detalle,
                    lugar: g.lugar,
                    salio: [(id_ella, g.de_ella), (id_yo, g.mio)]
                        .into_iter()
                        .filter(|(_, m)| *m != 0)
                        .map(|(cuenta, monto)| Parte { cuenta, monto })
                        .collect(),
                    prestado: g.prestado,
                })
                .collect(),
            ingresos: self
                .ingresos
                .into_iter()
                .map(|i| Ingreso {
                    id: i.id,
                    fecha: i.fecha,
                    cuenta: cuenta(i.persona),
                    tipo: i.tipo,
                    monto: i.monto,
                    nota: i.nota,
                })
                .collect(),
            deudas: self
                .deudas
                .into_iter()
                .map(|d| Deuda {
                    id: d.id,
                    fecha: d.fecha,
                    acreedor: d.acreedor,
                    motivo: d.motivo,
                    monto: d.monto,
                    vence: d.vence,
                    gasto_id: d.gasto_id,
                    entro_a: d.entro_a.map(cuenta),
                    tarjeta: None,
                    cuotas: 1,
                    previas: 0,
                    pagos: d
                        .pagos
                        .into_iter()
                        .map(|p| Pago {
                            id: p.id,
                            fecha: p.fecha,
                            monto: p.monto,
                            de: cuenta(p.de),
                        })
                        .collect(),
                })
                .collect(),
            ajustes: self
                .ajustes
                .into_iter()
                .map(|a| Ajuste {
                    id: a.id,
                    fecha: a.fecha,
                    cuenta: cuenta(a.persona),
                    monto: a.monto,
                })
                .collect(),
            pases: Vec::new(),
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    /// El mismo archivo de ejemplo que usan las pruebas de Android.
    const VERSION_1: &str = include_str!("../pruebas/datos-version-1.json");

    #[test]
    fn pasa_los_datos_de_la_primera_version() {
        let l = leer(VERSION_1).unwrap();
        assert_eq!(l.cuentas.len(), 2);
        let ella = l.cuentas[0].id;
        let yo = l.cuentas[1].id;
        assert_eq!(l.saldo(ella), 49_000_000);
        assert_eq!(l.saldo(yo), 1_600_000);
        assert_eq!(l.saldo_de(Persona::Yo), 1_600_000);
        assert_eq!(l.deuda_total(), 400_000);
        assert!(l.ultimo_id > l.cuentas.iter().map(|c| c.id).max().unwrap() - 1);

        // Guardado y vuelto a leer queda igual.
        let texto = serde_json::to_string_pretty(&l).unwrap();
        assert_eq!(leer(&texto).unwrap(), l);
    }

    #[test]
    fn no_abre_otros_archivos() {
        assert!(leer("{roto").is_err());
        assert!(leer(r#"{"app": "cuentas-claras-individual", "version": 2}"#).is_err());
        assert!(leer(r#"{"version": 0}"#).is_err());
        assert!(leer(r#"{"version": 3}"#).is_err());
        assert!(leer(r#"{"version": 2, "cuentas": []}"#).is_err());
    }
}
