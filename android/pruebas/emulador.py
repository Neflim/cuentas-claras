#!/usr/bin/env python3
"""Instala el APK en un emulador, carga datos de ejemplo, usa la app y saca capturas.

Uso: emulador.py <pareja|individual> <apk> <carpeta-de-capturas>. Lo corre GitHub Actions con
los APK de release. Con los de prueba (debug) también anda en un emulador sin permisos de root.
"""

import datetime
import json
import pathlib
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

if len(sys.argv) != 4 or sys.argv[1] not in ("pareja", "individual"):
    raise SystemExit("Uso: emulador.py <pareja|individual> <apk> <carpeta-de-capturas>")

VARIANTE, apk, salida = sys.argv[1], sys.argv[2], pathlib.Path(sys.argv[3])
ES_PAREJA = VARIANTE == "pareja"

DE_PRUEBA = "debug" in apk or "prueba" in apk
PAQUETE = "io.github.neflim.cuentasclaras" if ES_PAREJA else "io.github.neflim.cuentasclaras.individual"
PAQUETE += ".prueba" if DE_PRUEBA else ""
ACTIVIDAD = f"{PAQUETE}/io.github.neflim.cuentasclaras.MainActivity"
DATOS = f"/data/data/{PAQUETE}/files/datos.json"
PREFIJO_ARCHIVO = "cuentas-claras-" if ES_PAREJA else "mis-cuentas-"

salida.mkdir(parents=True, exist_ok=True)


def adb(*args):
    return subprocess.run(["adb", *args], check=True, capture_output=True, timeout=120).stdout


def shell(orden):
    return adb("shell", orden).decode(errors="replace")


def captura(nombre):
    (salida / f"{nombre}.png").write_bytes(adb("exec-out", "screencap", "-p"))


def nodos():
    for _ in range(5):
        try:
            shell("uiautomator dump /sdcard/ui.xml")
            return list(ET.fromstring(adb("exec-out", "cat", "/sdcard/ui.xml")).iter("node"))
        except (subprocess.CalledProcessError, ET.ParseError):
            time.sleep(1)
    raise SystemExit("No pude leer la pantalla")


def sin_cartel_de_espera(lista):
    """El emulador a veces muestra «… isn't responding» de otra app: se toca «Wait»."""
    for nodo in lista:
        if nodo.get("resource-id") == "android:id/aerr_wait":
            tocar_nodo(nodo)
            print("  (cerré un aviso de «no responde» del sistema)")
            return False
    return True


def buscar(patron, intentos=10):
    """Primer elemento cuyo id, texto o descripción coincide con la expresión."""
    for _ in range(intentos):
        lista = nodos()
        if not sin_cartel_de_espera(lista):
            continue
        for nodo in lista:
            for atributo in ("resource-id", "text", "content-desc"):
                if re.fullmatch(patron, nodo.get(atributo, ""), re.IGNORECASE):
                    return nodo
        time.sleep(1)
    return None


def tocar_nodo(nodo):
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", nodo.get("bounds")))
    shell(f"input tap {(x1 + x2) // 2} {(y1 + y2) // 2}")
    time.sleep(1.5)


def tocar(patron):
    """Toca un elemento; si no está a la vista, desliza para abajo y después para arriba."""
    for vuelta in range(14):
        nodo = buscar(patron, intentos=2)
        if nodo is not None:
            return tocar_nodo(nodo)
        cerrar_teclado()
        de, a = (1300, 700) if vuelta < 6 else (700, 1300)
        shell(f"input swipe 540 {de} 540 {a} 300")
        time.sleep(1)
    mostrar_pantalla("fallo")
    raise SystemExit(f"No encontré «{patron}» en la pantalla")


def mostrar_pantalla(nombre):
    """Deja a la vista qué había en la pantalla cuando algo no salió."""
    captura(nombre)
    for n in nodos():
        visto = [n.get(a, "") for a in ("resource-id", "text", "content-desc")]
        if any(visto):
            print("  en pantalla:", visto, n.get("bounds"))


def cerrar_teclado():
    if "mInputShown=true" in shell("dumpsys input_method"):
        shell("input keyevent 4")
        time.sleep(1.5)


def abrir(pantalla, espera=3):
    shell(f"am start -W -n {ACTIVIDAD} --es pantalla {pantalla}")
    time.sleep(espera)


