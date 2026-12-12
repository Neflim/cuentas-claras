//! Exporta todos los movimientos a un CSV que Excel abre con doble clic.

use crate::modelo::Libro;
use chrono::NaiveDateTime;

pub fn csv(libro: &Libro) -> String {
    // Fecha, movimiento, detalle, lugar, de ella, mío, prestado, total.
    let mut filas: Vec<(NaiveDateTime, [String; 7])> = Vec::new();
    let monto = |c: i64| match c {
        0 => String::new(),
        c => crate::dinero::formatear(c).replace(['$', '.'], ""),
    };
    let en = |persona, propia, c| {
        if persona == propia {
            monto(c)
        } else {
            String::new()
        }
    };
    use crate::modelo::Persona::{Ella, Yo};

    for g in &libro.gastos {
        filas.push((
            g.fecha,
            [
                "Gasto".into(),
                g.detalle.clone(),
                g.lugar.clone(),
                monto(g.de_ella),
                monto(g.mio),
                monto(g.prestado),
                monto(g.total()),
            ],
        ));
    }
    for i in &libro.ingresos {
        filas.push((
            i.fecha,
            [
                i.tipo.etiqueta().into(),
                i.nota.clone(),
                String::new(),
                en(i.persona, Ella, i.monto),
                en(i.persona, Yo, i.monto),
                String::new(),
                monto(i.monto),
            ],
        ));
    }
    for d in &libro.deudas {
        for p in &d.pagos {
            filas.push((
                p.fecha,
                [
                    "Pago de deuda".into(),
                    d.motivo.clone(),
                    d.acreedor.clone(),
                    en(p.de, Ella, p.monto),
                    en(p.de, Yo, p.monto),
                    String::new(),
                    monto(p.monto),
                ],
            ));
        }
    }
    for a in &libro.ajustes {
        let nombre = if a.monto < 0 {
            "Plata perdida"
        } else {
            "Sobrante"
        };
        filas.push((
            a.fecha,
            [
                nombre.into(),
                String::new(),
                String::new(),
                en(a.persona, Ella, a.monto),
                en(a.persona, Yo, a.monto),
                String::new(),
                monto(a.monto),
            ],
        ));
    }
    filas.sort_by_key(|f| f.0);

    // Un texto que empieza con = + - @ Excel lo tomaría como fórmula.
    let celda = |texto: &str| {
        let es_formula = texto.starts_with(['=', '+', '@'])
            || (texto.starts_with('-') && texto.parse::<f64>().is_err() && !texto.contains(','));
        let prefijo = if es_formula { "'" } else { "" };
        format!("\"{prefijo}{}\"", texto.replace('"', "\"\""))
    };

    let mut salida = format!(
        "\u{feff}Fecha;Hora;Movimiento;Detalle;Dónde / a quién;{};{};Prestado;Total\r\n",
        libro.nombre_ella, libro.nombre_yo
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
                    de_ella: 1_000_000,
                    mio: 0,
                    prestado: 600_050,
                    acreedor: "Juan".into(),
                    vence: None,
                },
            )
            .unwrap();
        let texto = csv(&libro);
        assert!(texto.contains(
            "12/12/2026;13:14;\"Gasto\";\"'=2 \"\"Monster\"\"\";\"Kiosco\";\"10000\";\"\";\"6000,50\";\"16000,50\""
        ));
    }
}
