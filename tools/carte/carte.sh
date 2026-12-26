#!/bin/bash
# Bâtit la carte de démonstration des usines, puis (option) la fait tourner pour la vérifier.
#   tools/carte/carte.sh generer    → run/carte/monde, neuf, tout éteint
#   tools/carte/carte.sh verifier   → copie du monde dans run/carte/essai, disjoncteurs fermés, commandes lancées
#   CARTE_SEULEMENT=bases,lots  → seulement ces plans, dans les deux modes (mise au point)
#   CARTE_PORT=25601            → un autre port, pour en lancer plusieurs à la fois
# Le monde se copie ensuite dans run/saves/ sous un nouveau nom. L'EULA de Minecraft doit être acceptée dans run/carte.
set -euo pipefail
cd "$(dirname "$0")/../.."
mode="${1:-generer}"
mkdir -p run/carte
grep -qs '^eula=true' run/carte/eula.txt || { echo "Acceptez l'EULA : run/carte/eula.txt doit contenir eula=true"; exit 1; }
case "$mode" in
    generer) monde=neuf; rm -rf run/carte/neuf; attendu='CARTE monde enregistré' ;;
    verifier) monde=essai; rm -rf run/carte/essai; cp -r run/carte/monde run/carte/essai; attendu='CARTE BILAN \([0-9]*\) / \1 montages' ;;
    *) echo "usage : $0 generer|verifier"; exit 2 ;;
esac
# Port à part et accès limité à cette machine : un autre serveur ou une partie peuvent rester ouverts.
cat > run/carte/server.properties <<P
level-name=$monde
level-type=minecraft\:flat
level-seed=0
generate-structures=false
gamemode=creative
difficulty=peaceful
spawn-protection=0
spawn-npcs=false
spawn-animals=false
spawn-monsters=false
online-mode=false
server-ip=127.0.0.1
server-port=${CARTE_PORT:-25599}
max-tick-time=-1
view-distance=4
simulation-distance=4
P
./gradlew --no-daemon -Pcarte="$mode" -PcarteSeulement="${CARTE_SEULEMENT:-}" runCarte 2>&1 | tee run/carte/journal.txt || true
# Le serveur s'arrête proprement même après un échec : c'est le journal qui fait foi.
grep -q "$attendu" run/carte/journal.txt || { echo "Échec : voir run/carte/journal.txt"; exit 1; }
if [ "$mode" = generer ]; then
    rm -rf run/carte/monde
    mv run/carte/neuf run/carte/monde
fi
