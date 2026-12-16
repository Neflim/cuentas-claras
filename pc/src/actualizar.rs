//! Revisión y auto-actualización en 1 clic desde `versiones.json` (Cloudflare Pages)
//! y el binario oficial de GitHub Releases. Solo consulta internet cuando el usuario lo pide.

use std::fs;
use std::path::{Path, PathBuf};
use std::process::Command;
use std::time::Duration;

use serde_json::Value;

pub const VERSION_ACTUAL: &str = env!("CARGO_PKG_VERSION");
pub const URL_PAGINA: &str = "https://cuentas-claras-f2x.pages.dev";
const URL_VERSIONES: &str = "https://cuentas-claras-f2x.pages.dev/versiones.json";
const PREFIJO_DESCARGA: &str = "https://github.com/Neflim/cuentas-claras/releases/download/";
const TAMANO_MINIMO: u64 = 200 * 1024;
const TAMANO_MAXIMO: u64 = 80 * 1024 * 1024;

#[cfg(windows)]
const CLAVE_PLATAFORMA: &str = "pc";
#[cfg(not(windows))]
const CLAVE_PLATAFORMA: &str = "linux";

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Disponible {
    pub version: String,
    pub url_binario: Option<String>,
    pub tamano: Option<u64>,
}

/// Borra los restos `.viejo` / `.nuevo` que deja una auto-actualización anterior.
pub fn limpiar_restos(reintentar: bool) {
    let Ok(exe) = std::env::current_exe() else {
        return;
    };
    let viejo = ruta_con_sufijo(&exe, ".viejo");
    let nuevo = ruta_con_sufijo(&exe, ".nuevo");
    let intentos = if reintentar { 15 } else { 1 };
    for _ in 0..intentos {
        let _ = fs::remove_file(&nuevo);
        match fs::remove_file(&viejo) {
            Ok(()) => break,
            Err(e) if e.kind() == std::io::ErrorKind::NotFound => break,
            Err(_) if reintentar => std::thread::sleep(Duration::from_millis(200)),
            Err(_) => break,
        }
    }
}

/// Compara versiones tipo `0.2.2` o `v0.2.2-build.5`.
pub fn es_mas_nueva(remota: &str, local: &str) -> bool {
    let parsear = |texto: &str| -> Option<Vec<u32>> {
        let limpia = texto
            .trim()
            .trim_start_matches(['v', 'V'])
            .split(['-', '+'])
            .next()?
            .trim();
        if limpia.is_empty() {
            return None;
        }
        limpia.split('.').map(|p| p.parse::<u32>().ok()).collect()
    };
    let (Some(mut r), Some(mut l)) = (parsear(remota), parsear(local)) else {
        return false;
    };
    let largo = r.len().max(l.len());
    r.resize(largo, 0);
    l.resize(largo, 0);
    r > l
}

fn parsear_versiones(
    json: &str,
    clave: &str,
    version_local: &str,
) -> Result<Option<Disponible>, String> {
    let datos: Value = serde_json::from_str(json)
        .map_err(|_| "No se pudo leer la lista de versiones.".to_string())?;
    let entrada = &datos[clave];
    let version = entrada["version"]
        .as_str()
        .map(str::trim)
        .filter(|v| !v.is_empty())
        .ok_or_else(|| "No se encontró el número de versión.".to_string())?;
    if !es_mas_nueva(version, version_local) {
        return Ok(None);
    }
    let url_binario = entrada["url_directa"]
        .as_str()
        .map(str::trim)
        .filter(|u| u.starts_with(PREFIJO_DESCARGA) && (clave != "pc" || u.ends_with(".exe")))
        .map(str::to_string);
    let tamano = entrada["tamano_original"].as_u64().filter(|&t| t > 0);
    Ok(Some(Disponible {
        version: version.to_string(),
        url_binario,
        tamano,
    }))
}

fn comando_curl() -> Command {
    #[cfg(windows)]
    {
        use std::os::windows::process::CommandExt;
        const CREATE_NO_WINDOW: u32 = 0x0800_0000;
        let mut cmd = Command::new("curl.exe");
        cmd.creation_flags(CREATE_NO_WINDOW);
        cmd
    }
    #[cfg(not(windows))]
    {
        Command::new("curl")
    }
}

/// Consulta `versiones.json` en Cloudflare Pages usando el `curl` del sistema (sin abrir consola).
pub fn consultar() -> Result<Option<Disponible>, String> {
    let salida = comando_curl()
        .args(["-fsSL", "--max-time", "12", URL_VERSIONES])
        .output()
        .map_err(|e| format!("No se pudo consultar actualizaciones: {e}"))?;
    if !salida.status.success() {
        return Err("No se pudo conectar con el servidor de actualizaciones.".into());
    }
    let texto = String::from_utf8(salida.stdout)
        .map_err(|_| "Respuesta inválida del servidor de actualizaciones.".to_string())?;
    parsear_versiones(&texto, CLAVE_PLATAFORMA, VERSION_ACTUAL)
}

fn ruta_con_sufijo(exe: &Path, sufijo: &str) -> PathBuf {
    let mut texto = exe.as_os_str().to_os_string();
    texto.push(sufijo);
    PathBuf::from(texto)
}

fn cabecera_valida(bytes: &[u8]) -> bool {
    #[cfg(windows)]
    {
        bytes.starts_with(b"MZ")
    }
    #[cfg(not(windows))]
    {
        bytes.starts_with(b"\x7fELF")
    }
}

