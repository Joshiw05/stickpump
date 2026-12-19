# Fortschritt

## Phase 0: Setup (gebaut, Tests grün, Debug-APK)
Erledigt:
- Multi-Modul-Projekt `:app` (Compose, Hilt, Navigation) und `:core` (Kotlin JVM).
- Version Catalog `gradle/libs.versions.toml` (AGP 8.7.3, Kotlin 2.0.21, Compose BOM 2024.12.01, Hilt 2.52).
- Theme (Material 3, Dynamic Color) und Bottom-Navigation mit fünf Platzhalter-Screens.
- `:core`: `Muscle`, `BodyRegion`, `SetType`, `RepType`, `Rir` (0 bis 6+), `WeightUnit` samt Unit-Tests.
- Referenz-Repos geklont, Lizenzstatus in `docs/DATA_SOURCES.md`.

Offen / Hinweise:
- Build in der Sandbox funktioniert (SDK per scripts/setup_android_sdk.sh, JDK 21, kein JDK-17-Toolchain). Hosts sind freigegeben.
- Gradle-Wrapper fehlt: in Android Studio öffnen, Gradle-Sync ausführen, ggf. `gradle wrapper`.
- Launcher-Icon fehlt noch (Android-Standardicon).
- Versionen im Catalog nicht gegen das Netz geprüft, bei Bedarf in Android Studio aktualisieren.

Nächster Schritt: Phase 1 (Datenmodell, Room). Empfohlenes Modell: Opus 5.5.
