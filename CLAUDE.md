# Nexus Stream: contexto do projeto (para o Claude)

Leia este arquivo antes de mexer. Ele evita o usuário ter de explicar o projeto de novo.

## O que é

App Android de IPTV, marca "Nexus Stream", para o usuário vender ou dar a clientes. O cliente abre o app,
digita só usuário e senha do plano, e os canais ao vivo carregam sozinhos. Roda em celular, tablet e TV box
com o mesmo APK e a mesma tela (MainActivity).

- Pasta: `C:\Users\Adriano-afweb\Desktop\nexus_stream`
- APK pronto para instalar: `NexusStream.apk` na raiz da pasta (não vai no git, vai na release do GitHub)
- Repositório: https://github.com/Magos-Dev/nexus_streams (público, ramo `main`)
- Logo e mockups do usuário: `design/logo.png`, `design/mockup.png`
- O usuário escreve em português do Brasil, não é programador, quer resposta curta e direta (veja o
  CLAUDE.md global dele). Ele testa instalando o APK à mão e manda foto da tela da TV.

## Aparelhos de teste do usuário

- TV box "ONE TV": Android 6.0.1 (API 23). É o mais difícil; se roda nele, roda nos outros.
  O usuário também chamou um aparelho de "Android 7.1" (MXQ Pro).
- Celular com Android 11.
- Não há adb por rede nos aparelhos (porta 5555 recusada). A instalação neles é manual (pendrive, WhatsApp,
  Drive) e as quedas aparecem na tela de erro do app (`App` + `CrashActivity`): peça a foto dela.
- O emulador do PC funciona desde 04/12/2026 (o recurso "Windows Hypervisor Platform" foi ligado). AVD:
  `Medium_Phone_API_37.0`. Subir: `"$LOCALAPPDATA/Android/Sdk/emulator/emulator.exe" -avd Medium_Phone_API_37.0
  -no-snapshot-save -no-audio -gpu swiftshader_indirect`; instalar: `adb install -r
  app/build/outputs/apk/debug/app-debug.apk`. O usuário já entrou com a conta dele nesse emulador.
  No Git Bash use `export MSYS_NO_PATHCONV=1` antes de `adb shell` com caminhos como `/sdcard`. O primeiro
  botão direcional depois de um toque só tira o Android do modo toque (não chega ao app): envie uma seta
  qualquer antes de testar o controle remoto. `uiautomator dump` mostra os textos e as posições da tela.
- O decodificador `c2.goldfish.*` do emulador falha com os canais ao vivo. `Base.newPlayer()` o ignora
  (num aparelho de verdade ele não existe), e o emulador usa o decodificador por software.

## Painel IPTV

- Painel Xtream/XUI em `http://wrevplay.win` (constante `Base.SERVER`). Redireciona para `dfturbo.top`.
- O cliente digita usuário e senha; o app monta `get.php?username=..&password=..&type=m3u&output=ts`.
- A lista M3U completa tem 33 MB e 340 mil itens (filmes e séries), que estoura a memória de aparelho fraco.
  Por isso `M3u.java` usa a API `player_api.php`: confere a conta (`user_info`: `auth`, `status`),
  lê `get_live_categories` e `get_live_streams`, e monta a URL `base/usuario/senha/stream_id`.
  Só carrega canais ao vivo (cerca de 3.350). Filmes e séries (VOD) NÃO são carregados.
- Se a API falhar, cai para ler o M3U e ignora `/movie/` e `/series/`.
- Nunca grave usuário e senha de teste no código, em arquivos ou aqui: o repositório é público.

## Arquivos (app/src/main/java/com/nexusstream/app)

- `MainActivity`: a tela inteira, feita em código (sem XML de layout). Menu lateral fino (64 dp) que abre (240 dp)
  quando recebe o foco; busca; banner; "ÚLTIMOS CANAIS"; categorias; grade de canais em RecyclerView
  (o cabeçalho é o item 0); tela cheia com lista lateral de canais.
- `Base`: classe pai (Activity). Login (`askLogin`), carregar a lista (`loadPlaylist`), `newPlayer()` (ExoPlayer
  leve: buffer com teto de 16 MB), `loadLogo` (Glide), cores, ajudantes `tv()`, `rounded()`, `gradient()`, `dp()`,
  abas do menu (`TABS`, `matchesTab`) e favoritos.
