# BabaCam

App Android (APK) para assistir à babá eletrônica / câmera IP pela rede Wi-Fi de casa,
pensado para câmeras **Motorola / Hubble Connect** que transmitem por RTSP.

## Funções
- **Vídeo ao vivo** com áudio (RTSP, via Media3/ExoPlayer), com reconexão automática.
- **Alerta de choro**: mede o som da câmera e envia uma notificação com alarme e vibração
  quando o som passa do limite por alguns segundos. Funciona com a tela apagada e com o app no mudo.
- **Janela flutuante**: ao minimizar (botão início ou voltar), o vídeo continua numa janelinha por cima dos outros apps.
- **Foto** da imagem atual e **gravação** de vídeo em MP4, salvos na galeria (pasta `BabaCam`).

## Configuração
1. Descubra o IP da câmera (app do roteador ou no Hubble Connect, em informações da câmera).
2. No BabaCam, abra **Config.**, informe o IP. Endereço padrão usado:
   `rtsp://IP:6667/blinkhd` (padrão comum das câmeras Motorola/Hubble).
3. Se o seu modelo usar outro endereço, preencha **URL completa**.
   Teste antes no VLC do celular (Abrir fluxo de rede) se tiver dúvida.

Celular e câmera precisam estar na mesma rede Wi-Fi (o app não usa a nuvem da Hubble).

## Compilar
```
./gradlew assembleRelease
```
Os APKs ficam em `app/build/outputs/apk/release/` (`arm64-v8a` para celulares atuais,
`armeabi-v7a` para aparelhos antigos de 32 bits).
