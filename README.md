# Nexus Stream

App Android (celular, tablet e TV box) para assistir canais de TV ao vivo de um painel IPTV Xtream.
O cliente digita só usuário e senha; o app carrega os canais sozinho.

- Menu lateral fino que abre com o foco do controle remoto, do mouse ou do toque.
- Canal abre em tela cheia; o menu de categorias e canais aparece na lateral, meio transparente, para trocar.
- Barra de baixo com o número, o nome, o programa no ar, o horário e o progresso (quando o painel tem guia).
- Categorias, pesquisa, favoritos (segurar o canal) e últimos canais assistidos.
- Abre sozinho quando o aparelho liga (precisa abrir o app uma vez depois de instalar).
- Atualização pelo GitHub: o app mostra "Nova versão disponível" e instala com um toque.
- Funciona do Android 6 (API 23) em diante.

## Como gerar o APK

Precisa do Android Studio (JDK e Android SDK). Na pasta do projeto:

```
./gradlew assembleDebug
```

O APK sai em `app/build/outputs/apk/debug/app-debug.apk`. Renomeie para `NexusStream.apk`.

Gere sempre os APKs no mesmo computador. A chave de assinatura (debug) fica nele, e o Android só
atualiza por cima de um app assinado com a mesma chave.

## Endereço do painel

O endereço do painel fica na constante `SERVER` em `app/src/main/java/com/nexusstream/app/Base.java`.

## Como publicar uma atualização

1. Em `app/build.gradle.kts`, aumente o valor de `release` (por exemplo, de 1 para 2).
2. Gere o APK e renomeie para `NexusStream.apk`.
3. No GitHub, crie uma release com a tag `v` + o número (`v2`) e anexe o `NexusStream.apk`.

Os aparelhos consultam a última release ao abrir o app (no máximo uma vez por hora). Se a tag for
maior que a versão instalada, o app oferece baixar e instalar. O Android sempre pede uma confirmação
do cliente para instalar.

O repositório do atualizador é definido em `Updater.java` (constante `REPO`).

## Estrutura

- `MainActivity`: tela única (menu lateral, categorias, grade de canais, tela cheia, últimos canais).
- `Base`: login, player (ExoPlayer) e ajudantes de desenho.
- `M3u`: carrega os canais pela API do painel Xtream (ou de uma playlist M3U comum).
- `Epg`: lê do painel o programa que está no ar no canal.
- `Updater`: consulta a release mais recente e baixa o APK.
- `App` e `CrashActivity`: mostram o motivo de uma queda do app numa tela própria (aparelho de TV quase nunca tem adb).
- `BootReceiver`: abre o app ao ligar o aparelho.
