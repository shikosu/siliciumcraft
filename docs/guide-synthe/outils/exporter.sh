#!/bin/sh
# Refait donnees/*.json à partir du code du mod (paquetage sim seulement, sans Minecraft). Il faut un JDK 21.
#   docs/guide-synthe/outils/exporter.sh [dossier du JDK]
set -e
cd "$(dirname "$0")/../../.."
JDK="${1:-$JAVA_HOME}"
CLASSES="$(mktemp -d)"
trap 'rm -rf "$CLASSES"' EXIT
"${JDK:+$JDK/bin/}javac" -d "$CLASSES" $(find src/main/java/eu/teovidal/siliciumcraft/sim -name '*.java') docs/guide-synthe/outils/*.java
"${JDK:+$JDK/bin/}java" -cp "$CLASSES" ExportGuide docs/guide-synthe/donnees
