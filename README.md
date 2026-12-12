<p align="center">
  <img src="assets/icon.png" alt="Cuentas Claras" width="120" height="120" />
</p>

<h1 align="center">Cuentas Claras</h1>

<p align="center">
  Aplicación de escritorio para anotar gastos, sueldo y deudas. Hecha en Rust con GPUI.
  Los datos quedan en tu PC: no usa internet ni cuentas.
</p>

> En esta rama está además la **versión para Android** (Kotlin, con widgets): ver
> [android/README.md](android/README.md).

## Instalar (Windows)

1. Entrá a **Releases** y bajá `cuentas-claras.exe` del release más nuevo.
2. Guardalo donde quieras (por ejemplo, el Escritorio) y abrilo con doble clic.

No hay instalador. Para actualizar, reemplazá el `.exe` por el nuevo: los datos se conservan.

Como el programa no está firmado, Windows puede mostrar «Windows protegió su PC» la primera vez:
tocá **Más información** y después **Ejecutar de todas formas**.

## Qué hace

| Ventana | Para qué |
|---|---|
| **Anotar** | Qué compraste, dónde, y cuánto salió de cada bolsillo (de ella, tuyo o prestado). Fecha y hora automáticas, o las que escribas. |
| **Resumen** | Total por semana (lunes a domingo) y por mes, comparado con el período anterior. |
| **Plata** | Cargar el sueldo y otros ingresos. «¿Cuadra la plata?» detecta si falta. |
| **Deudas** | Cuánto debés, a quién, para cuándo, y los pagos parciales. |
| **Ajustes** | Nombres, exportar a Excel (CSV) y abrir la carpeta de datos. |

Los montos se pueden escribir como `10000`, `10.000`, `10mil` o `6.500,50`.

### Cómo cuenta la plata

- Una compra con plata prestada suma al gasto **y** crea la deuda.
- Pagar una deuda baja tu saldo, pero no cuenta como un gasto nuevo.
- La primera vez que usás «¿Cuadra la plata?», lo que haya queda como saldo inicial.

## Dónde están los datos

- Windows: `%APPDATA%\cuentas-claras\datos.json`
- Linux: `~/.local/share/cuentas-claras/datos.json`

Antes del primer cambio de cada día se guarda una copia en la carpeta `respaldos`.

## Compilar

```sh
cargo run --release
```

Cada push a `main` compila y publica un release nuevo (`.github/workflows/release.yml`).

## Créditos

- Diseño inspirado en [Download Any](https://github.com/Neflim/download-any).
- Íconos de [Lucide](https://lucide.dev) (licencia ISC).
- [GPUI](https://www.gpui.rs/) y [gpui-component](https://github.com/longbridge/gpui-component) (Apache-2.0).
