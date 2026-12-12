# Para quien mantiene la app

## Firmar el APK (hacerlo antes de repartirla)

Android solo actualiza una app si la versión nueva está firmada con la misma clave que la
anterior. Mientras no configures una clave propia, cada release se firma con una temporal y para
actualizar hay que desinstalar, con lo que se borran los datos.

Se hace una sola vez y sirve para todas las ramas. En PowerShell (`keytool` viene con Android
Studio o con cualquier JDK):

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

Por último, en **Actions**, abrí la última ejecución de «Android Individual» y tocá
**Re-run all jobs**: el release queda con un APK firmado con tu clave.

**El repositorio es público: nunca subas el archivo `.jks` ni la contraseña.** Guardalos aparte;
si se pierden, hay que desinstalar para volver a actualizar.

## Código

| Carpeta | Qué hay |
|---|---|
| `app/src/main/java/.../nucleo` | Las cuentas, sin nada de Android |
| `app/src/main/java/.../ui` | Las pantallas |
| `app/src/main/java/.../widget` | Los widgets |
| `app/src/test` | Pruebas de las cuentas |
| `pruebas/emulador.py` | Prueba de la app entera en un emulador |

Para compilar: abrí la carpeta `android` con Android Studio, o `./gradlew assembleDebug`.

Cada push a la rama `Individual` corre las pruebas, prueba la app en un emulador y publica un
release (`.github/workflows/android.yml`). Antes de subir una versión nueva, anotá los cambios
en [`CHANGELOG.md`](../CHANGELOG.md) y subí `versionName` en `app/build.gradle.kts`.
