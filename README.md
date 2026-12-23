# VoiceLauncher

(this was made for my little brother, but i wanted to share it online so more people can download it!)

Do you have a kid and do you want to give him a basic tablet to do little stuff but they don't know how to use it? Well, VoiceLauncher is a good option for you, you can costumize what voice commands trigger apps and more!

Android launcher for kids: one big microphone button that opens apps by voice.

- Voice commands for apps, folders and recorded tap macros
- Offline speech recognition in English and Spanish
- Apps not opened by voice are closed
- Settings behind a PIN
- Automatic updates

Requires Android 9 or later. Download the APK from [Releases](https://github.com/OrangeDevvv/voicelauncher/releases/latest).

## Setup

1. Install and open the app, pick a language and create a PIN.
2. In Settings, turn on everything under Tablet setup.
3. Add voice commands.

If Android blocks accessibility: App info, three dots menu, Allow restricted settings.

## Build

```
sh models.sh
gradle assembleRelease
```

Speech recognition by [Vosk](https://alphacephei.com/vosk/).
