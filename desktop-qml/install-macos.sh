#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
BUILD_DIR="${SCRIPT_DIR}/build"

echo "Building TalentMatch AI Qt6/QML macOS app bundle..."
cmake -S "${SCRIPT_DIR}" -B "${BUILD_DIR}" -DCMAKE_BUILD_TYPE=Release
cmake --build "${BUILD_DIR}" --config Release -j"$(sysctl -n hw.ncpu)"

if command -v macdeployqt >/dev/null 2>&1; then
  macdeployqt "${BUILD_DIR}/talentmatch-desktop.app" -qmldir="${SCRIPT_DIR}/qml"
fi

rm -rf "/Applications/TalentMatch AI.app"
cp -R "${BUILD_DIR}/talentmatch-desktop.app" "/Applications/TalentMatch AI.app"
echo "Installed to: /Applications/TalentMatch AI.app"
