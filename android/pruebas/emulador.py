#!/usr/bin/env python3
"""Instala el APK en un emulador, carga datos de ejemplo, usa la app y saca capturas.

Uso: emulador.py <apk> <carpeta-de-capturas>. Lo corre GitHub Actions.
"""

import datetime
import json
import pathlib
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

PAQUETE = "io.github.neflim.cuentasclaras.individual"
ACTIVIDAD = f"{PAQUETE}/io.github.neflim.cuentasclaras.MainActivity"
DATOS = f"/data/data/{PAQUETE}/files/datos.json"

apk, salida = sys.argv[1], pathlib.Path(sys.argv[2])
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
    """Toca un elemento; si no está a la vista, desliza para encontrarlo."""
    for _ in range(5):
        nodo = buscar(patron, intentos=3)
        if nodo is not None:
            return tocar_nodo(nodo)
        cerrar_teclado()
        shell("input swipe 540 1300 540 600 300")
        time.sleep(1)
    captura("fallo")
    for n in nodos():
        visto = [n.get(a, "") for a in ("resource-id", "text", "content-desc")]
        if any(visto):
            print("  en pantalla:", visto, n.get("bounds"))
    raise SystemExit(f"No encontré «{patron}» en la pantalla")


def cerrar_teclado():
    if "mInputShown=true" in shell("dumpsys input_method"):
        shell("input keyevent 4")
        time.sleep(1.5)


def abrir(pantalla, espera=3):
    shell(f"am start -W -n {ACTIVIDAD} --es pantalla {pantalla}")
    time.sleep(espera)


def datos_de_ejemplo():
    """Datos de la primera versión (con las fechas puestas en hoy): la app los tiene que pasar al formato nuevo.

    Quedan las cuentas Efectivo (11), Banco (12) y Billetera virtual (13).
    """
    hoy = datetime.date.fromisoformat(shell("date +%F").strip())
    ejemplo = pathlib.Path(__file__).parent.parent / "app/src/test/resources/datos-version-1.json"
    texto = ejemplo.read_text()
    texto = texto.replace("2026-12-12", hoy.isoformat())
    texto = texto.replace("2026-12-15", (hoy + datetime.timedelta(days=3)).isoformat())
    archivo = salida.parent / "datos-de-ejemplo.json"
    archivo.write_text(texto)
    adb("push", str(archivo), "/data/local/tmp/datos.json")
    shell(f"am force-stop {PAQUETE}")
    dueno = shell(f"stat -c %u /data/data/{PAQUETE}").strip()
    shell(
        f"mkdir -p /data/data/{PAQUETE}/files && cp /data/local/tmp/datos.json {DATOS} && "
        f"chown -R {dueno}:{dueno} /data/data/{PAQUETE}/files && restorecon -R /data/data/{PAQUETE}"
    )


EFECTIVO, BANCO, BILLETERA = 11, 12, 13


def escribir(campo, texto):
    tocar(campo)
    shell(f"input text {texto}")
    time.sleep(0.5)
    cerrar_teclado()


def datos():
    return json.loads(shell(f"cat {DATOS}"))


def gasto_llamado(detalle):
    guardado = datos()
    gasto = next((g for g in guardado["gastos"] if g["detalle"] == detalle), None)
    deuda = next((d for d in guardado["deudas"] if gasto and d["gasto_id"] == gasto["id"]), None)
    return guardado, gasto, deuda


def anotar_un_gasto():
    """Como lo haría una persona que entra desde el widget."""
    abrir("anotar", espera=4)
    captura("02-anotar-con-teclado")
    shell("input text Alfajor")
    cerrar_teclado()
    tocar(re.escape("fuente-0-Billetera virtual"))
    escribir("monto-0", "500")
    tocar("Anotar gasto")
    captura("03-anotado")
    _, gasto, _ = gasto_llamado("Alfajor")
    if gasto is None or gasto["salio"] != [{"cuenta": BILLETERA, "monto": 50000}]:
        raise SystemExit(f"El gasto no quedó bien guardado: {gasto}")
    print("Gasto anotado y guardado:", gasto)


def compra_de_ejemplo():
    """Una parte en efectivo y otra prestada, usando el botón «000»."""
    abrir("anotar", espera=4)
    shell("input text Maruchan")
    cerrar_teclado()
    tocar(re.escape("fuente-0-Efectivo"))
    escribir("monto-0", "10")
    tocar(re.escape("monto-0-000"))
    tocar(re.escape("+ Pagué una parte con otra cuenta"))
    tocar(re.escape("fuente-1-Prestada"))
    escribir("monto-1", "6")
    tocar(re.escape("monto-1-000"))
    escribir("acreedor", "Pedro")
    tocar("Anotar gasto")
    _, gasto, deuda = gasto_llamado("Maruchan")
    if not gasto or gasto["salio"] != [{"cuenta": EFECTIVO, "monto": 1_000_000}] or gasto["prestado"] != 600_000:
        raise SystemExit(f"La compra de ejemplo quedó mal: {gasto}")
    if not deuda or deuda["monto"] != 600_000 or deuda["acreedor"] != "Pedro":
        raise SystemExit(f"La deuda de la compra quedó mal: {deuda}")
    print("Compra con plata prestada anotada, con su deuda")


