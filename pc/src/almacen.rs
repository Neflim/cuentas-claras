//! Guarda todo en un único archivo JSON dentro de la carpeta de datos del usuario.

use crate::modelo::Libro;
use anyhow::{Context, Result, bail};
use std::fs::{self, File, OpenOptions, TryLockError};
use std::io::Write;
use std::path::{Path, PathBuf};

/// Cantidad máxima de copias diarias que se conservan en «respaldos».
const MAX_RESPALDOS_DIARIOS: usize = 60;

pub struct Almacen {
    pub carpeta: PathBuf,
    /// Se mantiene abierto para que no haya dos copias de la app pisándose.
    _candado: File,
}

impl Almacen {
    pub fn carpeta_por_defecto() -> PathBuf {
        // Variable para probar con datos de mentira sin tocar los reales.
        if let Some(dir) = std::env::var_os("CUENTAS_CLARAS_DATOS") {
            return PathBuf::from(dir);
        }
        dirs::data_dir()
            .unwrap_or_else(|| PathBuf::from("."))
            .join("cuentas-claras")
    }

    pub fn abrir(carpeta: PathBuf) -> Result<(Self, Libro)> {
        fs::create_dir_all(&carpeta)
            .with_context(|| format!("No pude crear {}", carpeta.display()))?;
        let candado = OpenOptions::new()
            .write(true)
            .create(true)
            .truncate(false)
            .open(carpeta.join("en-uso.lock"))?;
        match candado.try_lock() {
            Ok(()) => {}
            Err(TryLockError::WouldBlock) => {
                bail!("Cuentas Claras ya está abierta en otra ventana")
            }
            Err(TryLockError::Error(e)) => return Err(e).context("No pude reservar los datos"),
        }

        let almacen = Self {
            carpeta,
            _candado: candado,
        };
        let ruta = almacen.ruta();
        let libro = match fs::read_to_string(&ruta) {
            Ok(texto) => crate::formato::leer(&texto).map_err(|e| {
                anyhow::anyhow!(
                    "No pude abrir {} ({e}). No se modificó: hay copias en la carpeta «respaldos»",
                    ruta.display()
                )
            })?,
            Err(e) if e.kind() == std::io::ErrorKind::NotFound => Libro::default(),
            Err(e) => return Err(e).with_context(|| format!("No pude leer {}", ruta.display())),
        };
        Ok((almacen, libro))
    }

    pub fn ruta(&self) -> PathBuf {
        self.carpeta.join("datos.json")
    }

    /// Escribe en un archivo temporal y recién ahí reemplaza el real, así un
    /// corte de luz no deja los datos por la mitad.
    pub fn guardar(&self, libro: &Libro) -> Result<()> {
        self.respaldar()?;
        let temporal = self.carpeta.join("datos.json.tmp");
        let mut archivo = File::create(&temporal)?;
        archivo.write_all(&serde_json::to_vec_pretty(libro)?)?;
        archivo.sync_all()?;
        drop(archivo);
        fs::rename(&temporal, self.ruta()).context("No pude reemplazar el archivo de datos")?;
        Ok(())
    }

    /// Una copia por día, tomada antes del primer cambio de ese día.
    fn respaldar(&self) -> Result<()> {
        let ruta = self.ruta();
        if !ruta.exists() {
            return Ok(());
        }
        let respaldos = self.carpeta.join("respaldos");
        fs::create_dir_all(&respaldos)?;
        let copia = respaldos.join(format!("datos-{}.json", crate::fechas::hoy()));
        if !copia.exists() {
            fs::copy(ruta, copia)?;
            podar_respaldos(&respaldos, MAX_RESPALDOS_DIARIOS);
        }
        Ok(())
    }
}

fn podar_respaldos(carpeta: &Path, maximo: usize) {
    let Ok(entradas) = fs::read_dir(carpeta) else {
        return;
    };
    let mut diarios: Vec<PathBuf> = entradas
        .filter_map(|e| e.ok().map(|e| e.path()))
        .filter(|p| {
            p.file_name()
                .and_then(|n| n.to_str())
                .is_some_and(|n| n.starts_with("datos-") && n.ends_with(".json"))
        })
        .collect();
    if diarios.len() <= maximo {
        return;
    }
    diarios.sort();
    for viejo in &diarios[..diarios.len() - maximo] {
        let _ = fs::remove_file(viejo);
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::modelo::TipoIngreso;

    #[test]
    fn guarda_vuelve_a_leer_y_no_pisa_un_archivo_roto() {
        let carpeta = std::env::temp_dir().join(format!("cc-prueba-{}", std::process::id()));
        let _ = fs::remove_dir_all(&carpeta);

        let (almacen, mut libro) = Almacen::abrir(carpeta.clone()).unwrap();
        libro
            .agregar_ingreso(crate::fechas::ahora(), 1, TipoIngreso::Sueldo, 500, "x")
            .unwrap();
        almacen.guardar(&libro).unwrap();
        assert!(
            Almacen::abrir(carpeta.clone()).is_err(),
            "no se abre dos veces"
        );
        drop(almacen);

        let (almacen, libro) = Almacen::abrir(carpeta.clone()).unwrap();
        assert_eq!(libro.saldo(1), 500);
        drop(almacen);

        fs::write(carpeta.join("datos.json"), "{roto").unwrap();
        assert!(Almacen::abrir(carpeta.clone()).is_err());
        assert_eq!(
            fs::read_to_string(carpeta.join("datos.json")).unwrap(),
            "{roto"
        );
        fs::remove_dir_all(carpeta).unwrap();
    }

    #[test]
    fn poda_los_respaldos_diarios_mas_viejos() {
        let carpeta = std::env::temp_dir().join(format!("cc-poda-{}", std::process::id()));
        let _ = fs::remove_dir_all(&carpeta);
        fs::create_dir_all(&carpeta).unwrap();
        for dia in 1..=5 {
            fs::write(carpeta.join(format!("datos-2026-12-0{dia}.json")), "{}").unwrap();
        }
        podar_respaldos(&carpeta, 3);
        let mut restantes: Vec<String> = fs::read_dir(&carpeta)
            .unwrap()
            .map(|e| e.unwrap().file_name().to_string_lossy().into_owned())
            .collect();
        restantes.sort();
        assert_eq!(
            restantes,
            [
                "datos-2026-12-03.json",
                "datos-2026-12-04.json",
                "datos-2026-12-05.json"
            ]
        );
        fs::remove_dir_all(carpeta).unwrap();
    }
}
