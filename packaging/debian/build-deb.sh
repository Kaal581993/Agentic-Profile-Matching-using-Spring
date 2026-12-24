#!/usr/bin/env bash
set -euo pipefail

VERSION="${1:-1.3.0}"
BINARY_PATH="${2:-build-qml/talentmatch-desktop}"
OUT_DIR="${3:-dist-packages}"
PKG_NAME="talentmatch-desktop"
ARCH="amd64"
STAGE="${OUT_DIR}/${PKG_NAME}_${VERSION}_${ARCH}"

if [[ ! -f "${BINARY_PATH}" ]]; then
  echo "Binary not found at ${BINARY_PATH}. Build desktop-qml first." >&2
  exit 1
fi

rm -rf "${STAGE}"
mkdir -p "${STAGE}/DEBIAN" \
         "${STAGE}/usr/bin" \
         "${STAGE}/usr/share/applications" \
         "${STAGE}/usr/share/doc/${PKG_NAME}"

cat > "${STAGE}/DEBIAN/control" <<EOF
Package: ${PKG_NAME}
Version: ${VERSION}
Section: utils
Priority: optional
Architecture: ${ARCH}
Depends: libc6, libstdc++6, libqt6core6 | libqt6core6t64, libqt6gui6 | libqt6gui6t64, libqt6qml6, libqt6quick6, libqt6network6
Maintainer: Viral Prajapati <viral.prajapati@example.com>
Homepage: https://github.com/Kaal581993/Agentic-Profile-Matching-using-Spring
Description: TalentMatch AI (resume-matching-agent-app) Qt 6 / QML desktop client
 Cross-platform native Qt 6 Quick / QML desktop client for the TalentMatch AI
 Candidate Matching & Screening Agent (Spring Boot + Spring AI + LangGraph4j).
 Supports resume upload, 3-round screening, pairwise compare, and trace auditing.
EOF

install -m 755 "${BINARY_PATH}" "${STAGE}/usr/bin/talentmatch-desktop"
install -m 644 desktop-qml/assets/talentmatch-desktop.desktop \
  "${STAGE}/usr/share/applications/talentmatch-desktop.desktop"
if [[ -f LICENSE ]]; then
  install -m 644 LICENSE "${STAGE}/usr/share/doc/${PKG_NAME}/copyright"
fi

dpkg-deb --build --root-owner-group "${STAGE}" "${OUT_DIR}/${PKG_NAME}_${VERSION}_${ARCH}.deb"
rm -rf "${STAGE}"
echo "Built ${OUT_DIR}/${PKG_NAME}_${VERSION}_${ARCH}.deb"
