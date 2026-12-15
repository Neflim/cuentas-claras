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

| Pantalla | Para qué |
|---|---|
| **Anotar** | Qué compraste, dónde, cuándo y de dónde salió la plata (efectivo, banco, billeteras virtuales, tarjeta en cuotas o plata prestada). Una compra puede dividirse entre varias cuentas. |
| **Resumen** | Total por semana (lunes a domingo) y por mes, comparación con el período anterior, desglose por cuenta y gráfico día por día. |
| **Plata** | Cuentas con nombre propio (Mercado Pago, Ualá, banco, tarjeta…), ingresos, **pasar plata** entre cuentas sin contarlo como gasto y **«¿Cuadra la plata?»** para detectar faltantes. |
| **Deudas** | Lo que debés, a quién, en cuántas cuotas y cuándo vence la próxima, con pagos parciales. Las compras con tarjeta o plata prestada se anotan solas. |
| **Ajustes** | Copias de seguridad (`.json`), exportación a Excel (`.csv`), nombres (en versión pareja) y widgets en Android. |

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
- [GPUI](https://www.gpui.rs/) y [gpui-component](https://github.com/longbridge/gpui-component) (Apache-2.0).
