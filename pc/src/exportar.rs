//! Exporta todos los movimientos a un CSV que Excel abre con doble clic.

use crate::modelo::{Deuda, Libro};
use chrono::NaiveDateTime;
use std::collections::HashMap;

fn es_numero_negativo(s: &str) -> bool {
    let Some(resto) = s.strip_prefix('-') else {
        return false;
    };
    let mut partes = resto.split(',');
    let entero = partes.next().unwrap_or("");
    let decimales = partes.next();
    if partes.next().is_some()
        || entero.is_empty()
        || !entero.bytes().all(|b| b.is_ascii_digit())
    {
        return false;
    }
    match decimales {
        None => true,
        Some(d) => (1..=2).contains(&d.len()) && d.bytes().all(|b| b.is_ascii_digit()),
    }
}

pub fn csv(libro: &Libro) -> String {
    let monto = |c: i64| match c {
        0 => String::new(),
        c => crate::dinero::formatear(c).replace(['$', '.'], ""),
    };
    // Una columna por cuenta, con el monto solo en las que corresponde.
    let columnas = |montos: &[(u64, i64)]| -> Vec<String> {
        libro
            .cuentas
            .iter()
            .map(|c| {
                monto(
                    montos
                        .iter()
                        .filter(|(id, _)| *id == c.id)
                        .map(|(_, m)| m)
                        .sum(),
                )
            })
            .collect()
    };

    // Fecha, y después: movimiento, detalle, lugar, una por cuenta, prestado, total.
    let mut filas: Vec<(NaiveDateTime, Vec<String>)> = Vec::new();
    let mut fila = |fecha, inicio: [String; 3], cuentas: Vec<String>, fin: [String; 2]| {
        filas.push((fecha, inicio.into_iter().chain(cuentas).chain(fin).collect()));
    };

    let deudas_por_gasto: HashMap<u64, &Deuda> = libro
        .deudas
        .iter()
        .filter_map(|d| d.gasto_id.map(|id| (id, d)))
        .collect();

    for g in &libro.gastos {
        let deuda = deudas_por_gasto.get(&g.id).copied();
        let detalle = match deuda {
            Some(d) if d.en_cuotas() => format!("{} ({} cuotas)", g.detalle, d.cuotas),
            _ => g.detalle.clone(),
        };
        let partes: Vec<(u64, i64)> = g.salio.iter().map(|p| (p.cuenta, p.monto)).collect();
        fila(
            g.fecha,
            ["Gasto".into(), detalle, g.lugar.clone()],
            columnas(&partes),
            [monto(g.prestado), monto(g.total())],
        );
    }
    for i in &libro.ingresos {
        fila(
            i.fecha,
            [i.tipo.etiqueta().into(), i.nota.clone(), String::new()],
            columnas(&[(i.cuenta, i.monto)]),
            [String::new(), monto(i.monto)],
        );
    }
    for d in &libro.deudas {
        if let Some(cuenta) = d.entro_a {
            fila(
                d.fecha,
                ["Préstamo".into(), d.motivo.clone(), d.acreedor.clone()],
                columnas(&[(cuenta, d.monto)]),
                [String::new(), monto(d.monto)],
            );
        }
        for p in &d.pagos {
            fila(
                p.fecha,
                ["Pago de deuda".into(), d.motivo.clone(), d.acreedor.clone()],
                columnas(&[(p.de, p.monto)]),
                [String::new(), monto(p.monto)],
            );
        }
    }
    for a in &libro.ajustes {
        let nombre = if a.monto < 0 {
            "Plata perdida"
        } else {
            "Sobrante"
        };
        fila(
            a.fecha,
            [nombre.into(), String::new(), String::new()],
            columnas(&[(a.cuenta, a.monto)]),
            [String::new(), monto(a.monto)],
        );
    }
    for p in &libro.pases {
        // Resta en la cuenta de donde salió y suma en la otra.
        fila(
            p.fecha,
            [
                "Pase".into(),
                format!("{} a {}", libro.etiqueta(p.de), libro.etiqueta(p.a)),
                String::new(),
            ],
            columnas(&[(p.de, -p.monto), (p.a, p.monto)]),
            [String::new(), String::new()],
        );
    }
    filas.sort_by_key(|f| f.0);

    // Un texto que empieza con = + - @ (o control) Excel lo tomaría como fórmula.
    let celda = |texto: &str| {
        let es_formula = texto.starts_with(['=', '+', '@', '\t', '\r'])
            || (texto.starts_with('-') && !es_numero_negativo(texto));
        let prefijo = if es_formula { "'" } else { "" };
        format!("\"{prefijo}{}\"", texto.replace('"', "\"\""))
    };

    let cuentas: Vec<String> = libro
        .cuentas
        .iter()
        .map(|c| celda(&format!("{} ({})", c.nombre, libro.nombre(c.dueno))))
        .collect();
    let mut salida = format!(
        "\u{feff}Fecha;Hora;Movimiento;Detalle;Dónde / a quién;{};Prestado;Total\r\n",
        cuentas.join(";")
    );
    for (fecha, columnas) in filas {
        let resto: Vec<String> = columnas.iter().map(|c| celda(c)).collect();
        salida.push_str(&format!(
            "{};{};{}\r\n",
            fecha.format("%d/%m/%Y"),
            fecha.format("%H:%M"),
            resto.join(";")
        ));
    }
    salida
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::modelo::DatosGasto;

    #[test]
    fn exporta_el_gasto_con_sus_partes() {
        let mut libro = Libro::default();
        let fecha = chrono::NaiveDate::from_ymd_opt(2026, 12, 12)
            .unwrap()
            .and_hms_opt(13, 14, 0)
            .unwrap();
        libro
            .guardar_gasto(
                None,
                DatosGasto {
                    fecha,
                    detalle: "=2 \"Monster\"".into(),
                    lugar: "Kiosco".into(),
                    salio: vec![(1, 1_000_000)],
                    prestado: 600_050,
                    acreedor: "Juan".into(),
                    vence: None,
                    cuotas: 1,
                },
            )
            .unwrap();
        let texto = csv(&libro);
        assert!(texto.contains("\"Efectivo (Ella)\";\"Efectivo (Yo)\";Prestado;Total"));
        assert!(texto.contains(
            "12/12/2026;13:14;\"Gasto\";\"'=2 \"\"Monster\"\"\";\"Kiosco\";\"10000\";\"\";\"6000,50\";\"16000,50\""
        ));
    }

    #[test]
    fn protege_formulas_con_guion_y_exporta_prestamos_ingresados() {
        let mut libro = Libro::default();
        let fecha = chrono::NaiveDate::from_ymd_opt(2026, 12, 12)
            .unwrap()
            .and_hms_opt(14, 0, 0)
            .unwrap();
        libro
            .agregar_deuda(fecha, "Juan", "-SUM(A1,A2)", 500_000, None, Some(2), 1, 0)
            .unwrap();
        let texto = csv(&libro);
        assert!(texto.contains(
            "12/12/2026;14:00;\"Préstamo\";\"'-SUM(A1,A2)\";\"Juan\";\"\";\"5000\";\"\";\"5000\""
        ));
    }
}
