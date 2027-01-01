#!/usr/bin/env bash
# Compila el MCP, lo copia fuera del repo y lo registra en Claude Code para todas las carpetas.
#   mcp/instalar.sh CARPETA_DE_RESPALDOS
#   mcp/instalar.sh --volver      repone la versión anterior
# Hace falta Java 21. Antes, el entorno de Android (JDK y caché de Gradle).
set -euo pipefail

destino="${XDG_DATA_HOME:-$HOME/.local/share}/entreno-mcp"

if [[ "${1:-}" == "--volver" ]]; then
    [[ -d "$destino/anterior" ]] || { echo "No hay versión anterior. Para sacarlo: claude mcp remove -s user entreno" >&2; exit 1; }
    mv "$destino/actual" "$destino/descartada"
    mv "$destino/anterior" "$destino/actual"
    mv "$destino/descartada" "$destino/anterior"
    echo "Repuesta la versión anterior."
    exit 0
fi

carpeta="${1:?Uso: mcp/instalar.sh CARPETA_DE_RESPALDOS}"
carpeta="$(realpath -m "$carpeta")"
cd "$(dirname "$0")/.."
./gradlew -q :mcp:test :mcp:installDist

mkdir -p "$destino" "$carpeta"
rm -rf "$destino/anterior"
[[ -d "$destino/actual" ]] && mv "$destino/actual" "$destino/anterior"
cp -r mcp/build/install/entreno-mcp "$destino/actual"

claude mcp remove -s user entreno >/dev/null 2>&1 || true
claude mcp add -s user entreno -- "$destino/actual/bin/entreno-mcp" "$carpeta"