fn reemplazar_binario(exe: &Path, nuevo: &Path, tamano_esperado: Option<u64>) -> Result<(), String> {
    let meta = fs::metadata(nuevo).map_err(|e| format!("No se encontró el archivo bajado: {e}"))?;
    let largo = meta.len();
    if !(TAMANO_MINIMO..=TAMANO_MAXIMO).contains(&largo) {
        let _ = fs::remove_file(nuevo);
        return Err("El archivo descargado tiene un tamaño inválido.".into());
    }
    if let Some(esperado) = tamano_esperado
        && largo != esperado
    {
        let _ = fs::remove_file(nuevo);
        return Err("La descarga quedó incompleta. Probá de nuevo.".into());
    }
    let cabecera = fs::read(nuevo)
        .map_err(|e| format!("No se pudo verificar el archivo descargado: {e}"))?;
    if !cabecera_valida(&cabecera) {
        let _ = fs::remove_file(nuevo);
        return Err("El archivo descargado no parece un programa válido.".into());
    }
    #[cfg(unix)]
    {
        use std::os::unix::fs::PermissionsExt;
        let _ = fs::set_permissions(nuevo, fs::Permissions::from_mode(0o755));
    }

    let viejo = ruta_con_sufijo(exe, ".viejo");
    let _ = fs::remove_file(&viejo);
    if let Err(e) = fs::rename(exe, &viejo) {
        let _ = fs::remove_file(nuevo);
        return Err(if e.kind() == std::io::ErrorKind::PermissionDenied {
            "El sistema no dejó reemplazar el programa en esa carpeta.".to_string()
        } else {
            format!("No se pudo reemplazar el ejecutable actual: {e}")
        });
    }
    if let Err(e) = fs::rename(nuevo, exe) {
        let _ = fs::rename(&viejo, exe);
        let _ = fs::remove_file(nuevo);
        return Err(format!("No se pudo activar la nueva versión: {e}"));
    }
    Ok(())
}

/// Descarga el nuevo binario junto al actual, valida integridad y hace el reemplazo atómico.
/// Devuelve la ruta lista para relanzar con `--actualizada`.
pub fn descargar_e_instalar(disponible: &Disponible) -> Result<PathBuf, String> {
    let Some(url) = disponible.url_binario.as_deref() else {
        return Err("Esta versión todavía no trae descarga directa automática.".into());
    };
    let exe = std::env::current_exe()
        .map_err(|e| format!("No se pudo ubicar el ejecutable actual: {e}"))?;
    let nuevo = ruta_con_sufijo(&exe, ".nuevo");
    let _ = fs::remove_file(&nuevo);

    let salida = comando_curl()
        .args(["-fsSL", "--max-time", "90", "-o"])
        .arg(&nuevo)
        .arg(url)
        .output()
        .map_err(|e| format!("No se pudo descargar la actualización: {e}"))?;
    if !salida.status.success() {
        let _ = fs::remove_file(&nuevo);
        return Err("Falló la descarga de la actualización. Fijate tu conexión.".into());
    }
    reemplazar_binario(&exe, &nuevo, disponible.tamano)?;
    Ok(exe)
}

#[cfg(test)]
mod pruebas {
    use super::*;

    #[test]
    fn compara_versiones_semver() {
        assert!(es_mas_nueva("0.2.2", "0.2.1"));
        assert!(es_mas_nueva("v0.2.10-build.8", "0.2.2"));
        assert!(!es_mas_nueva("0.2.2", "0.2.2"));
        assert!(!es_mas_nueva("0.2.0", "0.2.1"));
    }

    #[test]
    fn parsea_versiones_pc_y_linux() {
        let json = r#"{
            "pc": {
                "version": "0.3.0",
                "tamano_original": 12000000,
                "url_directa": "https://github.com/Neflim/cuentas-claras/releases/download/v0.3.0-build.5/cuentas-claras.exe"
            },
            "linux": {
                "version": "0.3.0",
                "tamano_original": 11000000,
                "url_directa": "https://github.com/Neflim/cuentas-claras/releases/download/v0.3.0-build.5/cuentas-claras-linux"
            }
        }"#;
        let pc = parsear_versiones(json, "pc", "0.2.2").unwrap().unwrap();
        assert_eq!(pc.version, "0.3.0");
        assert!(pc.url_binario.as_deref().unwrap().ends_with(".exe"));

        let linux = parsear_versiones(json, "linux", "0.2.2").unwrap().unwrap();
        assert_eq!(linux.tamano, Some(11_000_000));
        assert!(linux.url_binario.is_some());

        assert!(parsear_versiones(json, "pc", "0.3.0").unwrap().is_none());
    }

    #[test]
    fn reemplaza_binario_y_valida_cabecera() {
        let carpeta = std::env::temp_dir().join(format!("cc-upd-{}", std::process::id()));
        let _ = fs::create_dir_all(&carpeta);
        let exe = carpeta.join("cuentas-claras.bin");
        let nuevo = carpeta.join("cuentas-claras.bin.nuevo");
        fs::write(&exe, b"viejo").unwrap();

        fs::write(&nuevo, b"invalido").unwrap();
        assert!(reemplazar_binario(&exe, &nuevo, None).is_err());
        assert_eq!(fs::read(&exe).unwrap(), b"viejo");

        let mut valido = vec![0u8; TAMANO_MINIMO as usize + 16];
        #[cfg(windows)]
        valido[..2].copy_from_slice(b"MZ");
        #[cfg(not(windows))]
        valido[..4].copy_from_slice(b"\x7fELF");
        fs::write(&nuevo, &valido).unwrap();
        reemplazar_binario(&exe, &nuevo, Some(valido.len() as u64)).unwrap();
        assert_eq!(fs::read(&exe).unwrap().len(), valido.len());
        assert_eq!(fs::read(ruta_con_sufijo(&exe, ".viejo")).unwrap(), b"viejo");

        let _ = fs::remove_dir_all(&carpeta);
    }
}
