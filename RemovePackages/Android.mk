#
# AngelOS: apps de LineageOS que no se instalan.
# Este módulo "sustituye" (LOCAL_OVERRIDES_PACKAGES) a las apps de la lista, así que
# ninguna de ellas acaba en la ROM. Él mismo no instala nada.
# LineageSetupWizard (2026-12-05): AngelOS arranca sin asistente; el launcher marca el teléfono
# como configurado (LauncherActivity.markProvisioned).
# Se mantienen a propósito (decisión de Angel, 2026-11-05): Mensajes (messaging),
# Reloj (DeskClock), Galería (Glimpse), Calculadora (ExactCalculator) y Calendario (Etar).
#
LOCAL_PATH := $(call my-dir)

include $(CLEAR_VARS)
LOCAL_MODULE := AngelOSRemovePackages
LOCAL_MODULE_CLASS := APPS
LOCAL_MODULE_TAGS := optional
LOCAL_OVERRIDES_PACKAGES := \
    Jelly \
    BookmarkProvider \
    PartnerBookmarksProvider \
    Recorder \
    Twelve \
    Camelot \
    Seedvault \
    Profiles \
    AudioFX \
    ThemePicker \
    Backgrounds \
    LiveWallpapersPicker \
    BasicDreams \
    PhotoTable \
    AvatarPicker \
    EasterEgg \
    BuiltInPrintService \
    PrintRecommendationService \
    Tag \
    DeviceAsWebcam \
    QuickAccessWallet \
    Updater \
    NowPlayingPrebuilt \
    HotwordEnrollmentOKGoogleFUSIONPro \
    HotwordEnrollmentXGoogleFUSIONPro \
    ApertureLensLauncher \
    LineageSetupWizard
LOCAL_UNINSTALLABLE_MODULE := true
LOCAL_CERTIFICATE := PRESIGNED
LOCAL_SRC_FILES := /dev/null
include $(BUILD_PREBUILT)
