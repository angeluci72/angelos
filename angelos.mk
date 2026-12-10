#
# AngelOS: configuración común
# Se hereda desde device/google/stallion/lineage_stallion.mk
#

# Animación de arranque propia (720x1616 a pantalla completa, 24 fps, sin sonido).
# BoardConfigSoong.mk de LineageOS la copia en lugar de generar la suya.
TARGET_BOOTANIMATION := vendor/angelos/bootanimation/bootanimation.zip

# Apps de AngelOS
PRODUCT_PACKAGES += \
    AngelOSLauncher \
    AngelOSSettingsGate \
    AngelOSUpdater \
    TelephonyProviderOverlayAngelOS \
    AngelOSSOS \
    default-permissions-angelos.xml

# Quitar las apps que AngelOS no necesita (lista en RemovePackages/Android.mk)
PRODUCT_PACKAGES += \
    AngelOSRemovePackages

# Español como idioma por defecto: sin asistente inicial, nadie lo elige al estrenar.
# ro.product.locale sale del primer elemento de PRODUCT_LOCALES.
PRODUCT_LOCALES := es_ES $(filter-out es_ES,$(PRODUCT_LOCALES))

# Navegación por gestos de serie (la necesita el gesto de SOS; antes la ponía el asistente).
PRODUCT_COPY_FILES += \
    vendor/angelos/overlay-config/config.xml:$(TARGET_COPY_OUT_PRODUCT)/overlay/config/config.xml

# Datos móviles encendidos de serie: parche vendor/angelos/patches/vendor_lineage/0001 (LineageOS pone
# ro.com.android.mobiledata=false y la partición product no admite la propiedad repetida).

# Configuración de serie de microG (se instala aparte con vendor/angelos/tools/preparar-movil.sh).
PRODUCT_COPY_FILES += \
    vendor/angelos/microg/settings.xml:$(TARGET_COPY_OUT_SYSTEM)/etc/com.google.android.gms/settings.xml
# microG (app normal) solo busca sus valores por defecto en /system/etc: hay que permitir que este
# producto ponga un archivo en system (artifact_path_requirements.mk de generic_system.mk).
PRODUCT_ARTIFACT_PATH_REQUIREMENT_ALLOWED_LIST += \
    system/etc/com.google.android.gms/settings.xml
