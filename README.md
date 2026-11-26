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
