//! Leer y escribir fechas como se usan acá: día/mes/año, semana en español.

use chrono::{Datelike, Local, NaiveDate, NaiveDateTime, NaiveTime, Timelike};

const DIAS: [&str; 7] = ["lun", "mar", "mié", "jue", "vie", "sáb", "dom"];
const MESES: [&str; 12] = [
    "enero",
    "febrero",
    "marzo",
    "abril",
    "mayo",
    "junio",
    "julio",
    "agosto",
    "septiembre",
    "octubre",
    "noviembre",
    "diciembre",
];

pub fn ahora() -> NaiveDateTime {
    let n = Local::now().naive_local();
    n.with_nanosecond(0).unwrap_or(n)
}

pub fn hoy() -> NaiveDate {
    Local::now().date_naive()
}

/// `sáb 12/12`
pub fn corta(f: NaiveDate) -> String {
    let dia = DIAS[f.weekday().num_days_from_monday() as usize];
    format!("{dia} {:02}/{:02}", f.day(), f.month())
}

pub fn completa(f: NaiveDate) -> String {
    f.format("%d/%m/%Y").to_string()
}

pub fn nombre_mes(f: NaiveDate) -> String {
    format!("{} {}", MESES[f.month0() as usize], f.year())
}

/// Acepta `12`, `12/12` o `12/12/2026`. Lo que falte se toma de `base`.
/// Vacío devuelve `None`.
pub fn parsear_fecha(texto: &str, base: NaiveDate) -> Result<Option<NaiveDate>, String> {
    let t = texto.trim();
    if t.is_empty() {
        return Ok(None);
    }
    let error = || format!("No entiendo la fecha «{t}». Usá día/mes");
    let partes: Vec<u32> = t
        .split(['/', '-'])
        .map(|p| p.trim().parse::<u32>())
        .collect::<Result<_, _>>()
        .map_err(|_| error())?;
    let (dia, mes, anio) = match partes[..] {
        [d] => (d, base.month(), base.year()),
        [d, m] => (d, m, base.year()),
        [d, m, a] if a < 100 => (d, m, 2000 + a as i32),
        [d, m, a] if (2000..2100).contains(&a) => (d, m, a as i32),
        _ => return Err(error()),
    };
    NaiveDate::from_ymd_opt(anio, mes, dia)
        .map(Some)
        .ok_or_else(error)
}

/// Fecha de vencimiento: si se escribe un día sin año que ya pasó hace rato,
/// se entiende que es del año que viene (en diciembre, `5/1` es enero).
pub fn parsear_vencimiento(texto: &str, hoy: NaiveDate) -> Result<Option<NaiveDate>, String> {
    let fecha = parsear_fecha(texto, hoy)?;
    let sin_anio = texto.trim().split(['/', '-']).count() < 3;
    Ok(fecha.map(|f| {
        if sin_anio && (hoy - f).num_days() > 180 {
            f.with_year(f.year() + 1).unwrap_or(f)
        } else {
            f
        }
    }))
}

/// Acepta `14` o `14:30`. Vacío devuelve `None`.
pub fn parsear_hora(texto: &str) -> Result<Option<NaiveTime>, String> {
    let t = texto.trim();
    if t.is_empty() {
        return Ok(None);
    }
    let (h, m) = t.split_once([':', '.']).unwrap_or((t, "0"));
    h.parse()
        .ok()
        .zip(m.parse().ok())
        .and_then(|(h, m)| NaiveTime::from_hms_opt(h, m, 0))
        .map(Some)
        .ok_or_else(|| format!("No entiendo la hora «{t}». Usá 14:30"))
}

/// Cuánto falta para pagar, y si ya es urgente.
pub fn vencimiento(vence: NaiveDate, hoy: NaiveDate) -> (String, Urgencia) {
    let dias = (vence - hoy).num_days();
    let fecha = corta(vence);
    match dias {
        ..=-2 => (
            format!("Venció hace {} días ({fecha})", -dias),
            Urgencia::Vencida,
        ),
        -1 => (format!("Venció ayer ({fecha})"), Urgencia::Vencida),
        0 => ("Vence hoy".to_string(), Urgencia::Pronto),
        1 => (format!("Vence mañana ({fecha})"), Urgencia::Pronto),
        2..=7 => (format!("Vence en {dias} días ({fecha})"), Urgencia::Pronto),
        _ => (format!("Vence el {}", completa(vence)), Urgencia::Tranqui),
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Urgencia {
    Vencida,
    Pronto,
    Tranqui,
}

#[cfg(test)]
mod tests {
    use super::*;

    fn f(a: i32, m: u32, d: u32) -> NaiveDate {
        NaiveDate::from_ymd_opt(a, m, d).unwrap()
    }

    #[test]
    fn completa_lo_que_falta_de_la_fecha() {
        let base = f(2026, 12, 12);
        assert_eq!(parsear_fecha("5", base), Ok(Some(f(2026, 12, 5))));
        assert_eq!(parsear_fecha("3/11", base), Ok(Some(f(2026, 11, 3))));
        assert_eq!(parsear_fecha("3/11/25", base), Ok(Some(f(2025, 11, 3))));
        assert_eq!(parsear_fecha(" ", base), Ok(None));
        assert!(parsear_fecha("31/2", base).is_err());
        assert!(parsear_fecha("ayer", base).is_err());
    }

    #[test]
    fn un_vencimiento_en_enero_cargado_en_diciembre_es_del_anio_que_viene() {
        let hoy = f(2026, 12, 12);
        assert_eq!(parsear_vencimiento("5/1", hoy), Ok(Some(f(2027, 1, 5))));
        assert_eq!(parsear_vencimiento("1/12", hoy), Ok(Some(f(2026, 12, 1))));
    }

    #[test]
    fn horas() {
        assert_eq!(parsear_hora("14:05"), Ok(NaiveTime::from_hms_opt(14, 5, 0)));
        assert_eq!(parsear_hora("9"), Ok(NaiveTime::from_hms_opt(9, 0, 0)));
        assert!(parsear_hora("25:00").is_err());
    }
}
