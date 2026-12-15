//! La plata se guarda en centavos (`i64`) para que las sumas den exactas.

/// Tope por movimiento: un billón de pesos. Evita errores de tipeo y desbordes.
pub const MAXIMO: i64 = 100_000_000_000_000;

/// Entiende lo que uno escribe a mano: `10000`, `10.000`, `10mil`, `10 mil`,
/// `10k`, `$ 6.500,50`, `10.50`, `1,5 mil`. Vacío vale cero.
pub fn parsear(texto: &str) -> Result<i64, String> {
    let mut t = texto.trim().to_lowercase().replace([' ', '$'], "");
    if t.is_empty() {
        return Ok(0);
    }

    let mut multiplicador: i64 = 1;
    for sufijo in ["mil", "k"] {
        if let Some(resto) = t.strip_suffix(sufijo) {
            t = resto.to_string();
            multiplicador = 1000;
            break;
        }
    }

    let error = || format!("No entiendo el monto «{}»", texto.trim());

    // Muchos teclados numéricos tienen punto y no coma: un solo punto con una o
    // dos cifras detrás son centavos (10.50). Con tres cifras son miles (10.500).
    // Con «mil» también vale: 1.5mil = 1500.
    if !t.contains(',')
        && t.matches('.').count() == 1
        && let Some((_, decimales)) = t.split_once('.')
        && (decimales.len() <= 2 && (multiplicador > 1 || !decimales.is_empty()))
    {
        t = t.replacen('.', ",", 1);
    }

    let (entero, decimales) = match t.split_once(',') {
        Some((e, d)) => (e, d),
        None => (t.as_str(), ""),
    };
    let solo_digitos = |s: &str| s.chars().all(|c| c.is_ascii_digit());

    // Los puntos separan miles: tienen que ir de a tres cifras.
    let grupos: Vec<&str> = entero.split('.').collect();
    let miles_bien = grupos.len() == 1
        || (!grupos[0].is_empty()
            && grupos[0].len() <= 3
            && grupos[1..].iter().all(|g| g.len() == 3));
    if !miles_bien {
        return Err(format!("{}. Para los centavos usá coma", error()));
    }
    let entero = grupos.concat();

    if entero.is_empty()
        || !solo_digitos(&entero)
        || decimales.len() > 2
        || !solo_digitos(decimales)
    {
        return Err(error());
    }

    let pesos: i64 = entero.parse().map_err(|_| error())?;
    let centavos: i64 = format!("{decimales:0<2}").parse().map_err(|_| error())?;
    pesos
        .checked_mul(100)
        .and_then(|v| v.checked_add(centavos))
        .and_then(|v| v.checked_mul(multiplicador))
        .filter(|v| *v <= MAXIMO)
        .ok_or_else(|| "Ese monto es demasiado grande".to_string())
}

/// `1234550` → `$12.345,50`. Los centavos solo aparecen si no son cero.
pub fn formatear(centavos: i64) -> String {
    let signo = if centavos < 0 { "-" } else { "" };
    let abs = centavos.unsigned_abs();
    let digitos = (abs / 100).to_string();
    let mut pesos = String::new();
    for (i, c) in digitos.chars().enumerate() {
        if i > 0 && (digitos.len() - i).is_multiple_of(3) {
            pesos.push('.');
        }
        pesos.push(c);
    }
    match abs % 100 {
        0 => format!("{signo}${pesos}"),
        c => format!("{signo}${pesos},{c:02}"),
    }
}

/// Para volver a cargar un monto en un campo de texto.
pub fn para_editar(centavos: i64) -> String {
    if centavos == 0 {
        String::new()
    } else {
        formatear(centavos).replace('$', "")
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn entiende_las_formas_de_escribir_plata() {
        for (texto, pesos) in [
            ("10000", 10_000),
            ("10.000", 10_000),
            ("10mil", 10_000),
            ("10 mil", 10_000),
            ("10k", 10_000),
            ("$ 6.000", 6_000),
            ("1,5 mil", 1_500),
            ("1.5mil", 1_500),
            ("1.250.000", 1_250_000),
            ("6", 6),
            ("", 0),
        ] {
            assert_eq!(parsear(texto), Ok(pesos * 100), "{texto}");
        }
        assert_eq!(parsear("6.500,50"), Ok(650_050));
        assert_eq!(parsear("0,5"), Ok(50));
        // Con punto, como en los teclados que no tienen coma.
        assert_eq!(parsear("10.50"), Ok(1_050));
        assert_eq!(parsear("10.5"), Ok(1_050));
    }

    #[test]
    fn rechaza_lo_ambiguo() {
        for texto in [
            "10.",
            "1.5.0",
            "1.00.000",
            "abc",
            "-500",
            "1,234",
            "mil",
            ",5",
            "99999999999999999",
        ] {
            assert!(parsear(texto).is_err(), "{texto}");
        }
    }

    #[test]
    fn formatea_a_la_argentina() {
        assert_eq!(formatear(1_000_000), "$10.000");
        assert_eq!(formatear(-650_050), "-$6.500,50");
        assert_eq!(formatear(0), "$0");
        assert_eq!(para_editar(123_456_700), "1.234.567");
    }
}
