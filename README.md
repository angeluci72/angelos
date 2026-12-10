# AngelOS

*English · [Español](README.es.md)*

AngelOS is a touchscreen phone system designed for older people: as simple as it can possibly be.

- A home screen with big buttons: Call, Contacts, WhatsApp, Camera and a few other apps.
- A dial with the digits in a circle, like the telephones of the past. It calls 112 directly.
- **SOS button** (long press on screen, or a long swipe from the screen edge, even when the phone is
  locked): it sends an SMS to 5 contacts right away and, as soon as it has it, their location.
- No web browser, to avoid scams hidden in links.
- Settings protected by a family member's PIN.
- WhatsApp updates itself, without an app store.
- No Google account: notifications and Wi-Fi location work through [microG](https://microg.org).

AngelOS is built on top of [LineageOS](https://lineageos.org) 24.0 (Android 17). This repository contains
only what is specific to AngelOS. The test device is the Google Pixel 10a (`stallion`).

> **Notice.** SOS is an aid, not an emergency service. It does not replace a call to 112 (or your local
> emergency number) and it may fail without signal, credit or location. AngelOS is provided "AS IS",
> without warranties (see [LICENSE](LICENSE)).

## Contents

| Folder | What it is |
|---|---|
| `angelos.mk` | Product configuration: which apps, permissions and settings the ROM includes |
| `apps/Launcher` | Home screen, dial, family PIN and boot sound |
| `apps/SettingsGate` | Asks for the PIN before opening any Settings screen |
| `apps/Updater` | Updates WhatsApp from whatsapp.com (on Wi-Fi, while charging and idle) |
| `apps/SOS` | SOS app, already signed (`SOS.apk`) |
| `sos-app` | Source code of the SOS app (Android Studio project) |
| `RemovePackages` | LineageOS apps that are not installed (browser, music, etc.) |
| `permissions` | Permissions granted by default |
| `overlay`, `overlay-config` | APNs from the ROM and gesture navigation by default |
| `microg` | Default configuration for microG |
| `patches` | Changes to LineageOS (SOS gesture, no Trust welcome, mobile data on) |
| `bootanimation` | Boot animation (in Git LFS) |
| `tools/preparar-movil.sh` | Gets a freshly installed phone ready |

The user interface and the code comments are in Spanish.

## What it does NOT include

- **Manufacturer proprietary files** (drivers, firmware). On Pixel phones they are extracted from Google's
  factory image with `extract-files.py` from the LineageOS device tree. They cannot be redistributed.
- **Signing keys.** Everyone generates their own (`lineage/scripts/lineage-priv-template`).
- **WhatsApp and microG.** They are downloaded from their official websites:
  [whatsapp.com/download/android](https://www.whatsapp.com/download/android) and
  [github.com/microg/GmsCore/releases](https://github.com/microg/GmsCore/releases).

## How to build

1. Download and set up LineageOS 24.0 for the device following the LineageOS guide.
2. Clone this repository into `vendor/angelos` and add this line to the device makefile
   (e.g. `device/google/stallion/lineage_stallion.mk`):

   ```make
   $(call inherit-product, vendor/angelos/angelos.mk)
   ```

3. Apply the patches (and repeat after every `repo sync`):

   ```bash
   bash vendor/angelos/patches/aplicar.sh
   ```

4. Build it like any LineageOS:

   ```bash
   source build/envsetup.sh
   breakfast stallion
   m bacon
   ```

## How to set up a phone

1. Install the ROM (wiping data on a new phone).
2. With USB debugging enabled and the microG and WhatsApp APKs downloaded:

   ```bash
   bash vendor/angelos/tools/preparar-movil.sh [folder with microg/ and whatsapp/]
   ```

   It checks the signatures, installs microG and WhatsApp with their permissions and reboots.
3. Connect to Wi-Fi, register WhatsApp and add the SOS contacts (long press on the clock > PIN).

## LineageOS build requirements

- microG needs a `userdebug` build: LineageOS 24 only lets it stand in for Google services on debuggable
  builds.

## License

AngelOS is released under the [Apache License 2.0](LICENSE). Third-party names and trademarks (Android,
LineageOS, WhatsApp, Google, Pixel) belong to their owners and are mentioned only to describe compatibility.
