# Slider

Quebra-cabeça de blocos deslizantes para Android (estilo Klotski / Huarong Dao).
Leve o bloco vermelho 2×2 até a saída verde na parte de baixo do tabuleiro 4×5.

- 80 fases, ordenadas por dificuldade (de 4 a 169 movimentos mínimos), todas verificadas por um solver BFS
- Arraste os blocos com o dedo; cada casa percorrida conta 1 movimento
- Desfazer, Reiniciar e Dica (mostra o próximo passo da solução ótima)
- Estrelas por desempenho e recorde salvo por fase

## Build

Sem Gradle — só as ferramentas do SDK empacotadas no Ubuntu/Debian:

```sh
sudo apt-get install android-sdk android-sdk-platform-23 dalvik-exchange
./build.sh            # gera build/Slider.apk
```

O APK é assinado com uma chave local criada em `~/.android/slider-debug.keystore`
(use a mesma chave para conseguir atualizar o app instalado sem desinstalar).

## iPhone (web app)

A pasta `web/` tem o mesmo jogo como web app instalável (PWA), feito para iPhone 13 em diante:
mesmo visual, brilho nos movimentos, sons, música, 80 fases, funciona offline.

1. Publique a pasta `web/` em qualquer hospedagem HTTPS. Para usar o GitHub Pages: em
   *Settings → Pages → Source* escolha **GitHub Actions**; o workflow `.github/workflows/pages.yml`
   publica a cada push em `main` (ou rode-o manualmente em *Actions*).
2. No iPhone, abra o link no **Safari** → botão Compartilhar → **Adicionar à Tela de Início**.

Para testar localmente: `python3 -m http.server -d web 8000`.
Ao mudar arquivos de `web/`, aumente `VERSION` em `web/sw.js` para os iPhones baixarem a versão nova.
