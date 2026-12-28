#!/usr/bin/env bash
# Cria a CHAVE OFICIAL do Limpa Contatos (uma vez só, na vida do app). O Edivan roda no terminal dele: a senha
# é digitada lá e não fica gravada em lugar nenhum. Sem esta chave (e a senha) nunca mais dá pra atualizar o app.
# Fica FORA do repositório: ~/.chaves-android/limpa-contatos.jks → guardar uma cópia no backup.
set -euo pipefail
DIR="$HOME/.chaves-android"
mkdir -p "$DIR" && chmod 700 "$DIR"
[ -e "$DIR/limpa-contatos.jks" ] && { echo "A chave já existe em $DIR/limpa-contatos.jks — não criei outra."; exit 1; }
docker run --rm -it -u "$(id -u):$(id -g)" -v "$DIR:/chave" eclipse-temurin:21-jdk \
  keytool -genkeypair -keystore /chave/limpa-contatos.jks -storetype PKCS12 -alias limpa-contatos \
  -keyalg RSA -keysize 4096 -validity 36500 -dname "CN=Limpa Contatos, O=CarvAlloc, C=BR"
chmod 600 "$DIR/limpa-contatos.jks"
echo "Pronto: $DIR/limpa-contatos.jks — guarde uma cópia dela e a senha num lugar seguro."
