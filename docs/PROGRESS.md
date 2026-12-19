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

## Phase 1: Datenmodell (gebaut, DAO-Tests geschrieben, aber noch nicht ausgeführt)
Erledigt:
- `:core`: Equipment, MuscleRole, ExerciseCategory, Mechanic, ForceType, ProgramGoal, ProgramSource, ProgressionRule, VolumeWeights.
- Room-DB v1 mit 14 Tabellen, Schema exportiert nach `app/schemas`.
- Entities: Exercise + ExerciseMuscle, GymProfile + MachineStack, Program + Focus + Week + Day + PlannedExercise + PlannedSet, WorkoutSession + SessionExercise + LoggedSet + CardioLog.
- DAOs mit Flows, Relationen, Plan-Duplizieren, Archivieren, exklusiv aktiver Plan, Satz-Historie, Wochenvolumen je Muskel (primär 1.0, sekundär 0.5).
- Hilt-`DatabaseModule`.
- Tests: `ConvertersTest`, `DatabaseTest` (11 Fälle, Robolectric).

Entscheidungen:
- Muskeln als Enum statt Tabelle (fest, übersetzbar, typsicher). Zuordnung über `exercise_muscle` mit Rolle.
- `SessionExercise` als Zwischenebene: nötig für Übungstausch (`replacedExerciseId`) und Notizen je Übung.
- Drop-Sets über `parentSetId` (Cascade). Teilwiederholungen in `partialReps`.
- Übungen mit Plan- oder Logbezug sind gegen Löschen geschützt (RESTRICT), stattdessen archivieren.

Offen:
- Robolectric-Tests brauchen den Host `gcp.mirrors.maven.org` (Maven Central leitet große Artefakte dorthin um).

Nächster Schritt: Phase 2 (Übungsdatenbank, Import). Empfohlenes Modell: Sonnet 5.5.