def datos_de_ejemplo():
    """Datos de la primera versión (con las fechas puestas en hoy): la app los tiene que pasar al formato nuevo."""
    hoy = datetime.date.fromisoformat(shell("date +%F").strip())
    carpeta_test = "testPareja" if ES_PAREJA else "testIndividual"
    ejemplo = pathlib.Path(__file__).parent.parent / f"app/src/{carpeta_test}/resources/datos-version-1.json"
    texto = ejemplo.read_text()
    texto = texto.replace("2026-12-12", hoy.isoformat())
    texto = texto.replace("2026-12-15", (hoy + datetime.timedelta(days=3)).isoformat())
    archivo = salida.parent / f"datos-de-ejemplo-{VARIANTE}.json"
    archivo.write_text(texto)
    adb("push", str(archivo), "/data/local/tmp/datos.json")
    shell(f"am force-stop {PAQUETE}")
    if DE_PRUEBA:
        shell(f"chmod 644 /data/local/tmp/datos.json; run-as {PAQUETE} mkdir -p files")
        shell(f"run-as {PAQUETE} cp /data/local/tmp/datos.json files/datos.json")
        return
    dueno = shell(f"stat -c %u /data/data/{PAQUETE}").strip()
    shell(
        f"mkdir -p /data/data/{PAQUETE}/files && cp /data/local/tmp/datos.json {DATOS} && "
        f"chown -R {dueno}:{dueno} /data/data/{PAQUETE}/files && restorecon -R /data/data/{PAQUETE}"
    )


def escribir(campo, texto):
    tocar(campo)
    shell(f"input text {texto}")
    time.sleep(0.5)
    cerrar_teclado()


def datos():
    return json.loads(shell(f"run-as {PAQUETE} cat files/datos.json" if DE_PRUEBA else f"cat {DATOS}"))


def monto(*teclas):
    """Escribe un monto con el teclado de la app y sigue."""
    for tecla in teclas:
        tocar(f"tecla-{tecla}")
    tocar("seguir")


def cuenta(campo, nombre, dueno="Yo"):
    """Elige una cuenta. En pareja están separadas por persona."""
    tocar(re.escape(f"{campo}-{dueno}-{nombre}" if ES_PAREJA else f"{campo}-{nombre}"))


def primera_vez():
    """Las preguntas del principio, hasta llegar a Inicio con el total."""
    captura("01-primera-vez")
    if ES_PAREJA:
        escribir("primera-ella", "Ana")
        escribir("primera-yo", "Leo")
        tocar("Seguir")
    tocar("lugar-Mercado Pago")
    tocar("agregar-Banco")
    captura("01-otro-banco")
    tocar("sugerencia-Banco Nación")
    tocar("Agregar")
    tocar("agregar-Tarjeta")
    tocar("sugerencia-Visa")
    tocar("Agregar")
    captura("01-lugares")
    tocar("Seguir")
    escribir("tengo-Efectivo", "58000")
    escribir("tengo-Mercado Pago", "135000")
    escribir("tengo-Banco Nación", "585000")
    captura("01-montos")
    if ES_PAREJA:
        tocar("Seguir con Leo")
        tocar("Seguir")
        escribir("tengo-Efectivo", "20000")
    tocar("Listo, empezar")
    captura("01-inicio-nuevo")
    guardado = datos()
    nombres = [c["nombre"] for c in guardado["cuentas"]]
    total = sum(i["monto"] for i in guardado["ingresos"])
    if not {"Efectivo", "Mercado Pago", "Banco Nación", "Visa"} <= set(nombres):
        raise SystemExit(f"Faltan cuentas de la primera vez: {nombres}")
    if total != (79_800_000 if ES_PAREJA else 77_800_000):
        raise SystemExit(f"La plata de la primera vez quedó mal: {total}")
    print("Primera vez completa:", nombres)


def gasto_llamado(detalle):
    guardado = datos()
    gasto = next((g for g in guardado["gastos"] if g["detalle"] == detalle), None)
    deuda = next((d for d in guardado["deudas"] if gasto and d["gasto_id"] == gasto["id"]), None)
    return guardado, gasto, deuda


def esperar_gasto(detalle, intentos=8):
    """El emulador puede tardar en guardar: se mira varias veces antes de darlo por perdido."""
    for _ in range(intentos):
        guardado, gasto, deuda = gasto_llamado(detalle)
        if gasto is not None:
            return guardado, gasto, deuda
        time.sleep(1)
    mostrar_pantalla(f"fallo-{detalle}")
    return guardado, None, None


