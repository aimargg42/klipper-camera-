#!/bin/bash
# Instala todo lo necesario en el host de Klipper (p.ej. Raspberry Pi)
# para recibir la camara del movil por USB mediante 'adb forward'.
set -e

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"

echo "==> Instalando adb (android-tools-adb)..."
sudo apt-get update
sudo apt-get install -y android-tools-adb

echo "==> Instalando servicio systemd..."
sudo cp "$SCRIPT_DIR/usb-camera-forward.service" /etc/systemd/system/
sudo systemctl daemon-reload
sudo systemctl enable usb-camera-forward.service
sudo systemctl restart usb-camera-forward.service

echo
echo "==================================================================="
echo " Listo."
echo "  1. Conecta el movil al host por cable USB."
echo "  2. En el movil, activa 'Opciones de desarrollador' > 'Depuracion"
echo "     USB', y acepta el aviso de 'Permitir depuracion USB' marcando"
echo "     'usar siempre desde este equipo'."
echo "  3. Comprueba la conexion con: adb devices"
echo "     (debe aparecer el dispositivo como 'device', no 'unauthorized')"
echo "  4. Abre la app USBCam Klipper en el movil y pulsa 'Iniciar camara'."
echo "  5. Añade el bloque de host-scripts/nginx-webcam-proxy.conf a tu"
echo "     configuracion de nginx (ver README.md) y recarga nginx."
echo "  6. En Fluidd: Settings > Camera > Add Camera, tipo 'MJPEG-Stream':"
echo "       Stream URL:   /webcam-usb/video"
echo "       Snapshot URL: /webcam-usb/shot.jpg"
echo "==================================================================="