- `M3u`: leitura dos canais (Xtream e M3U). `Channel`: dados de um canal.
- `Epg`: programa no ar de um canal, pelo `get_short_epg` do painel (título em base64, horários em segundos).
  Monta a chamada a partir da URL do canal (`base/usuario/senha/id`); canal de M3U comum não tem guia.
- `Updater`: atualização pelo GitHub (veja abaixo). `BootReceiver`: abre o app ao ligar o aparelho.
- `App` + `CrashActivity`: tela de erro em processo separado (`:crash`) com o motivo da queda.
- Recursos em `app/src/main/res`: ícones do menu em VectorDrawable (brancos, pintados no código),
  ícone do app (adaptive + legacy), `tv_banner.png`, `xml/file_paths.xml` (FileProvider do atualizador).

## Como a tela funciona

- Menu: CANAIS, FILMES, SÉRIES, ESPORTES, FAVORITOS, CONFIGURAÇÕES. FILMES, SÉRIES e ESPORTES só filtram
  canais ao vivo pelo nome da categoria. CONFIGURAÇÕES abre login e "Sair da conta". GUIA DE TV e DOWNLOADS
  foram retirados (não há dados para eles).
- Foco: itens têm fundo `lit()` (borda ciana grossa com foco ou mouse em cima) e crescem 5%. O menu abre por
  um `OnGlobalFocusChangeListener`.
- Clicar num canal abre tela cheia na hora (`setFullscreen`). Na tela cheia: setas cima/baixo ou CH+/CH-
  trocam de canal; seta esquerda, OK ou MENU abrem o menu de canais; BACK fecha o menu e depois sai.
  Em celular, tocar na tela abre e fecha o menu.
- Menu da tela cheia (`buildPanel`, 510 dp, meio transparente sobre o vídeo): coluna de categorias (grupos de
  `all`, com contagem) e coluna de canais da categoria. O canal que toca fica em destaque azul, com o programa
  e o horário. O guia só é pedido para o canal que toca: pedir os 3.350 pesaria nos aparelhos fracos.
- Barra de baixo (`buildOsd`, `showOsd`, `showProgram`): número, nome, "AO VIVO", programa, horário
  (hora do aparelho), "NO AR" e barra de progresso. Aparece ao trocar de canal e some em 3 segundos; com o menu
  aberto ela fica na tela e some 3 segundos depois que o menu fecha. Sem guia, mostra só o nome do canal.
- O número do canal é a posição dele na lista inteira (`number`), igual na barra e no menu.
- O menu lateral da tela inicial tem fundo em degradê meio transparente (firme à esquerda, some na borda).
- O usuário pediu o estilo de um app de referência (vídeo de IPTV: categorias à esquerda, canais ao lado, linha
  selecionada em destaque, barra de baixo com o programa). Ele aprova desenhos (imagens) antes de eu mexer no
  app: gere um HTML, tire foto com `msedge --headless --screenshot` e envie.
- Segurar um canal favorita. Últimos 10 canais ficam salvos (`recent`).
- Preferências (SharedPreferences "cfg"): `user`, `pass`, `last`, `favs`, `recent`, `upd`.

## Como gerar o APK

Ambiente (Git Bash no Windows):

```
export JAVA_HOME="/c/Program Files/Android/Android Studio/jbr"
export PATH="$JAVA_HOME/bin:$PATH"
export ANDROID_HOME="$LOCALAPPDATA/Android/Sdk"
export JAVA_TOOL_OPTIONS="-Djdk.net.unixdomain.tmpdir=C:/Windows/Temp"   # sem isto o Gradle não conecta no daemon
./gradlew --no-daemon --console=plain assembleDebug
```

- Gradle 9.9.3 (o wrapper baixa na primeira vez, cerca de 130 MB). AGP 9.5.3, compileSdk e targetSdk 37,
  minSdk 23. O APK sai em `app/build/outputs/apk/debug/app-debug.apk`; copie para `NexusStream.apk`.
- Conferir: `$ANDROID_HOME/build-tools/36.0.0/apksigner.bat verify --verbose <apk>` (precisa de JAVA_HOME) e
  `aapt2.exe dump badging <apk>` (versão e minSdk).
- Assinado com a chave debug em `~/.android/debug.keystore`. Gere sempre neste PC: outra chave faz o Android
  recusar a atualização por cima. Não faça cópia da chave para o repositório.
- Depois de gerar, apague `.gradle`, `build` e `app/build` (ficam fora do git, mas pesam).

