# Limpa Contatos (app Android)

App simples para limpar os contatos do celular. Não usa internet: nada sai do aparelho.

- Filtros: **Repetidos** (mesmo número salvo em mais de um contato), **Sem nome**, **Sem número** e **Todos**.
- Nos repetidos, fica o mais completo (★: com nome e mais dados) e os outros já vêm marcados — dá para mudar.
- **Antes de apagar, salva um backup** `contatos-backup-AAAA-MM-DD-HHMMSS.vcf` em Downloads. Se o backup falhar,
  nada é apagado. Para voltar: abrir o .vcf no celular (o app Contatos importa).
- Contato da conta Google some dos outros aparelhos da conta e fica 30 dias na lixeira do Google Contatos.

Número repetido: só dígitos, sem o 55 e sem o 0 da operadora, sem o 9 a mais do celular; compara DDD + 8 últimos
dígitos (sem DDD, os 8 últimos). Números com menos de 8 dígitos (190, *144) não entram.

Código: Java puro, sem bibliotecas (Android 8 ou mais novo). `Contatos.java` lê/agrupa/backup/apaga;
`MainActivity.java` é a tela.

Gerar o APK: `scripts/gerar-apk.sh` (Docker, sem Android Studio) → `app/build/outputs/apk/debug/app-debug.apk`.
Instalar pelo cabo: `adb install -r app/build/outputs/apk/debug/app-debug.apk`.

Publicar (GitHub Releases): uma vez só, `scripts/criar-chave.sh` (chave oficial em ~/.chaves-android, fora do repo; guardar
cópia + senha). A cada versão: subir versionCode/versionName, `scripts/gerar-apk-oficial.sh` → `publicar/limpa-contatos-X.apk`.

## Diário
- 28/12/2026 (Claude Code): versão 1.0.0 criada, APK de teste gerado. Falta testar num celular de verdade.
- 28/12/2026 (Claude Code): pesquisa por nome ou número; aviso do WhatsApp na confirmação; chave debug fixa em ~/.cache/limpa-contatos-home (o celular aceita atualizar). Instalado no Moto E7 do Edivan.
