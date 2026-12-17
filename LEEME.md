# MASTER Music

App de música local para Android 5.0 o superior. Java nativo, sin librerías externas.

## Instalar
Copia `MASTER-Music.apk` al teléfono, ábrelo y permite "instalar apps desconocidas".

## Compilar (Ubuntu/Debian)
    sudo apt install aapt apksigner zipalign dalvik-exchange android-sdk-platform-23 openjdk-21-jdk zip
    ./build.sh

`master.keystore` es la firma de la app: guárdala. Sin ella no podrás actualizar la app instalada.

## Estructura (src/com/master/music)
- Library, Art: música del teléfono y carátulas
- Playback, PlaybackService, PlayQueue: audio, segundo plano, notificación
- LyricsRepo, Lrc, Tags: letras (archivo, LRCLIB, lyrics.ovh)
- MainActivity, NowPlaying, LyricsView, Row, Pager, Sheet, WaveBar, PlayButton, ArtView, Ui: interfaz

## Créditos
Iconos Iconly (paquete react-iconly, MIT); pausa, anterior, siguiente, aleatorio, repetir, cola, nota y cerrar son propios.
Tipografías Figtree y Bricolage Grotesque (OFL).
