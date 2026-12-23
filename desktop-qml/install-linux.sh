#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
BUILD_DIR="${SCRIPT_DIR}/build"
INSTALL_DIR="${HOME}/.local/bin"
DESKTOP_FILE="${HOME}/.local/share/applications/talentmatch-desktop.desktop"

echo "Building TalentMatch AI Qt6/QML desktop binary..."
cmake -S "${SCRIPT_DIR}" -B "${BUILD_DIR}" -DCMAKE_BUILD_TYPE=Release
cmake --build "${BUILD_DIR}" --config Release -j"$(nproc)"

mkdir -p "${INSTALL_DIR}" "$(dirname "${DESKTOP_FILE}")"
install -m 755 "${BUILD_DIR}/talentmatch-desktop" "${INSTALL_DIR}/talentmatch-desktop"

cat > "${DESKTOP_FILE}" <<EOF
[Desktop Entry]
Name=TalentMatch AI
Comment=Candidate Matching & Screening Agent (Qt6/QML Desktop)
Exec=${INSTALL_DIR}/talentmatch-desktop
Terminal=false
Type=Application
Categories=Office;Development;
EOF

echo "Installed to: ${INSTALL_DIR}/talentmatch-desktop"
echo "Desktop entry: ${DESKTOP_FILE}"
echo "Launch with: talentmatch-desktop"