## Publicar uma versão nova (atualização nos aparelhos)

1. Aumente `val release` no topo de `app/build.gradle.kts` (vira `versionName`; `versionCode` = 100 + release).
2. Gere o APK, confira, copie para `NexusStream.apk`.
3. `git add -A`, `git commit`, `git push`. Autor do commit: `Magos-Dev <Magos-Dev@users.noreply.github.com>`
   (configurado no repositório; não use o e-mail pessoal do usuário). Termine a mensagem com a linha
   `Co-Authored-By: Claude ... <noreply@anthropic.com>`.
4. `"/c/Program Files/GitHub CLI/gh.exe" release create vN NexusStream.apk --repo Magos-Dev/nexus_streams --title "Nexus Stream N" --notes "..."`
   (`gh` está instalado e logado como Magos-Dev; não fica no PATH).
5. O app consulta `https://github.com/Magos-Dev/nexus_streams/releases/latest` (redireciona para `/tag/vN`),
   compara N com o `versionName` instalado, baixa `releases/download/vN/NexusStream.apk` e abre o instalador.
   Checa no máximo 1 vez por hora. O cliente sempre confirma a instalação com um toque.
6. O nome do arquivo na release tem de ser exatamente `NexusStream.apk`.

Estado: release 2 (tag v2) publicada em 04/12/2026 (barra de programa e menu novo). O atualizador ainda não foi
testado num aparelho de verdade: a v1 instalada deve oferecer "Nova versão disponível" ao abrir.

## Armadilhas já encontradas (não repita)

- Android 6 (API 23): o Glide 5 cai com `NoClassDefFoundError java/util/function/Supplier`. Use Glide 4.16.0 e
  mantenha `isCoreLibraryDesugaringEnabled = true` com `desugar_jdk_libs`. Evite APIs acima de 23 sem checar.
  O lint (`gradle lintDebug`) não pega esse tipo de problema em biblioteca.
- `new LinearLayout.LayoutParams(w, h, Gravity.X)` NÃO é gravidade: o terceiro número é o peso. Use
  `lp.gravity = ...`. (FrameLayout.LayoutParams tem o construtor com gravidade.)
- `onBackPressed` só funciona porque o manifest tem `android:enableOnBackInvokedCallback="false"`.
- targetSdk 37 desenha sob as barras do sistema: a raiz aplica os insets como padding.
- Campo de classe com lambda que usa outro campo declarado depois dá "illegal forward reference": use `this.campo`.
- Em tela larga a versão antiga escondia a lista (tela cheia automática em paisagem): a lista nunca aparecia e o
  bug de memória/Glide ficou escondido. Não esconda a lista por orientação.
- PlayerView com `setUseController(false)` não trata toque: há uma View transparente por cima para isso.
- TV box costuma dizer que tem tela de toque e que não é TV: não decida a interface por isso. A tela é uma só.
- Android 6 a 7.1.0 não conhece a raiz ISRG Root X1: o GitHub entrega o APK por um servidor com certificado Let's Encrypt
  (`release-assets.githubusercontent.com`) e o download cai com "Trust anchor not found". `Updater.tls()` confia no sistema
  mais a raiz de `res/raw/isrg_root_x1.pem` e segue os redirecionamentos à mão. Aparelho com a v1 ou v2 não consegue se
  atualizar sozinho: instale a v3 à mão uma vez. O toast de erro do download mostra a causa (classe e mensagem).
- Mensagens de erro de rede viram português em `Base.friendly()`; erro de login vira "usuário ou senha inválidos".

## Ideias que o usuário mostrou e ainda não existem

O usuário mandou fotos de um app de referência (estilo IBO Player) e quer algo parecido:
- Tela inicial com banner grande de destaque, "Continue assistindo", "Top filmes da semana", "Top séries",
  categorias com cartões grandes ("Jogos do dia", "Netflix", "4K", "Legendados").
- TV ao Vivo com 3 colunas: categorias, canais com número e logo, e painel com o programa atual (EPG).
- Isso precisa de dados que o app não carrega: filmes e séries (VOD, endpoints `get_vod_streams` e
  `get_series` do painel) e guia de programação (`get_short_epg`). Foram feitos os "Últimos canais" e o guia do
  canal que está tocando (barra de baixo). O guia de todos os canais na lista ainda não existe.
- Outras ideias: instalação silenciosa não existe sem root; versão "device owner" não foi pedida.
