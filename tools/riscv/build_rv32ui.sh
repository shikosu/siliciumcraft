#!/usr/bin/env bash
# Assemble la suite officielle rv32ui en binaires plats, chargés à l'adresse 0 par le banc de certification.
# Usage : tools/riscv/build_rv32ui.sh <copie de riscv-tests> <dossier de sortie>
# Outils : clang, llvm-objcopy, llvm-objdump (aucun éditeur de liens nécessaire).
set -euo pipefail
tests=$1
out=$2
here=$(cd "$(dirname "$0")" && pwd)
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

# fence_i : extension Zifencei. ma_data : accès non alignés, que le mod arrête (docs/09-CPU-RV32I.md).
skipped=" fence_i ma_data "

for source in "$tests"/isa/rv32ui/*.S; do
    name=$(basename "$source" .S)
    [[ $skipped == *" $name "* ]] && continue
    # Les données restent dans .text : sans éditeur de liens, le code ne peut viser que sa propre section.
    clang --target=riscv32 -march=rv32i -mabi=ilp32 -E -D__riscv_xlen=32 -Wno-macro-redefined \
        -I"$here" -I"$tests/isa/macros/scalar" "$source" \
        | sed 's/^\s*\.data\b.*/.text/; s/\.pushsection \.data[^;]*/.pushsection .text/' > "$work/$name.s"
    clang --target=riscv32 -march=rv32i -mabi=ilp32 -c "$work/$name.s" -o "$work/$name.o"
    if llvm-objdump -r "$work/$name.o" | grep -q R_RISCV; then
        echo "$name : adresse non résolue, le binaire serait faux" >&2
        exit 1
    fi
    llvm-objcopy -O binary -j .text "$work/$name.o" "$out/$name.bin"
done
