#!/bin/bash
# AngelOS: aplica los parches de vendor/angelos/patches sobre el árbol de LineageOS.
# Cada carpeta es un proyecto, con "_" en lugar de "/" (frameworks_base -> frameworks/base).
# Se puede ejecutar las veces que haga falta: los parches ya aplicados se saltan.
# Uso: bash vendor/angelos/patches/aplicar.sh   (después de cada "repo sync")
set -e
DIR="$(cd "$(dirname "$0")" && pwd)"
TOP="$(cd "$DIR/../../.." && pwd)"
for proj in "$DIR"/*/; do
    path="$(basename "$proj" | tr '_' '/')"
    for p in "$proj"*.patch; do
        [ -e "$p" ] || continue
        if git -C "$TOP/$path" apply --reverse --check "$p" 2>/dev/null; then
            echo "ya aplicado: $path/$(basename "$p")"
        else
            git -C "$TOP/$path" apply "$p"
            echo "aplicado:    $path/$(basename "$p")"
        fi
    done
done
