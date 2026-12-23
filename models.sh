#!/bin/sh
set -e
cd "$(dirname "$0")"
mkdir -p app/src/main/assets
cd app/src/main/assets
get() {
    [ -f "$1/uuid" ] && return
    curl -fLO "https://alphacephei.com/vosk/models/$2.zip"
    unzip -q "$2.zip"
    rm -rf "$1"
    mv "$2" "$1"
    rm "$2.zip"
    echo "$2" > "$1/uuid"
}
get model-en vosk-model-small-en-us-0.15
get model-es vosk-model-small-es-0.42
