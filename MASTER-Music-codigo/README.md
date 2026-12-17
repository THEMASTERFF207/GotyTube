# 🎵 GotyTube — Reproductor de Música Nativo para Android

¡Hola, hermano! Bienvenido a **GotyTube**, la aplicación de música nativa para Android hecha con mucho cariño, sin librerías externas, sin complicaciones y pensada para que escuches tu música local como se merece: rápido, directo y sin que te estorben cosas que no necesitas.

Si te cansaste de reproductores que traen mil funciones que nunca usas, que consumen batería de más, que te obligan a crearte una cuenta, que te muestran anuncios cada dos segundos o que necesitan internet para todo, GotyTube es para vos. Esta app reproduce la música que ya tenés guardada en tu teléfono, desde el almacenamiento interno o la tarjeta SD, con una interfaz limpia, ligera y que funciona sin conexión. Nada de suscripciones, nada de nube, nada de registros. Tu música, tu dispositivo, tus reglas.

---

## 📱 ¿Qué es GotyTube?

GotyTube es un reproductor de música local nativo para Android 5.0 (API 21) en adelante. Está escrito en **Java puro**, usa el **MediaStore** del sistema para indexar tu biblioteca, y no depende de ninguna librería de terceros para funcionar. Eso lo hace rápido, estable y fácil de mantener.

Está diseñada para ser liviana en recursos, respetuosa con tu batería y totalmente usable sin conexión a internet. Las únicas cosas que necesitan red son las letras de canciones (si las buscás online), pero incluso eso es opcional.

---

## 🎧 Funcionalidades Principales

### 📚 Biblioteca musical
GotyTube lee la música de tu teléfono directamente desde el índice del sistema (MediaStore) y la organiza en pestañas:

- **Canciones**: lista completa de todos los tracks encontrados.
- **Álbumes**: agrupados por nombre de álbum y artista.
- **Artistas**: todos los intérpretes con sus respectivos temas.
- **Listas**: reproducción ordenada y colas de escucha.
- **Carpetas**: navegación por directorios de tu almacenamiento.

La biblioteca se actualiza al detectar cambios en el almacenamiento, así que si copiás música nueva, la app la verá.

### ▶️ Reproducción de audio
Motor de audio basado en `MediaPlayer` de Android con:

- Play / pausa / anterior / siguiente.
- Repetir una canción o repetir toda la cola.
- Reproducción aleatoria (shuffle).
- Cola de reproducción editable.
- Control de enfoque de audio (pausa automática si recibís una llamada o sacás los auriculares).
- Temporizador de sueño para apagar la reproducción después de un tiempo.

### 🎶 Letras de canciones
GotyTube busca y muestra las letras de lo que estás escuchando, con este orden de prioridad:

1. Letra guardada manualmente en el archivo.
2. Letra embebida en los metadatos del audio.
3. **LRCLIB** (letras sincronizadas y texto plano, por coincidencia exacta o búsqueda).
4. **lyrics.ovh** (texto plano como respaldo).

Las letras sincronizadas se muestran al ritmo de la canción para que puedas seguirla mientras escuchás.

### 🖼️ Carátulas y arte de álbum
La app muestra la carátula de cada canción, leyéndola de los metadatos del archivo o generando una representación visual si no hay imagen disponible.

### 🎚️ Ecualizador y controles de sonido
Incluye ecualizador para ajustar frecuencias graves, medios y agudos a tu gusto, junto con controles de volumen y balance.

### 🔔 Notificación y segundo plano
Gracias a `PlaybackService`, la música sigue sonando aunque cierres la app o bloquees el pantalla. Las notificaciones te permiten controlar la reproducción sin tener que abrir GotyTube de nuevo.

---

## 🧱 Estructura del Proyecto

```
GotyTube/
├── AndroidManifest.xml      # Manifiesto de la aplicación
├── build.sh                 # Script de compilación para Linux
├── master.keystore          # Clave de firma de la APK
├── iconly.json              # Definición de iconos Iconly
├── icons.py                 # Generador de iconos
├── LEEME.md                 # Documentación original (español)
├── README.md                # Este archivo
├── assets/
│   ├── body.ttf             # Tipografía principal
│   ├── display.ttf          # Tipografía de pantalla
│   ├── semi.ttf             # Tipografía semibold
│   └── ICONLY_LICENSE.txt   # Licencia de los iconos
├── res/
│   ├── drawable/            # Iconos y elementos gráficos vectoriales
│   ├── drawable-nodpi/      # Recursos sin densidad
│   ├── mipmap-*/            # Iconos de launcher para distintas densidades
│   └── values/
│       ├── colors.xml       # Colores de la app
│       └── styles.xml       # Estilos y tema visual
├── src/
│   └── com/
│       └── master/
│           └── music/
│               ├── Art.java                 # Carátulas y arte de álbum
│               ├── ArtView.java             # Vista de visualización de arte
│               ├── Library.java             # Índice de música del dispositivo
│               ├── Lrc.java                 # Lectura de letras LRC
│               ├── LyricsRepo.java          # Repositorio de letras (archivo, LRCLIB, lyrics.ovh)
│               ├── LyricsView.java          # Vista de letras sincronizadas
│               ├── MainActivity.java        # Actividad principal y pestañas
│               ├── NowPlaying.java          # Pantalla de reproducción actual
│               ├── Pager.java               # Navegación entre vistas
│               ├── Playback.java            # Motor de audio (MediaPlayer)
│               ├── PlaybackService.java     # Servicio en segundo plano
│               ├── PlayButton.java          # Botón de reproducción personalizado
│               ├── PlayQueue.java           # Cola de reproducción
│               ├── Row.java                 # Filas de lista genéricas
│               ├── Sheet.java               # Hojas modulares de interfaz
│               ├── Store.java               # Almacenamiento de preferencias
│               ├── Tags.java                # Lectura de metadatos de audio
│               ├── Text.java                # Utilidades de texto
│               ├── Track.java               # Modelo de canción
│               ├── Ui.java                  # Utilidades de interfaz
│               └── WaveBar.java             # Visualizador de forma de onda
└── test/                    # Pruebas unitarias
```