def anotar_un_gasto():
    """Como lo haría una persona que entra desde el widget."""
    abrir("anotar", espera=4)
    captura("02-cuanto")
    monto("5", "0", "0")
    escribir("detalle", "Alfajor")
    cuenta("fuente", "Efectivo" if ES_PAREJA else "Billetera virtual")
    captura("03-detalle")
    tocar("guardar")
    captura("03-anotado")
    cuenta_esperada = 8 if ES_PAREJA else 13
    _, gasto, _ = esperar_gasto("Alfajor")
    if gasto is None or gasto["salio"] != [{"cuenta": cuenta_esperada, "monto": 50000}]:
        raise SystemExit(f"El gasto no quedó bien guardado: {gasto}")
    print("Gasto anotado y guardado:", gasto)
    # El aviso dura unos segundos: si el emulador está lento puede haberse ido.
    boton = buscar("deshacer", intentos=1)
    if boton is None:
        print("  (el botón de deshacer ya no estaba)")
        return
    tocar_nodo(boton)
    if gasto_llamado("Alfajor")[1] is not None:
        raise SystemExit("«Deshacer» no sacó el gasto")
    print("Deshacer verificado")


def compra_de_ejemplo():
    """Una parte con cuenta propia y otra prestada, usando el botón «000»."""
    abrir("anotar", espera=4)
    monto("1", "6", "000")
    escribir("detalle", "Maruchan")
    cuenta("fuente", "Efectivo", "Ella")
    tocar("mas-detalles")
    tocar("dividir")
    tocar("otra-0-Plata prestada")
    escribir("otra-monto-0", "6000")
    escribir("acreedor", "Pedro")
    captura("09-dividido")
    tocar("guardar")
    cuenta_esperada = 7 if ES_PAREJA else 11
    _, gasto, deuda = esperar_gasto("Maruchan")
    if not gasto or gasto["salio"] != [{"cuenta": cuenta_esperada, "monto": 1_000_000}] or gasto["prestado"] != 600_000:
        raise SystemExit(f"La compra de ejemplo quedó mal: {gasto}")
    if not deuda or deuda["monto"] != 600_000 or deuda["acreedor"] != "Pedro":
        raise SystemExit(f"La deuda de la compra quedó mal: {deuda}")
    print("Compra con plata prestada anotada, con su deuda")


def tarjeta_en_cuotas():
    """Agregar una tarjeta y comprar en 3 cuotas."""
    abrir("inicio")
    tocar("agregar-cuenta")
    tocar(re.escape("cuenta-tipo-Tarjeta de crédito"))
    escribir("cuenta-nombre", "Visa")
    captura("04-agregar-tarjeta")
    tocar("guardar-cuenta")
    visa = next((c for c in datos()["cuentas"] if c["nombre"] == "Visa"), None)
    if visa is None or visa["tipo"] != "Tarjeta":
        raise SystemExit(f"No se agregó la tarjeta: {datos()['cuentas']}")

    abrir("anotar", espera=4)
    monto("9", "0", "000")
    escribir("detalle", "Zapatillas")
    cuenta("fuente", "Visa")
    tocar("cuotas-3")
    captura("04-con-tarjeta")
    tocar("guardar")
    _, gasto, deuda = esperar_gasto("Zapatillas")
    if not gasto or gasto["salio"] != [{"cuenta": visa["id"], "monto": 9_000_000}]:
        raise SystemExit(f"La compra con tarjeta quedó mal: {gasto}")
    if not deuda or (deuda["tarjeta"], deuda["cuotas"], deuda["monto"]) != (visa["id"], 3, 9_000_000):
        raise SystemExit(f"La deuda de la tarjeta quedó mal: {deuda}")
    abrir("deudas")
    captura("11-deudas-en-cuotas")
    print("Compra con tarjeta en 3 cuotas anotada")


def pasar_plata():
    """Sacar del cajero: la plata cambia de lugar sin ser un gasto."""
    antes = datos()
    abrir("inicio")
    tocar("pase")
    monto("1", "000")
    if ES_PAREJA:
        cuenta("de", "Efectivo", "Ella")
        cuenta("a", "Efectivo", "Yo")
        esperado = (7, 8)
    else:
        cuenta("de", "Banco")
        cuenta("a", "Efectivo")
        esperado = (12, 11)
    captura("12-pasar-plata")
    tocar("guardar")
    guardado = datos()
    pase = guardado["pases"][-1]
    if len(guardado["pases"]) != len(antes.get("pases", [])) + 1 or pase["monto"] != 100_000:
        raise SystemExit(f"El pase no quedó bien: {guardado['pases']}")
    if (pase["de"], pase["a"]) != esperado or len(guardado["gastos"]) != len(antes["gastos"]):
        raise SystemExit(f"El pase no quedó bien: {pase}")
    print("Pase de plata verificado")


