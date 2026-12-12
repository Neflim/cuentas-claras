# Cuentas Claras para Android

La misma app de gastos, sueldo y deudas que la [versión de PC](../README.md), hecha en
Kotlin con Jetpack Compose y con widgets para la pantalla de inicio. Funciona sin internet,
en Android 8 o más nuevo.

## Instalar

1. Desde el teléfono, entrá a **Releases** del repositorio y abrí el más nuevo que empiece con
   `android-v`.
2. Bajá `cuentas-claras.apk` y abrilo. Android te va a pedir permiso para instalar apps desde
   el navegador: aceptalo.

## Widgets

En **Ajustes** hay un botón para agregar cada uno. También se puede desde la pantalla de
inicio: mantené apretado un lugar vacío → Widgets → Cuentas Claras.

- **Resumen de cuentas**: saldos, gasto de hoy y de la semana, deudas y un botón «+ Anotar gasto».
- **Anotar gasto**: solo el botón.

Android no permite escribir dentro de un widget: el botón abre la app con el teclado listo.

## Tus datos

Quedan en el teléfono. **No se sincronizan con la PC**, pero el formato es el mismo:

- **Guardar una copia** deja un `.json` donde elijas (Drive, Descargas…).
- **Restaurar una copia** lo vuelve a cargar. También abre el `datos.json` de la PC.

## Actualizar sin perder datos

Android solo actualiza una app si la versión nueva está firmada con la misma clave que la
anterior. Mientras no configures una clave propia, cada release se firma con una temporal y para
actualizar hay que desinstalar (guardá antes una copia).

**Conviene configurarla antes de empezar a anotar en serio.** Se hace una sola vez, en PowerShell.
`keytool` viene con Android Studio o con cualquier JDK:

```powershell
# 1. Crear la clave (te pide una contraseña: elegila y guardala)
& "$env:ProgramFiles\Android\Android Studio\jbr\bin\keytool.exe" -genkeypair -keystore "$HOME\cuentas-claras-firma.jks" -alias cuentasclaras -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Cuentas Claras"

# 2. Copiarla como texto al portapapeles
[Convert]::ToBase64String([IO.File]::ReadAllBytes("$HOME\cuentas-claras-firma.jks")) | Set-Clipboard
```

Si tenés un JDK en el PATH, en el primer comando alcanza con `keytool` en lugar de la ruta larga.

Después, en GitHub: **Settings → Secrets and variables → Actions → New repository secret**:

| Nombre | Valor |
|---|---|
| `ANDROID_KEYSTORE_BASE64` | lo que quedó en el portapapeles |
| `ANDROID_KEYSTORE_PASSWORD` | la contraseña que elegiste |

Por último, en **Actions**, abrí la última ejecución y tocá **Re-run all jobs** (o esperá al próximo push): sale un APK firmado.
Guardá el archivo `.jks` y la contraseña fuera del repositorio: si se pierden, hay que desinstalar
para volver a actualizar.

## Código

| Carpeta | Qué hay |
|---|---|
| `app/src/main/java/.../nucleo` | Las cuentas, sin nada de Android (el equivalente de `src/modelo.rs`) |
| `app/src/main/java/.../ui` | Las pantallas |
| `app/src/main/java/.../widget` | Los widgets |
| `app/src/test` | Pruebas de las cuentas |
| `pruebas/emulador.py` | Prueba de la app entera en un emulador |

Para compilar: abrí la carpeta `android` con Android Studio, o `./gradlew assembleDebug`.

Cada push a la rama `Android-version` corre las pruebas, prueba la app en un emulador y publica un
release (`.github/workflows/android.yml`).