---

## 🛠️ Tecnologías Utilizadas

GotyTube está construida con la pila nativa de Android, sin frameworks pesados ni dependencias externas:

- **Java 8**: lenguaje de programación principal.
- **Android SDK (API 21 min, API 33 target)**: compatibilidad desde Android 5.0 Lollipop.
- **MediaPlayer**: motor de audio nativo de Android.
- **MediaStore**: acceso al índice de contenido multimedia del sistema.
- **AAPT, APKSigner, ZipAlign, Dalvik-Exchange**: herramientas de compilación y empaquetado.
- **Iconly**: paquete de iconos gratuitos (licencia MIT).
- **Tipografías**: Figtree y Bricolage Grotesque (SIL Open Font License).

No usa Gradle, no usa Kotlin, no usa Jetpack, no usa librerías de terceros para red o UI. Es Java puro compilado directamente a DEX.

---

## 📦 Cómo Instalar GotyTube

### Opción 1: Instalar el APK (más fácil)

1. Consiguí el archivo `GotyTube.apk` (o `MASTER-Music.apk` si aún no lo renombraste).
2. Copialo a tu teléfono Android.
3. Abrí el archivo con el gestor de archivos.
4. Si te pide, permití "Instalar apps desconocidas" desde esa fuente.
5. Tocá "Instalar" y esperá a que termine.
6. Abrí GotyTube desde tu lista de aplicaciones.

### Opción 2: Compilar desde el código (Linux / Ubuntu / Debian)

Si querés compilar la app vos mismo, necesitás estas herramientas instaladas:

```bash
sudo apt install aapt apksigner zipalign dalvik-exchange android-sdk-platform-23 openjdk-21-jdk zip
```

Luego, en la carpeta del proyecto:

```bash
./build.sh
```

Esto generará el archivo `build/GotyTube.apk` firmado y listo para instalar.



---

## 🚀 Cómo Usar GotyTube

1. **Abrí la app** y esperá un momento mientras indexa tu música.
2. **Navegá por las pestañas**: Canciones, Álbumes, Artistas, Listas o Carpetas.
3. **Tocá cualquier canción** para empezar a reproducirla.
4. **Usá los controles** de play, pausa, anterior y siguiente en la pantalla principal o en la notificación.
5. **Activá el temporizador de sueño** si te gusta dormir escuchando música.
6. **Buscá letras** tocando el ícono de letras; GotyTube las buscará automáticamente.
7. **Ajustá el ecualizador** para que el sonido se adapte a tus auriculares o parlantes.

---

## 🤝 Contribuir

GotyTube es un proyecto abierto a mejoras. Si tenés ideas para agregar nuevas funciones, corregir bugs, traducir a más idiomas o mejorar el diseño, sos más que bienvenido:

1. Hacé un **fork** del repositorio.
2. Creá una rama con tu función: `git checkout -b mi-mejora`.
3. Hacé tus cambios y commit: `git commit -m "feat: describí tu cambio"`.
4. Pusheá a tu rama: `git push origin mi-mejora`.
5. Abrí un **Pull Request** explicando qué cambiaste y por qué.

También podés abrir **Issues** para reportar bugs o sugerir características.

---

## 📄 Licencia

Este proyecto se distribuye bajo términos abiertos. Los iconos de Iconly están bajo licencia MIT. Las tipografías Figtree y Bricolage Grotesque están bajo la SIL Open Font License (OFL). Revisá los archivos correspondientes para más detalles.

---

## 🙌 Créditos

- **GotyTube** — Reproductor de música nativo para Android.
- **Iconos**: [Iconly](https://web.iconly.pro/?is_free=1) (paquete react-iconly, MIT); íconos de pausa, anterior, siguiente, aleatorio, repetir, cola, nota y cerrar son propios.
- **Tipografías**: Figtree y Bricolage Grotesque (OFL).
- **Fuentes de letras**: LRCLIB y lyrics.ovh.

---

Hecho con pasión para que disfrutes tu música sin distracciones. ¡Que la disfrutes, hermano! 🎶
