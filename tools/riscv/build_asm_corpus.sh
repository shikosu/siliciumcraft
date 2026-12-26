#!/bin/sh
# Régénère les binaires de référence de l'assembleur du jeu avec llvm-mc (LLVM 22).
# Chaque corpus tient dans une seule section et ne doit laisser aucune relocalisation : il n'y a pas
# d'éditeur de liens.
set -eu
root=$(CDPATH= cd -- "$(dirname -- "$0")/../.." && pwd)
out="$root/src/test/resources/riscv/asm"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT

python3 -I "$root/tools/riscv/gen_asm_corpus.py" "$out"

for source in "$out"/*.s; do
    name=$(basename "$source" .s)
    section=.text
    [ "$name" = rodata ] && section=.rodata
    llvm-mc -triple=riscv32 -mattr=-relax -filetype=obj "$source" -o "$tmp/$name.o"
    if llvm-objdump -r "$tmp/$name.o" | grep -q R_RISCV; then
        echo "$name : relocalisations restantes" >&2
        exit 1
    fi
    llvm-objcopy -O binary -j "$section" "$tmp/$name.o" "$out/$name.bin"
    echo "$name : $(wc -c < "$out/$name.bin") octets"
done
