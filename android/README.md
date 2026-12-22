# Cuentas Claras para Android

App de gastos, sueldo, cuentas y deudas hecha en Kotlin con Jetpack Compose y widgets para la pantalla de inicio. Funciona sin internet en Android 8 o más nuevo.

Desde esta misma carpeta se compilan las **dos variantes** usando Product Flavors de Gradle:

- **`pareja`** (`io.github.neflim.cuentasclaras`, nombre **Cuentas Claras**): para dos personas.
- **`individual`** (`io.github.neflim.cuentasclaras.individual`, nombre **Cuentas Solo**): para una sola persona, con colores por tipo de cuenta.

## Instalar

Entrá a la [página de descarga](https://cuentas-claras-f2x.pages.dev/) desde el teléfono, o bajá el APK más nuevo en **Releases**:

- `individual-v*` → `cuentas-claras-individual.apk`
- `android-v*` → `cuentas-claras.apk`

## Widgets

En **Más** hay un botón para agregar cada uno (o mantené apretado un lugar vacío en la pantalla de inicio → Widgets):

- **Resumen de cuentas**: saldos, gasto de hoy y de la semana, deudas y un botón «+ Anotar gasto».
- **Anotar gasto**: solo el botón.

## Firmar el APK

Android solo actualiza una app si la versión nueva está firmada con la misma clave que la anterior. La clave se configura una sola vez en GitHub (**Settings → Secrets and variables → Actions**):

| Secreto | Contenido |
|---|---|
| `ANDROID_KEYSTORE_BASE64` | Archivo `.jks` (alias `cuentasclaras`) codificado en Base64 |
| `ANDROID_KEYSTORE_PASSWORD` | Contraseña del keystore y de la clave |

**El repositorio es público: nunca subas el archivo `.jks` ni la contraseña.**

## Código

| Carpeta | Qué hay |
|---|---|
| `app/src/main/java/.../nucleo` | Modelo, formato JSON, almacenamiento y exportación CSV (compartidos) |
| `app/src/main/java/.../ui` | Pantallas en Jetpack Compose (compartidas) |
| `app/src/main/java/.../widget` | Lógica común de widgets |
| `app/src/pareja` y `app/src/individual` | Configuración, strings, colores y layout del widget propios de cada variante |
| `app/src/test`, `testPareja`, `testIndividual` | Pruebas unitarias comunes y por variante |
| `pruebas/emulador.py` | Prueba completa en emulador (`pareja` e `individual`) |

## Compilar y probar

```sh
./gradlew testParejaDebugUnitTest testIndividualDebugUnitTest
./gradlew assembleParejaRelease assembleIndividualRelease
```

Cada push a `main` que toque `android/` corre las pruebas unitarias y de pantallas, compila ambos APKs y publica ambos releases (`.github/workflows/android.yml`). Después de publicar, los mismos APKs se prueban en emuladores (`.github/workflows/emulador.yml`).

Para cambios grandes, con `[completa]` en el mensaje del último commit del push no se publica nada hasta que pasen también las pruebas en los emuladores (unos 10 minutos más).
