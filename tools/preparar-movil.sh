#!/bin/bash
# AngelOS: deja listo un móvil recién instalado, conectado por USB con la depuración activada.
#
#   - Instala microG (servicios y compañero) y WhatsApp, con todos sus permisos concedidos.
#   - Quita a microG la optimización de batería y le permite mostrarse sobre otras apps.
#   - Reinicia el móvil: la ubicación por red de microG solo se activa al arrancar.
#
# La configuración de microG (registro, notificaciones push, ubicación con Positon) ya viene en la
# ROM: /system/etc/com.google.android.gms/settings.xml (vendor/angelos/microg/settings.xml).
#
# Uso: bash vendor/angelos/tools/preparar-movil.sh [carpeta con los APK]
#      Por defecto, ~/android/angelos (subcarpetas microg/ y whatsapp/).
#
# Antes de instalar comprueba las firmas: microG con la clave oficial que acepta LineageOS y
# WhatsApp con su certificado original. Si no coinciden, no instala nada.
set -euo pipefail

APKS="${1:-$HOME/android/angelos}"
TOP="$(cd "$(dirname "$0")/../../.." && pwd)"
APKSIGNER="$TOP/out/host/linux-x86/bin/apksigner"
export PATH="$TOP/prebuilts/jdk/jdk21/linux-x86/bin:$PATH"

MICROG_SHA256="9bd06727e62796c0130eb6dab39b73157451582cbd138e86c468acc395d14165"
WHATSAPP_ORIG_SHA1="38a0f7d505fe18fec64fbf343ecaaaf310dbd799"

fallo() { echo "ERROR: $*" >&2; exit 1; }

ultimo() { ls -1 $1 2>/dev/null | sort | tail -1; }
GMS="$(ultimo "$APKS/microg/com.google.android.gms-*.apk")"
VENDING="$(ultimo "$APKS/microg/com.android.vending-*.apk")"
WHATSAPP="$APKS/whatsapp/WhatsApp.apk"
for f in "$GMS" "$VENDING" "$WHATSAPP"; do
    [ -n "$f" ] && [ -f "$f" ] || fallo "falta un APK en $APKS (microg/ o whatsapp/)"
done
[ -x "$APKSIGNER" ] || fallo "no encuentro apksigner en $APKSIGNER (hace falta el árbol compilado)"

echo "== Comprobando firmas"
for f in "$GMS" "$VENDING"; do
    "$APKSIGNER" verify --print-certs "$f" | grep -q "certificate SHA-256 digest: $MICROG_SHA256" \
        || fallo "$(basename "$f") no tiene la firma oficial de microG"
done
"$APKSIGNER" lineage --in "$WHATSAPP" --print-certs 2>/dev/null \
    | grep -q "certificate SHA-1 digest: $WHATSAPP_ORIG_SHA1" \
    || "$APKSIGNER" verify --print-certs "$WHATSAPP" | grep -q "SHA-1 digest: $WHATSAPP_ORIG_SHA1" \
    || fallo "WhatsApp.apk no tiene la firma de WhatsApp"
echo "   firmas correctas"

echo "== Esperando al móvil (acepta el aviso de depuración USB si aparece)"
adb wait-for-device
adb shell pm path app.angeluci.launcher >/dev/null 2>&1 || fallo "el móvil no tiene AngelOS"

echo "== Instalando (puede tardar un par de minutos)"
for f in "$GMS" "$VENDING" "$WHATSAPP"; do
    echo "   $(basename "$f"): $(adb install -r -g "$f" | tail -1)"
done

echo "== Ajustes de microG"
adb shell appops set com.google.android.gms SYSTEM_ALERT_WINDOW allow
adb shell dumpsys deviceidle whitelist +com.google.android.gms >/dev/null
# DeviceIdleController guarda la lista en /data/system/deviceidle.xml 5 s después
# (MSG_WRITE_CONFIG): si se reinicia antes, se pierde (pasó el 2026-12-07).
sleep 10
echo "   sin optimización de batería y con permiso de superposición"

echo "== Reiniciando para activar la ubicación por red"
adb reboot
adb wait-for-device
until [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ]; do sleep 3; done
sleep 20
if adb shell dumpsys location | grep -q "network provider:"; then
    echo "   ubicación por red activa"
else
    echo "   AVISO: no aparece la ubicación por red; revisar microG" >&2
fi

echo
echo "Listo. Falta dar de alta WhatsApp con el número de la persona y poner los contactos de SOS"
echo "(pulsación larga en la hora > PIN > Contactos de SOS)."
