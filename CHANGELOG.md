# Cambios

Qué cambió en cada versión de Cuentas Claras. Lo más nuevo va arriba.

## 0.3.0 (22/12/2026)

Rediseño de Android (Para dos e Individual) para que se entienda a la primera. Los datos que ya
tenías quedan igual: se instala encima y aparece todo.

- **Inicio nuevo**: cuánto tenés en total, dónde está y dos botones grandes, «Gasté plata» y
  «Me entró plata». Abajo, todo lo último que anotaste junto.
- **Anotar es más corto**: primero el monto, con un teclado grande, y después en qué y con qué.
  Lo que casi nunca hace falta (dónde, hora, dividir entre cuentas) está en «Agregar más detalles».
- **Deshacer**: después de anotar, cambiar o borrar algo, se puede volver atrás.
- **Primera vez guiada**: la app pregunta dónde tenés plata y cuánta, y deja todo listo. Si ya la
  usabas en otro teléfono, ahí mismo podés recuperar tu copia.
- **Agregar una cuenta y poner cuánto hay es un solo paso**, con cualquier banco, billetera o
  tarjeta. Al tocar una cuenta se corrige cuánto hay, se le cambia el nombre o se borra.
- **Apariencia clara y oscura**: sigue la del celular, o se elige en «Más».
- Letra más grande y botones más fáciles de tocar en todas las pantallas.
- La versión de PC deja de publicarse: Cuentas Claras sigue solo en Android.

## 0.2.2 (15/12/2026)

Actualizaciones en 1 clic desde PC y botón de actualización en Android (Pareja e Individual).

- **Auto-actualización en 1 clic en PC (`pc/src/actualizar.rs`, `ui/ajustes.rs`)**:
  - Nueva tarjeta **«Actualizaciones»** en Ajustes y en Acerca de con botón **«Buscar actualizaciones»** (solo consulta internet al tocarlo, manteniendo el funcionamiento 100% local).
  - Si hay una versión nueva, el botón **«Actualizar ahora»** descarga el binario oficial desde GitHub Releases (validando origen, tamaño exacto y cabecera `MZ`/`ELF`), reemplaza el ejecutable de forma atómica con rollback ante error y reinicia la app sola en la nueva versión.
- **Botón de actualización en Android (`Actualizador.kt`, `Ajustes.kt`, `CuentasViewModel.kt`)**:
  - Tanto la versión para dos (`pareja`) como la individual (`individual`) ahora tienen **«Buscar actualizaciones»** en Ajustes (solo usa internet cuando se toca el botón) y ofrecen descarga directa al `.apk` nuevo de su propia variante.
- **Metadatos enriquecidos en `versiones.json` (`.github/scripts/preparar_pagina.py`)**:
  - Suma `tag`, `tamano_original` y `url_directa` para que PC y Android verifiquen y bajen la versión oficial sin límites de la API de GitHub.

## 0.2.1 (15/12/2026)

Orden del repositorio, correcciones y optimizaciones en PC y Android.

- **Un solo repositorio y una sola rama (`main`)**: PC (`pc/`), Android para dos y Android Individual (`android/`, con flavors de Gradle) y la página de descarga (`pagina/`) ahora viven juntos.
- **Correcciones**:
  - Protección contra desborde aritmético al cargar deudas en cuotas y validación obligatoria de cantidad de cuotas en Android.
  - Una fila de tarjeta vacía en `$0` ya no interfiere con compras prestadas ni con la validación de cuotas.
  - Protección contra división por cero y JSON corruptos sin cuentas con saldo; normalización automática de `ultimo_id` al abrir copias.
  - Consistencia en «¿Cuadra la plata?» cuando una cuenta solo recibió pases, mostrando errores de formato al instante.
  - Exportación CSV ahora incluye préstamos ingresados a una cuenta (`entro_a`) y refuerza la protección contra fórmulas en Excel.
  - En Android pareja, los saldos del widget se ajustan automáticamente (`autoSize`) para no cortarse con montos grandes, y las compras prestadas en 1 cuota muestran «Devolver el…».
  - Al pagar una deuda de tarjeta en versión pareja se preselecciona una cuenta de su dueño; al borrar un gasto o deuda activa se limpia el formulario abierto.
- **Optimizaciones y mejoras**:
  - PC: corregida fuga de suscripciones al agregar/editar partes en GPUI, caché de saldos y alertas en `O(1)`, desglose por cuenta en Resumen y botón «Guardar copia (JSON)» en Ajustes.
  - Android: cálculos derivados cacheados con `remember`, lectura/escritura de copias y CSV fuera del hilo principal con tope de seguridad, `isShrinkResources = true` y exclusión de `respaldos/` del Auto Backup.
  - Rotación automática de copias diarias en `respaldos/` (se conservan las últimas 60) tanto en PC como en Android.
  - Página de descarga: botón principal adaptado al sistema operativo, metadatos Open Graph con URL absoluta y paginación en el script de publicación.

## 0.2.0 (12/12/2026)

Cambios pedidos por quienes la probaron.

- **Cuentas con nombre**: agregá las tuyas (Mercado Pago, Ualá, Naranja X, tu banco…) desde
  «Plata». Lo que ya tenías anotado queda en «Efectivo», «Banco» y «Billetera virtual»; podés
  cambiarles el nombre.
- **Tarjeta de crédito**: agregala como cuenta y elegí en cuántas cuotas pagás. La compra cuenta
  como gasto ese día y las cuotas quedan en Deudas.
- **Deudas en cuotas**: cuántas son, cuánto vale cada una y en cuál vas. Cada pago avanza una
  cuota y muestra cuándo vence la próxima.
- **Centavos**: ahora se pueden escribir con punto (`10.50`), porque muchos teclados no tienen coma.
- **Montos más claros**: los campos de plata tienen un «$» adelante, y el botón «mil» pasó a ser
  «000», que agrega tres ceros (10 → 10.000).
- Una compra que se paga con dos cuentas se anota con «+ Pagué una parte con otra cuenta».

## 0.1.0 (12/12/2026)

Primera versión para probar.

- Anotás cada gasto: qué compraste, dónde, cuándo y de dónde salió la plata.
- La plata puede estar en efectivo, en el banco o en una billetera virtual, y una compra puede
  salir de varios a la vez.
- Lo que pagás con plata prestada queda anotado como deuda, con la fecha para devolverla.
- «Pasar plata»: sacar del cajero o cargar la billetera sin que cuente como gasto.
- «¿Cuadra la plata?»: contás lo que tenés y, si falta, queda como plata perdida.
- Resumen por semana y por mes.
- Dos widgets para la pantalla de inicio.
- Copia de seguridad y exportación a Excel.
- La app va firmada siempre con la misma clave, así las actualizaciones se instalan encima. Si
  tenías instalada la primera que salió, guardá una copia, desinstalala una vez y restaurala.
