#!/usr/bin/env bash
# Gera o APK do Limpa Contatos sem Android Studio: tudo em Docker, como o usuário (nada de arquivo de root).
# Usa o mesmo SDK e cache do Gradle do app de entregas (~/.cache), baixados uma vez só.
# Uso: scripts/gerar-apk.sh   → APK de teste (debug), pra instalar pelo cabo ou mandar pro celular
set -euo pipefail
APP="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SDK="$HOME/.cache/carvalloc-android-sdk"
GRADLE="$HOME/.cache/carvalloc-android-gradle"
mkdir -p "$SDK" "$GRADLE"
docker run --rm -u "$(id -u):$(id -g)" -e HOME=/tmp -e ANDROID_HOME=/sdk -e GRADLE_USER_HOME=/gradle \
  -v "$SDK:/sdk" -v "$GRADLE:/gradle" -v "$APP:/app" -w /app eclipse-temurin:21-jdk \
  ./gradlew --no-daemon -q assembleDebug
find "$APP/app/build/outputs/apk/debug" -name '*.apk' -mmin -30 -print
