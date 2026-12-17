#!/bin/sh
# Lance les tests sur émulateur (app/src/androidTest) sur l'émulateur dédié, jamais sur un téléphone :
# connectedDebugAndroidTest désinstalle l'application testée à la fin, ce qui effacerait ses données.
# Les tests visent l'identifiant com.mangareminder.debug, distinct de la version release du téléphone.
#
# Usage : scripts/ui-tests.sh [options Gradle]
# Variables : MR_AVD (nom de l'émulateur, manga_reminder_test par défaut), ANDROID_HOME ou sdk.dir de
# local.properties pour trouver le SDK. Voir le README pour créer l'émulateur.
set -eu
cd "$(dirname "$0")/.."

AVD="${MR_AVD:-manga_reminder_test}"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [ -z "$SDK" ] && [ -f local.properties ]; then
    SDK=$(sed -n 's/^sdk\.dir=//p' local.properties | tr -d '\r' | sed 's/\\//g')
fi
if [ -z "$SDK" ] || [ ! -d "$SDK" ]; then
    echo "SDK Android introuvable : définir ANDROID_HOME ou sdk.dir dans local.properties." >&2
    exit 1
fi

# adb.exe et emulator.exe sous Windows, sans extension ailleurs.
tool() {
    if [ -e "$1.exe" ]; then echo "$1.exe"; else echo "$1"; fi
}
ADB=$(tool "$SDK/platform-tools/adb")
EMULATOR=$(tool "$SDK/emulator/emulator")

# Premier émulateur démarré (jamais un appareil réel : leur nom ne commence pas par « emulator- »).
running_emulator() {
    "$ADB" devices | tr -d '\r' | awk '$1 ~ /^emulator-[0-9]+$/ && $2 == "device" { print $1; exit }'
}

SERIAL=$(running_emulator)
STARTED=""
if [ -z "$SERIAL" ]; then
    if ! "$EMULATOR" -list-avds | tr -d '\r' | grep -qx "$AVD"; then
        echo "Émulateur « $AVD » introuvable : voir « Tests sur émulateur » dans le README." >&2
        exit 1
    fi
    echo "Démarrage de l'émulateur $AVD..."
    "$EMULATOR" -avd "$AVD" -no-window -no-audio -no-snapshot -no-boot-anim -gpu swiftshader_indirect \
        >/dev/null 2>&1 &
    STARTED=$!
    waited=0
    while [ "$waited" -lt 300 ]; do
        SERIAL=$(running_emulator)
        if [ -n "$SERIAL" ] && [ "$("$ADB" -s "$SERIAL" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ]; then
            break
        fi
        SERIAL=""
        sleep 3
        waited=$((waited + 3))
    done
    if [ -z "$SERIAL" ]; then
        echo "L'émulateur n'a pas démarré en 5 minutes." >&2
        kill "$STARTED" 2>/dev/null || true
        exit 1
    fi
fi

# On n'arrête que l'émulateur démarré ici.
stop_emulator() {
    if [ -n "$STARTED" ]; then
        "$ADB" -s "$SERIAL" emu kill >/dev/null 2>&1 || true
    fi
}
trap stop_emulator EXIT

echo "Tests sur $SERIAL"
ANDROID_SERIAL="$SERIAL" ./gradlew --console=plain connectedDebugAndroidTest "$@"
