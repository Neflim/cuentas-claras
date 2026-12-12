//! Guarda todo en un único archivo JSON dentro de la carpeta de datos del usuario.

use crate::modelo::Libro;
use anyhow::{Context, Result, bail};
use std::fs::{self, File, OpenOptions, TryLockError};
use std::io::Write;
use std::path::PathBuf;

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
            Ok(texto) => serde_json::from_str(&texto).with_context(|| {
                format!(
                    "El archivo {} está dañado. No se modificó: hay copias en la carpeta «respaldos»",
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
        }
        Ok(())
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::modelo::{Persona, TipoIngreso};

    #[test]
    fn guarda_vuelve_a_leer_y_no_pisa_un_archivo_roto() {
        let carpeta = std::env::temp_dir().join(format!("cc-prueba-{}", std::process::id()));
        let _ = fs::remove_dir_all(&carpeta);

        let (almacen, mut libro) = Almacen::abrir(carpeta.clone()).unwrap();
        libro
            .agregar_ingreso(
                crate::fechas::ahora(),
                Persona::Ella,
                TipoIngreso::Sueldo,
                500,
                "x",
            )
            .unwrap();
        almacen.guardar(&libro).unwrap();
        assert!(
            Almacen::abrir(carpeta.clone()).is_err(),
            "no se abre dos veces"
        );
        drop(almacen);

        let (almacen, libro) = Almacen::abrir(carpeta.clone()).unwrap();
        assert_eq!(libro.saldo(Persona::Ella), 500);
        drop(almacen);

        fs::write(carpeta.join("datos.json"), "{roto").unwrap();
        assert!(Almacen::abrir(carpeta.clone()).is_err());
        assert_eq!(
            fs::read_to_string(carpeta.join("datos.json")).unwrap(),
            "{roto"
        );
        fs::remove_dir_all(carpeta).unwrap();
    }
}
