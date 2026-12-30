# Kalevalan Gladiaattorit (Gladiators of Kalevala)

Native Android **3D WeGo Tactical Arena RPG** set in an epic Kalevala mythological fantasy world.

- **Docs:** See `docs/GDD.md` (Game Design Document) and `docs/ARCHITECTURE.md` (Technical Architecture & Roadmap).
- **Package:** `com.kalevalagladiators`
- **Stack:** Kotlin · Jetpack Compose (Portrait HUD) · Google Filament 3D · Pure Kotlin `:core` WeGo engine

---

## Quick Start

### Open in Android Studio
1. Open `/home/mollis/Projects/areena` in **Android Studio**.
2. Wait for Gradle Sync (uses Gradle 9.6.0 / AGP 9.5.1 / Kotlin 2.4.21).
3. Select an Android Emulator or your **Samsung Galaxy S25** (USB Debugging enabled) and click **Run (`app`)**.

### Build & Test from Terminal
```bash
# Run pure Kotlin :core engine unit tests
JAVA_HOME=/opt/android-studio/jbr ./gradlew :core:test

# Build debug APK
JAVA_HOME=/opt/android-studio/jbr ./gradlew :app:assembleDebug

# Install directly to USB-connected Samsung Galaxy S25
~/Android/Sdk/platform-tools/adb install -r app/build/outputs/apk/debug/app-debug.apk
```

---

## Easy Tuning & Editing
- **Core balance & combat rules:** `core/src/main/kotlin/com/kalevalagladiators/core/config/GameConfig.kt`
- **6 Races, 12 Classes, Abilities, Runolaulu & 3 Arenas:** `core/src/main/kotlin/com/kalevalagladiators/core/model/ContentModels.kt`
- **English text / future language packs:** `app/src/main/assets/lang/en.json` and `core/src/main/kotlin/com/kalevalagladiators/core/i18n/TextCatalog.kt`