def exportar_a_excel():
    abrir("ajustes")
    tocar("Pasar todo a Excel")
    tocar("save|guardar")
    time.sleep(2)
    nombres = shell("ls /sdcard/Download").split()
    archivo = next((n for n in nombres if n.startswith(PREFIJO_ARCHIVO) and n.endswith(".csv")), None)
    if archivo is None:
        captura("fallo-csv")
        raise SystemExit(f"No se exportó el CSV: {nombres}")
    texto = shell(f"cat '/sdcard/Download/{archivo}'")
    if ES_PAREJA:
        encabezado_ok = '"Efectivo (Ella)";"Efectivo (Yo)";Prestado;Total' in texto and "Maruchan" in texto
    else:
        encabezado_ok = '"Efectivo";"Banco";"Billetera virtual";Prestado;Total' in texto and "Nafta" in texto
    if not encabezado_ok:
        raise SystemExit(f"El CSV no tiene lo esperado: {texto[:300]}")
    print("Exportado para Excel:", archivo)


def guardar_una_copia():
    abrir("ajustes")
    tocar("Guardar una copia")
    tocar("save|guardar")
    time.sleep(2)
    nombres = shell("ls /sdcard/Download").split()
    copia = next((n for n in nombres if n.startswith(PREFIJO_ARCHIVO) and n.endswith(".json")), None)
    if copia is None:
        captura("fallo-copia")
        raise SystemExit(f"No se guardó la copia: {nombres}")
    print("Copia guardada:", copia)
    return copia, json.loads(shell(f"cat '/sdcard/Download/{copia}'"))


def restaurar_la_copia(nombre, contenido):
    abrir("ajustes")
    tocar("Recuperar una copia")
    tocar("Elegir archivo")
    tocar(re.escape(nombre))
    time.sleep(2)
    if datos() != contenido:
        captura("fallo-restaurar")
        raise SystemExit("Los datos restaurados no son los de la copia")
    print("Copia restaurada: los datos volvieron a como estaban")


def probar_widgets():
    for boton, nombre in (
        ("Agregar el resumen", "resumen"),
        ("Agregar el botón «Anotar»", "anotar"),
    ):
        abrir("ajustes")
        tocar(re.escape(boton))
        confirmar = buscar(r"add( automatically| to home screen)?")
        if confirmar is None:
            captura(f"fallo-widget-{nombre}")
            raise SystemExit("El sistema no ofreció agregar el widget")
        tocar_nodo(confirmar)
        time.sleep(2)
    shell("input keyevent 3")
    time.sleep(4)
    captura("09-widgets")
    boton = buscar(re.escape("+ Anotar gasto"))
    if boton is None:
        raise SystemExit("No veo el widget de resumen en la pantalla de inicio")
    tocar_nodo(boton)
    time.sleep(3)
    if buscar("tecla-1") is None:
        raise SystemExit("El botón del widget no abrió la pantalla de anotar")
    captura("10-desde-el-widget")


def revisar_caidas():
    caidas = adb("logcat", "-d", "-b", "crash").decode(errors="replace")
    if PAQUETE in caidas:
        print(caidas)
        raise SystemExit("La app se cerró con un error")


try:
    if not DE_PRUEBA:
        adb("root")
    adb("wait-for-device")
    adb("logcat", "-b", "crash", "-c")
    adb("install", "-r", apk)
    shell(f"pm clear {PAQUETE}")
    abrir("inicio", espera=6)
    primera_vez()

    datos_de_ejemplo()
    for apariencia, noche in (("clara", "no"), ("oscura", "yes")):
        shell(f"cmd uimode night {noche}")
        for numero, pantalla in enumerate(("inicio", "resumen", "deudas", "ajustes"), start=5):
            abrir(pantalla, espera=4)
            captura(f"{numero:02}-{pantalla}-{apariencia}")
    copia = guardar_una_copia()
    exportar_a_excel()
    pasar_plata()
    anotar_un_gasto()
    compra_de_ejemplo()
    tarjeta_en_cuotas()
    restaurar_la_copia(*copia)
    probar_widgets()
finally:
    revisar_caidas()
print(f"Todo bien ({VARIANTE})")
