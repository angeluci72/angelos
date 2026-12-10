# AngelOS

*[English](README.md) · Español*

AngelOS es un sistema para teléfonos táctiles pensado para personas mayores: lo más sencillo posible.

- Pantalla de inicio con botones grandes: Llamar, Contactos, WhatsApp, Cámara y unas pocas apps más.
- Disco de marcar con las cifras en círculo, como los teléfonos de antes. Llama directamente al 112.
- **Botón de SOS** (pulsación larga en pantalla o deslizamiento largo desde el borde, también con el
  teléfono bloqueado): manda un SMS a 5 contactos al momento y, en cuanto la tiene, su ubicación.
- Sin navegador, para evitar trampas en enlaces.
- Ajustes protegidos con el PIN de un familiar.
- WhatsApp se actualiza solo, sin tienda de aplicaciones.
- Sin cuenta de Google: las notificaciones y la ubicación por wifi van con [microG](https://microg.org).

AngelOS se construye sobre [LineageOS](https://lineageos.org) 24.0 (Android 17). Este repositorio contiene
solo lo propio de AngelOS. El dispositivo de pruebas es el Google Pixel 10a (`stallion`).

> **Aviso.** El SOS es una ayuda, no un servicio de emergencias. No sustituye a una llamada al 112 y puede
> fallar sin cobertura, sin saldo o sin ubicación. AngelOS se ofrece "TAL CUAL", sin garantías
> (ver [LICENSE](LICENSE)).

## Contenido

| Carpeta | Qué es |
|---|---|
| `angelos.mk` | Configuración del producto: qué apps, permisos y ajustes lleva la ROM |
| `apps/Launcher` | Pantalla de inicio, disco de marcar, PIN del familiar y sonido de arranque |
| `apps/SettingsGate` | Pide el PIN antes de abrir cualquier pantalla de Ajustes |
| `apps/Updater` | Actualiza WhatsApp desde whatsapp.com (con wifi, cargando y en reposo) |
| `apps/SOS` | App de SOS ya firmada (`SOS.apk`) |
| `sos-app` | Código fuente de la app de SOS (proyecto de Android Studio) |
| `RemovePackages` | Apps de LineageOS que no se instalan (navegador, música, etc.) |
| `permissions` | Permisos concedidos de serie |
| `overlay`, `overlay-config` | APN desde la ROM y navegación por gestos de serie |
| `microg` | Configuración por defecto de microG |
| `patches` | Cambios sobre LineageOS (gesto de SOS, sin bienvenida de Trust, datos móviles) |
| `bootanimation` | Animación de arranque (en Git LFS) |
| `tools/preparar-movil.sh` | Deja listo un teléfono recién instalado |

## Qué NO incluye

- **Archivos propietarios del fabricante** (controladores, firmware). En los Pixel se extraen de la imagen
  de fábrica de Google con `extract-files.py` del árbol del dispositivo de LineageOS. No se pueden
  redistribuir.
- **Claves de firma.** Cada uno genera las suyas (`lineage/scripts/lineage-priv-template`).
- **WhatsApp y microG.** Se descargan de sus webs oficiales:
  [whatsapp.com/download/android](https://www.whatsapp.com/download/android) y
  [github.com/microg/GmsCore/releases](https://github.com/microg/GmsCore/releases).

## Cómo se compila

1. Descargar y preparar LineageOS 24.0 para el dispositivo según la guía de LineageOS.
2. Clonar este repositorio en `vendor/angelos` y, en el makefile del dispositivo
   (p. ej. `device/google/stallion/lineage_stallion.mk`), añadir:

   ```make
   $(call inherit-product, vendor/angelos/angelos.mk)
   ```

3. Aplicar los parches (y repetirlo tras cada `repo sync`):

   ```bash
   bash vendor/angelos/patches/aplicar.sh
   ```

4. Compilar como cualquier LineageOS:

   ```bash
   source build/envsetup.sh
   breakfast stallion
   m bacon
   ```

## Cómo se prepara un teléfono

1. Instalar la ROM (borrando datos en un teléfono nuevo).
2. Con la depuración USB activada y los APK de microG y WhatsApp descargados:

   ```bash
   bash vendor/angelos/tools/preparar-movil.sh [carpeta con microg/ y whatsapp/]
   ```

   Comprueba las firmas, instala microG y WhatsApp con sus permisos y reinicia.
3. Conectar el wifi, dar de alta WhatsApp y poner los contactos de SOS (pulsación larga en la hora > PIN).

## Requisitos de la compilación de LineageOS

- microG necesita una compilación `userdebug`: LineageOS 24 solo le permite hacerse pasar por los servicios
  de Google en compilaciones depurables.

## Licencia

AngelOS se publica bajo la [Licencia Apache 2.0](LICENSE). Los nombres y marcas de terceros (Android,
LineageOS, WhatsApp, Google, Pixel) pertenecen a sus dueños y se mencionan solo para describir
compatibilidades.
