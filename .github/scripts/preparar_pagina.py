"""Arma la carpeta que se publica en Cloudflare Pages.

Copia «pagina», le suma la versión más nueva de cada app (bajada de los
releases de este repositorio) y escribe versiones.json, que la página lee
para mostrar el número de versión y el tamaño.

Cloudflare Pages no acepta archivos de más de 25 MiB.
"""

import json
import os
import shutil
import subprocess
import sys
from pathlib import Path

REPO = os.environ["GITHUB_REPOSITORY"]
SALIDA = Path("dist")
DESCARGAS = SALIDA / "descargas"
LIMITE = 25 * 1024 * 1024

# clave: (cómo empieza el tag, archivo del release, archivo que se publica)
APPS = {
    "individual": ("individual-v", "cuentas-claras-individual.apk", "cuentas-claras-individual.apk"),
    "pareja": ("android-v", "cuentas-claras.apk", "cuentas-claras-para-dos.apk"),
}


def gh(*args):
    return subprocess.run(["gh", *args], check=True, capture_output=True, text=True).stdout


def es_de(tag, prefijo):
    return tag.startswith(prefijo)


def listar_releases():
    # --paginate --slurp devuelve una lista de páginas: las aplanamos para no perder
    # variantes si el repositorio supera los 100 releases.
    paginas = json.loads(gh("api", "--paginate", "--slurp", f"repos/{REPO}/releases?per_page=100"))
    return [r for pagina in paginas for r in pagina]


def main():
    shutil.rmtree(SALIDA, ignore_errors=True)
    shutil.copytree("pagina", SALIDA)
    DESCARGAS.mkdir()
    releases = listar_releases()

    versiones = {}
    faltantes = []
    for clave, (prefijo, original, publicado) in APPS.items():
        rel = next(
            (
                r for r in releases
                if not r["draft"] and es_de(r["tag_name"], prefijo)
                and any(a["name"] == original for a in r["assets"])
            ),
            None,
        )
        if rel is None:
            print(f"No hay release de {clave}", file=sys.stderr)
            faltantes.append(clave)
            continue
        tag = rel["tag_name"]
        asset = next(a for a in rel["assets"] if a["name"] == original)
        gh("release", "download", tag, "--repo", REPO, "--pattern", original, "--dir", "bajado", "--clobber")
        bajado = Path("bajado") / original
        tamano_original = bajado.stat().st_size
        destino = DESCARGAS / publicado
        shutil.copy(bajado, destino)
        tamano = destino.stat().st_size
        if tamano > LIMITE:
            sys.exit(f"{publicado} pesa {tamano} bytes: Cloudflare Pages acepta hasta 25 MiB")
        versiones[clave] = {
            "archivo": f"descargas/{publicado}",
            "version": tag[len(prefijo):].split("-build.")[0],
            "tag": tag,
            "tamano": tamano,
            "tamano_original": tamano_original,
            "url_directa": asset["browser_download_url"],
        }
        print(f"{clave}: {tag} → {publicado} ({tamano / 1048576:.1f} MB)")

    if faltantes:
        sys.exit(f"Faltan releases publicados para: {', '.join(faltantes)}")

    (SALIDA / "versiones.json").write_text(json.dumps(versiones, indent=2))


if __name__ == "__main__":
    main()
