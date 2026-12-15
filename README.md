# SupCam Plus

App Android para câmaras de ação MStar (as mesmas da app SupCam Pro), com:

- **Definições ao vivo:** painel por cima da imagem; cada alteração aplica-se logo, sem fechar nada.
- **Rodar 180°:** botão para rodar/espelhar a pré-visualização, e a opção "Rotação da câmara" (`MovieSpin`) que roda também o que a câmara grava.
- **Editor de vídeo:** cortar, rodar 90/180/270, espelhar, velocidade, sem áudio, guardar fotograma.

## Instalar
1. Separador **Actions** > **Build APK** > abrir a última execução verde.
2. Em **Artifacts**, descarregar `supcam-plus-debug` e abrir o ZIP.
3. Instalar o `.apk` (permitir "apps desconhecidas").
4. Ligar o telemóvel ao Wi-Fi da câmara e abrir a app.

Detalhes do protocolo em [docs/PROTOCOLO.md](docs/PROTOCOLO.md).

A app **Dispositivos** (USB-C, Bluetooth LE e guia de recuperação Android) é independente desta — ver [devtools/](devtools/).