def tarjeta_en_cuotas():
    """Agregar una tarjeta y comprar en 3 cuotas."""
    abrir("plata")
    tocar(re.escape("+ Agregar cuenta"))
    escribir("cuenta-nombre", "Visa")
    tocar(re.escape("cuenta-tipo-Tarjeta de crédito"))
    tocar("Guardar")
    visa = next((c for c in datos()["cuentas"] if c["nombre"] == "Visa"), None)
    if visa is None or visa["tipo"] != "Tarjeta":
        raise SystemExit(f"No se agregó la tarjeta: {datos()['cuentas']}")

    abrir("anotar", espera=4)
    shell("input text Zapatillas")
    cerrar_teclado()
    tocar("fuente-0-Visa")
    escribir("monto-0", "90")
    tocar(re.escape("monto-0-000"))
    tocar("cuotas-3")
    captura("04-con-tarjeta")
    tocar("Anotar gasto")
    _, gasto, deuda = gasto_llamado("Zapatillas")
    if not gasto or gasto["salio"] != [{"cuenta": visa["id"], "monto": 9_000_000}]:
        raise SystemExit(f"La compra con tarjeta quedó mal: {gasto}")
    if not deuda or (deuda["tarjeta"], deuda["cuotas"], deuda["monto"]) != (visa["id"], 3, 9_000_000):
        raise SystemExit(f"La deuda de la tarjeta quedó mal: {deuda}")
    abrir("deudas")
    captura("11-deudas-en-cuotas")
    print("Compra con tarjeta en 3 cuotas anotada")


def pasar_plata():
    """Sacar del cajero: la plata cambia de lugar sin ser un gasto."""
    abrir("plata")
    # Si todavía no se guardó nada, el archivo sigue en el formato viejo: solo se comparan cantidades.
    antes = datos()
    tocar("pase-de-Banco")
    tocar("pase-a-Efectivo")
    escribir("pase-monto", "1000")
    tocar("Pasar")
    captura("12-pasar-plata")
    guardado = datos()
    pase = guardado["pases"][-1]
    if len(guardado["pases"]) != len(antes["pases"]) + 1 or pase["monto"] != 100_000:
        raise SystemExit(f"El pase no quedó bien: {guardado['pases']}")
    if (pase["de"], pase["a"]) != (BANCO, EFECTIVO) or len(guardado["gastos"]) != len(antes["gastos"]):
        raise SystemExit(f"El pase no quedó bien: {pase}")
    print("Plata pasada de Banco a Efectivo")


def exportar_a_excel():
    abrir("ajustes")
    tocar(re.escape("Exportar a Excel (CSV)"))
    tocar("save|guardar")
    time.sleep(2)
    nombres = shell("ls /sdcard/Download").split()
    archivo = next((n for n in nombres if n.startswith("mis-cuentas-") and n.endswith(".csv")), None)
    if archivo is None:
        captura("fallo-csv")
        raise SystemExit(f"No se exportó el CSV: {nombres}")
    texto = shell(f"cat '/sdcard/Download/{archivo}'")
    if '"Efectivo";"Banco";"Billetera virtual";Prestado;Total' not in texto or "Nafta" not in texto:
        raise SystemExit(f"El CSV no tiene lo esperado: {texto[:300]}")
    print("Exportado para Excel:", archivo)


def guardar_una_copia():
    abrir("ajustes")
    tocar("Guardar una copia")
    tocar("save|guardar")
    time.sleep(2)
    nombres = shell("ls /sdcard/Download").split()
    copia = next((n for n in nombres if n.startswith("mis-cuentas-") and n.endswith(".json")), None)
    if copia is None:
        captura("fallo-copia")
        raise SystemExit(f"No se guardó la copia: {nombres}")
    print("Copia guardada:", copia)
    return copia, json.loads(shell(f"cat '/sdcard/Download/{copia}'"))


def restaurar_la_copia(nombre, contenido):
    abrir("ajustes")
    tocar("Restaurar una copia")
    tocar("Elegir archivo")
    tocar(re.escape(nombre))
    time.sleep(2)
    if json.loads(shell(f"cat {DATOS}")) != contenido:
        captura("fallo-restaurar")
        raise SystemExit("Los datos restaurados no son los de la copia")
    print("Copia restaurada: los datos volvieron a como estaban")


def probar_widgets():
    for boton, nombre in (
        ("Agregar widget de resumen", "resumen"),
        ("Agregar botón «Anotar»", "anotar"),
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
    if buscar("detalle") is None:
        raise SystemExit("El botón del widget no abrió la pantalla de anotar")
    captura("10-desde-el-widget")


def revisar_caidas():
    caidas = adb("logcat", "-d", "-b", "crash").decode(errors="replace")
    if PAQUETE in caidas:
        print(caidas)
        raise SystemExit("La app se cerró con un error")


try:
    adb("root")
    adb("wait-for-device")
    adb("logcat", "-b", "crash", "-c")
    adb("install", "-r", apk)
    abrir("inicio", espera=6)
    captura("01-primera-vez")

    datos_de_ejemplo()
    abrir("inicio", espera=5)
    captura("04-inicio")
    for numero, pantalla in enumerate(("resumen", "plata", "deudas", "ajustes"), start=5):
        abrir(pantalla)
        captura(f"{numero:02}-{pantalla}")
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
print("Todo bien")
