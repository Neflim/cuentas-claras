<p align="center">
  <img src="pc/assets/icon.png" alt="Cuentas Claras" width="120" height="120" />
</p>

<h1 align="center">Cuentas Claras</h1>

<p align="center">
  App gratis para anotar gastos, sueldo, cuentas y deudas. Funciona sin internet y sin crear cuentas:
  todos los datos quedan en tu dispositivo. Disponible para <strong>Android (Individual y Para dos)</strong> y <strong>PC (Windows / Linux)</strong>.
</p>

<p align="center">
  <a href="https://cuentas-claras-f2x.pages.dev/"><strong>Descargar última versión</strong></a>
</p>

## Versiones

| Variante | Plataforma | Para quién | Carpeta |
|---|---|---|---|
| **Cuentas Claras Individual** (`Cuentas Solo`) | Android 8+ | Una sola persona | [`android/`](android/) (`individual` flavor) |
| **Cuentas Claras para dos** | Android 8+ | Parejas (cada uno con sus cuentas) | [`android/`](android/) (`pareja` flavor) |
| **Cuentas Claras PC** | Windows y Linux | Parejas (mismo formato `datos.json` que Android para dos) | [`pc/`](pc/) |

## Qué hace

En Android (la versión de PC conserva sus pantallas de siempre):

| Pantalla | Para qué |
|---|---|
| **Inicio** | Cuánto hay en total y en cada lugar (efectivo, bancos, billeteras, tarjetas), los botones para anotar un gasto o plata que entró, y lo último anotado. |
| **Mis gastos** | Total por semana (lunes a domingo) y por mes, comparación con el período anterior, de qué cuenta salió y gráfico día por día. |
| **Lo que debo** | A quién, en cuántas cuotas y cuándo vence la próxima, con pagos parciales. Las compras con tarjeta o plata prestada se anotan solas. |
| **Más** | Apariencia clara u oscura, **«¿Falta plata?»** para detectar faltantes, copias de seguridad (`.json`), exportación a Excel (`.csv`) y widgets. |

Una compra puede dividirse entre varias cuentas, y **pasar plata** de una a otra no cuenta como gasto.

Los montos se pueden escribir como `10000`, `10.000`, `10mil`, `10k`, `6.500,50` o `10.50`.

## Dónde quedan los datos

- **Android:** en la carpeta privada de la app (podés guardar y restaurar copias desde **Ajustes**).
- **Windows:** `%APPDATA%\cuentas-claras\datos.json`
- **Linux:** `~/.local/share/cuentas-claras/datos.json`

Antes del primer cambio de cada día se guarda automáticamente una copia en `respaldos/` (se conservan las últimas 60).

## Estructura del repositorio

```text
├── pc/        # App de escritorio en Rust + GPUI
├── android/   # App Android en Kotlin + Jetpack Compose (flavors: pareja e individual)
├── pagina/    # Página de descarga publicada en Cloudflare Pages
└── .github/   # Workflows de compilación, pruebas en emulador y publicación
```

## Compilar

### PC (Rust)

```sh
cd pc
cargo test
cargo run --release
```

### Android (Gradle)

```sh
cd android
./gradlew testParejaDebugUnitTest testIndividualDebugUnitTest
./gradlew assembleParejaRelease assembleIndividualRelease
```

Para detalles de firma de APKs y emulador, ver [`android/README.md`](android/README.md). Los cambios de cada versión están en [`CHANGELOG.md`](CHANGELOG.md).

## Créditos

- Diseño inspirado en [Download Any](https://github.com/Neflim/download-any).
- Íconos de [Lucide](https://lucide.dev) (licencia ISC).
- Tipografía [Rubik](https://github.com/googlefonts/rubik) ([licencia OFL](android/licencias/Rubik-OFL.txt)).
- [GPUI](https://www.gpui.rs/) y [gpui-component](https://github.com/longbridge/gpui-component) (Apache-2.0).
