# Cuentas Claras Individual

App de Android para anotar tus gastos, tu sueldo y tus deudas. Se anota a mano, funciona sin
internet, no pide cuenta y los datos quedan en tu teléfono. Android 8 o más nuevo.

Está en prueba: si la usás, contale a quien te la pasó qué te gustó y qué le falta.

<p align="center">
  <img src="docs/anotar.jpg" alt="Anotar un gasto" width="200" />
  <img src="docs/resumen.jpg" alt="Resumen de la semana" width="200" />
  <img src="docs/plata.jpg" alt="Cuánta plata hay" width="200" />
  <img src="docs/widgets.jpg" alt="Widgets en la pantalla de inicio" width="200" />
</p>

## Qué hace

- **Anotar**: qué compraste, dónde, cuándo y de dónde salió la plata: efectivo, banco,
  billetera virtual o prestada. Una compra puede salir de varios a la vez.
- **Plata**: cuánto tenés en cada lugar, ingresos, **pasar plata** (sacar del cajero, cargar la
  billetera) y **contar** para saber si te falta algo.
- **Deudas**: cuánto debés, a quién y para cuándo. Las compras con plata prestada se agregan solas.
- **Resumen**: cuánto gastaste por semana y por mes.
- **Widgets** en la pantalla de inicio.

## Instalar

1. Desde el teléfono, entrá a **Releases** de este repositorio y abrí el más nuevo que empiece
   con `individual-v`.
2. Bajá `cuentas-claras-individual.apk` y abrilo. Android te va a pedir permiso para instalar apps
   desde el navegador: aceptalo.

Debajo del ícono aparece como **Cuentas Solo**.

## Widgets

En **Ajustes** hay un botón para agregar cada uno. También se puede desde la pantalla de inicio:
mantené apretado un lugar vacío → Widgets → Cuentas Solo.

- **Resumen de cuentas**: saldos, gasto de hoy y de la semana, deudas y un botón «+ Anotar gasto».
- **Anotar gasto**: solo el botón.

## Tus datos

Quedan solo en el teléfono: **si desinstalás la app, se borran**. En **Ajustes** podés guardar una
copia (por ejemplo en Drive), restaurarla y exportar todo a Excel (CSV).

## Cambios

Lo nuevo de cada versión está en [CHANGELOG.md](CHANGELOG.md).

---

Hecha en Kotlin con Jetpack Compose, con ayuda de Claude. Para el código y la firma del APK, ver
[android/README.md](android/README.md).
