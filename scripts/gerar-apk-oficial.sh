#!/usr/bin/env bash
# Gera o APK OFICIAL (release, assinado com a chave de criar-chave.sh) para publicar. Pede a senha no terminal.
set -euo pipefail
APP="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
CHAVE="$HOME/.chaves-android/limpa-contatos.jks"
[ -e "$CHAVE" ] || { echo "Falta a chave: rode scripts/criar-chave.sh primeiro."; exit 1; }
read -rsp "Senha da chave: " SENHA; echo
VERSAO=$(grep versionName "$APP/app/build.gradle" | grep -o "[0-9.]\+")
docker run --rm -u "$(id -u):$(id -g)" -e HOME=/tmp -e ANDROID_HOME=/sdk -e GRADLE_USER_HOME=/gradle \
  -e LIMPA_CHAVE_OFICIAL=/chave/limpa-contatos.jks -e LIMPA_SENHA="$SENHA" \
  -v "$HOME/.cache/carvalloc-android-sdk:/sdk" -v "$HOME/.cache/carvalloc-android-gradle:/gradle" \
  -v "$HOME/.chaves-android:/chave:ro" -v "$APP:/app" -w /app eclipse-temurin:21-jdk \
  ./gradlew --no-daemon -q assembleRelease
mkdir -p "$APP/publicar"
cp "$APP/app/build/outputs/apk/release/app-release.apk" "$APP/publicar/limpa-contatos-$VERSAO.apk"
echo "Pronto: $APP/publicar/limpa-contatos-$VERSAO.apk"
