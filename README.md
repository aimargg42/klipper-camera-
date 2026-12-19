# USBCam Klipper

App Android + scripts de host para usar un móvil viejo como cámara de la
impresora 3D, **conectado solo por cable USB** (sin WiFi), integrado con
Klipper / Fluidd / Mainsail.

## Cómo funciona (resumen técnico)

Los móviles normales (sin root ni kernel modificado) no pueden actuar como
una cámara UVC "de verdad" a nivel de hardware cuando se conectan por USB,
así que esta solución usa el mismo transporte que ya usan apps como
DroidCam: el cable USB se usa como **túnel de datos vía ADB**
(`adb forward`), y por ese túnel viaja un stream MJPEG. El tráfico nunca
pasa por la red WiFi.

Piezas del proyecto:

1. **`android-app/`** — App Android (Kotlin + CameraX) que:
   - Captura la cámara trasera del móvil.
   - La codifica a JPEG en tiempo real.
   - Sirve un stream MJPEG en `http://127.0.0.1:8080/video` y una captura
     fija en `http://127.0.0.1:8080/shot.jpg`.
   - El servidor solo escucha en `127.0.0.1` (localhost del propio móvil),
     así que es inalcanzable por WiFi/LAN por diseño.

2. **`host-scripts/`** — Para el host donde corre Klipper (Raspberry Pi, etc.):
   - Instala `adb`.
   - Un servicio `systemd` que mantiene permanentemente activo
     `adb forward tcp:8080 tcp:8080`, de modo que `127.0.0.1:8080` **en el
     host** apunta al servidor que corre dentro del móvil, a través del
     cable.
   - Un fragmento de configuración de `nginx` para que Fluidd/Mainsail
     (que se ve desde el navegador, en otro PC o móvil) pueda cargar ese
     stream sin problemas de "localhost" cruzado.

## 1. Compilar e instalar la app en el móvil

1. Instala [Android Studio](https://developer.android.com/studio) en tu PC.
2. Abre la carpeta `android-app/` como proyecto (Android Studio generará
   automáticamente el Gradle Wrapper si falta).
3. Conecta el móvil, activa la depuración USB (ver paso 2) y pulsa
   "Run" para instalar la app, **o** genera un APK con
   `Build > Build Bundle(s) / APK(s) > Build APK(s)` y pásalo al móvil.

## 2. Activar la depuración USB en el móvil

1. Ajustes > Información del teléfono > pulsa 7 veces sobre "Número de
   compilación" hasta que se active "Opciones de desarrollador".
2. Ajustes > Opciones de desarrollador > activa **Depuración USB**.
3. Conecta el móvil al host de Klipper con el cable USB.
4. Acepta el aviso en pantalla "¿Permitir depuración USB?" marcando
   "Permitir siempre desde este equipo".

## 3. Instalar los scripts en el host de Klipper

Copia la carpeta `host-scripts/` al host (Raspberry Pi) y ejecuta:

```bash
cd host-scripts
chmod +x install.sh
./install.sh
```

Esto instala `adb` y un servicio que reenvía el puerto automáticamente
cada vez que el móvil está conectado (y se recupera solo si lo
desconectas y vuelves a conectar).

Comprueba que el móvil se ve autorizado:

```bash
adb devices
# deberia listar algo como:
# 1234567890ABCDEF   device
```

Si pone `unauthorized`, revisa el aviso en pantalla del móvil (paso 2.4).

## 4. Configurar nginx para que Fluidd pueda ver el stream

Abre tu configuración de nginx de Fluidd o Mainsail, por ejemplo:

```bash
sudo nano /etc/nginx/sites-available/fluidd
```

Pega dentro del bloque `server { ... }` el contenido de
`host-scripts/nginx-webcam-proxy.conf`, guarda, y recarga:

```bash
sudo nginx -t
sudo systemctl reload nginx
```

> Esto es necesario porque la interfaz de Fluidd la carga tu navegador,
> que puede estar en otro PC/móvil distinto a la Raspberry Pi: si el
> navegador intentase ir directo a `127.0.0.1:8080`, apuntaría a sí mismo,
> no a la Raspberry Pi. El proxy de nginx soluciona esto reexponiendo el
> stream en una ruta normal del propio Fluidd.

## 5. Añadir la cámara en Fluidd

1. Abre Fluidd en el navegador.
2. Ve a **Settings (⚙) > Camera > Add Camera**.
3. Tipo de cámara: **MJPEG-Stream** (o "Custom" si no aparece ese nombre).
4. Rellena:
   - **Stream URL:** `/webcam-usb/video`
   - **Snapshot URL:** `/webcam-usb/shot.jpg`
5. Guarda. Deberías ver la imagen en vivo.

## 6. Uso diario

1. Deja el móvil enchufado al cargador y conectado por USB al host.
2. Abre la app USBCam Klipper y pulsa **"Iniciar cámara"**.
3. El servicio systemd del host reenvía el puerto automáticamente; no hace
   falta tocar nada más. Si reinicias el host, el servicio arranca solo.

## Notas y límites

- **FPS/calidad**: por defecto ~15 fps y calidad JPEG 70. Puedes ajustar
  `JPEG_QUALITY` y el `Thread.sleep(66)` en `MjpegServer.kt` si el enlace
  USB va sobrado o justo.
- **Rotación**: el código no corrige la rotación de la imagen; monta el
  móvil en horizontal (landscape) para evitar vídeo girado, o añade la
  corrección de rotación en `imageProxyToJpeg` si lo necesitas.
- **Pantalla apagada**: puedes apagar la pantalla del móvil; la app sigue
  funcionando como servicio en primer plano. En algunos fabricantes
  (Xiaomi, Huawei...) hay que desactivar la "optimización de batería" para
  esa app para que Android no la mate en segundo plano.
- **No es una cámara UVC real**: a efectos de Linux, el host no ve un
  `/dev/videoX`; es un stream HTTP accesible vía el túnel USB. Para todos
  los efectos prácticos con Fluidd/Klipper funciona igual.
- **Seguridad**: el servidor del móvil solo escucha en `127.0.0.1`, así
  que ni con el móvil en una red WiFi se puede acceder desde fuera; solo
  es alcanzable reenviando el puerto por el cable con `adb`.
