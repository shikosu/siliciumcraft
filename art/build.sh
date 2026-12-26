#!/usr/bin/env bash
# Régénère tous les visuels du mod, puis les planches de contrôle et la validation.
# Usage : art/build.sh        (BLENDER=/chemin/vers/blender pour un autre Blender)
set -euo pipefail
cd "$(dirname "$0")"
BLENDER="${BLENDER:-$HOME/.local/share/Steam/steamapps/common/Blender/blender}"
RENDERS="$(mktemp -d)"
trap 'rm -rf "$RENDERS"' EXIT
export PYTHONDONTWRITEBYTECODE=1

blender_run() {
    "$BLENDER" --background --factory-startup --python-exit-code 1 --python "$@"
}

python3 make_item_textures.py
python3 make_item_textures_phase5.py
python3 make_item_textures_phase6.py
python3 make_item_textures_phase7.py
python3 make_item_textures_phase8.py
python3 make_item_textures_phase9.py
python3 make_item_textures_phase10.py
python3 make_item_textures_phase11.py
python3 make_item_textures_phase15.py
python3 make_item_textures_phase16.py
python3 make_item_textures_sensors.py
python3 make_advancement_background.py
python3 make_block_textures.py
python3 make_block_textures_phase5.py
python3 make_block_textures_phase6.py
python3 make_block_textures_phase7.py
python3 make_block_textures_phase8.py
python3 make_block_textures_phase9.py
python3 make_block_textures_phase10.py
python3 make_block_textures_phase11.py
python3 make_block_textures_phase12.py
python3 make_block_textures_phase13.py
python3 make_block_textures_phase14.py
python3 make_block_textures_phase15.py
python3 make_block_textures_challenges.py
python3 make_block_textures_displays.py
python3 make_models.py
python3 make_models_phase5.py
python3 make_models_phase6.py
python3 make_models_phase7.py
python3 make_models_phase8.py
python3 make_models_phase9.py
python3 make_models_phase10.py
python3 make_models_phase11.py
python3 make_models_phase12.py
python3 make_models_phase13.py
python3 make_models_phase14.py
python3 make_models_phase15.py
python3 make_models_challenges.py
python3 make_models_displays.py
blender_run make_obj.py | grep make_obj
python3 make_sounds.py
python3 validate.py
blender_run preview_blocks.py -- "$RENDERS" > /dev/null
python3 preview_sheets.py "$RENDERS"
python3 preview_items.py
echo "Planches de contrôle : $PWD/previews"
