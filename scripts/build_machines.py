#!/usr/bin/env python3
"""Erzeugt app/src/main/assets/machines.json (Gerätekatalog Hoist, Hammer Strength, Gym80).

Gerätenamen/-nummern sind Tatsachen aus den öffentlichen Herstellerkatalogen (Stand Dez. 2026, siehe docs/DATA_SOURCES.md).
Beschreibungstexte sind eigene deutsche Texte. Bilder (Animationsframes) stammen aus free-exercise-db (Unlicense):
je Bewegungsmuster wird das ähnlichste generische Gerät/Übung referenziert.
"""
import json, pathlib, sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
EX = json.loads((ROOT / "app/src/main/assets/exercises.json").read_text())
IMG = {e["id"]: e["images"] for e in EX}

# Bewegungsmuster: ref (free-exercise-db-ID für Frames), Muskeln (Enum-Namen), Mechanik, Kraftrichtung, Ausführung.
P = {
 "chest_press": ("Leverage_Chest_Press", ["CHEST"], ["FRONT_DELTS", "TRICEPS"], "COMPOUND", "PUSH",
   ["Stell den Sitz so ein, dass die Griffe auf Brusthöhe liegen.", "Schulterblätter zusammenziehen, Rücken fest an die Lehne.", "Griffe kontrolliert nach vorn drücken, ohne die Ellbogen ganz zu sperren.", "Langsam zurückführen, bis du eine Dehnung in der Brust spürst."]),
 "incline_press": ("Leverage_Incline_Chest_Press", ["CHEST"], ["FRONT_DELTS", "TRICEPS"], "COMPOUND", "PUSH",
   ["Sitz so einstellen, dass die Griffe auf Höhe der oberen Brust starten.", "Schulterblätter an die Lehne ziehen.", "Schräg nach oben drücken, Ellbogen nicht sperren.", "Kontrolliert zurück bis zur Dehnung."]),
 "decline_press": ("Leverage_Decline_Chest_Press", ["CHEST"], ["TRICEPS", "FRONT_DELTS"], "COMPOUND", "PUSH",
   ["Sitz so einstellen, dass die Griffe auf Höhe der unteren Brust starten.", "Rücken fest anlegen, Brustkorb heben.", "Schräg nach unten/vorn drücken.", "Langsam zurück, Spannung halten."]),
 "fly": ("Butterfly", ["CHEST"], ["FRONT_DELTS"], "ISOLATION", "PUSH",
   ["Sitzhöhe so wählen, dass Ellbogen/Unterarme etwa auf Schulterhöhe liegen.", "Brust raus, Schulterblätter an die Lehne.", "Arme in einem Bogen vor der Brust zusammenführen.", "Langsam öffnen, Dehnung in der Brust, nicht über die Schulterlinie hinaus."]),
 "fly_straight": ("Butterfly", ["CHEST"], ["FRONT_DELTS"], "ISOLATION", "PUSH",
   ["Sitzhöhe so wählen, dass die Griffe auf Schulterhöhe liegen.", "Griffe mit fast gestreckten Armen fassen, Ellbogen leicht gebeugt und fixiert.", "Arme in einem weiten Bogen vor der Brust zusammenführen.", "Langsam öffnen bis zur Dehnung in der Brust, Ellbogenwinkel bleibt gleich."]),
 "chest_lever_seated": ("Cable_Crossover", ["CHEST"], ["FRONT_DELTS"], "ISOLATION", "PUSH",
   ["Mit dem Rücken zur Lehne auf den Sitz setzen, Füße fest am Boden.", "Beide Griffe auf Schulterhöhe fassen, Ellbogen leicht gebeugt.", "Beide Griffe gleichzeitig in einem Bogen vor der Brust zusammenführen, Brust anspannen.", "Langsam zurück bis zur Dehnung."]),
 "shoulder_press": ("Leverage_Shoulder_Press", ["FRONT_DELTS"], ["SIDE_DELTS", "TRICEPS"], "COMPOUND", "PUSH",
   ["Sitz so einstellen, dass die Griffe auf Kinn-/Schulterhöhe starten.", "Rücken anlegen, Rumpf anspannen.", "Griffe nach oben drücken, Ellbogen nicht ganz sperren.", "Kontrolliert bis auf Schulterhöhe absenken."]),
 "lateral_raise": ("Cable_Seated_Lateral_Raise", ["SIDE_DELTS"], [], "ISOLATION", "PUSH",
   ["Sitz so einstellen, dass die Drehachse auf Schulterhöhe liegt.", "Unterarme/Ellbogen an die Pads legen.", "Arme seitlich bis etwa Schulterhöhe anheben.", "Langsam absenken, ohne Schwung."]),
 "rear_delt": ("Reverse_Machine_Flyes", ["REAR_DELTS"], ["UPPER_BACK"], "ISOLATION", "PULL",
   ["Brust gegen das Pad, Griffe auf Schulterhöhe.", "Arme in einem weiten Bogen nach hinten führen.", "Schulterblätter am Ende kurz zusammenziehen.", "Kontrolliert zurück."]),
 "row_seated": ("Seated_Cable_Rows", ["UPPER_BACK"], ["LATS", "BICEPS", "REAR_DELTS"], "COMPOUND", "PULL",
   ["Brustpolster so einstellen, dass die Arme gestreckt die Griffe erreichen.", "Aufrecht sitzen, Schulterblätter leicht zusammen.", "Griffe zum Oberkörper ziehen, Ellbogen nah am Körper.", "Langsam strecken, Schulterblätter mitführen."]),
 "high_row": ("Leverage_High_Row", ["UPPER_BACK"], ["LATS", "BICEPS", "REAR_DELTS"], "COMPOUND", "PULL",
   ["Brustpolster einstellen, Griffe über Kopfhöhe greifen.", "Aufrecht sitzen.", "Griffe nach unten/hinten zur Brust ziehen.", "Kontrolliert zurück, volle Streckung der Schulterblätter."]),
 "low_row": ("Leverage_Iso_Row", ["LATS"], ["UPPER_BACK", "BICEPS"], "COMPOUND", "PULL",
   ["Brust ans Pad, Füße fest aufstellen.", "Griffe greifen, Schulterblätter nach hinten/unten.", "Zum Körper ziehen, Ellbogen eng.", "Langsam zurück, Dehnung im Latissimus."]),
 "iso_row": ("Leverage_Iso_Row", ["LATS", "UPPER_BACK"], ["BICEPS", "REAR_DELTS"], "COMPOUND", "PULL",
   ["Brust ans Pad, Rücken gerade.", "Beide Arme ziehen unabhängig voneinander (Iso-Lateral).", "Zum Körper ziehen, Schulterblätter zusammen.", "Kontrolliert strecken."]),
 "tbar": ("Lying_T-Bar_Row", ["UPPER_BACK"], ["LATS", "BICEPS", "REAR_DELTS"], "COMPOUND", "PULL",
   ["Brust ans Pad, Griffe fest umfassen.", "Rücken gerade halten.", "Zur Brust ziehen, Ellbogen eng.", "Langsam senken, volle Dehnung."]),
 "pulldown": ("Wide-Grip_Lat_Pulldown", ["LATS"], ["BICEPS", "UPPER_BACK"], "COMPOUND", "PULL",
   ["Oberschenkelpolster so einstellen, dass du fest sitzt.", "Griffe greifen, leicht zurücklehnen.", "Ellbogen nach unten zu den Hüften ziehen.", "Langsam hochführen, Schultern nicht hochziehen."]),
 "pulldown_front": ("Full_Range-Of-Motion_Lat_Pulldown", ["LATS"], ["BICEPS", "UPPER_BACK"], "COMPOUND", "PULL",
   ["Sitz und Polster einstellen, Brust leicht heraus.", "Beide Arme ziehen unabhängig.", "Ellbogen zu den Rippen ziehen.", "Kontrolliert in die volle Streckung zurück."]),
 "pullover": ("Straight-Arm_Dumbbell_Pullover", ["LATS"], ["TRICEPS", "CHEST"], "ISOLATION", "PULL",
   ["Sitz so einstellen, dass die Drehachse auf Schulterhöhe liegt.", "Ellbogen aufs Polster/Griff greifen.", "Arme in einem Bogen nach unten zum Körper führen.", "Langsam zurück, Dehnung des Latissimus."]),
 "biceps": ("Machine_Bicep_Curl", ["BICEPS"], ["FOREARMS"], "ISOLATION", "PULL",
   ["Sitzhöhe so einstellen, dass die Oberarme flach auf dem Polster liegen.", "Griffe greifen.", "Curlen, Ellbogen bleiben am Polster.", "Langsam strecken."]),
 "triceps": ("Machine_Triceps_Extension", ["TRICEPS"], [], "ISOLATION", "PUSH",
   ["Sitz einstellen, Oberarme am Polster.", "Griffe greifen.", "Arme strecken, Ellbogen fest.", "Kontrolliert zurück bis zur Dehnung."]),
 "dip": ("Dip_Machine", ["TRICEPS"], ["CHEST", "FRONT_DELTS"], "COMPOUND", "PUSH",
   ["Sitz so einstellen, dass die Griffe neben der Hüfte beginnen.", "Schultern tief halten.", "Nach unten drücken bis die Arme gestreckt sind.", "Langsam zurück."]),
 "assist_dip_chin": ("Dip_Machine", ["LATS", "TRICEPS"], ["BICEPS", "CHEST"], "COMPOUND", "PULL",
   ["Gegengewicht wählen (mehr Gewicht = leichter).", "Knie auf das Polster, Griffe fassen.", "Klimmzug oder Dip ausführen, Körper kontrolliert halten.", "Langsam zurück, nicht fallen lassen."]),
 "shrug": ("Leverage_Shrug", ["TRAPS"], ["FOREARMS"], "ISOLATION", "PULL",
   ["Aufrecht stehen oder sitzen, Griffe fassen.", "Schultern gerade nach oben zu den Ohren ziehen.", "Kurz halten.", "Langsam senken."]),
 "leg_ext": ("Leg_Extensions", ["QUADS"], [], "ISOLATION", "PUSH",
   ["Rückenlehne so einstellen, dass die Knie an der Drehachse liegen.", "Fußpolster knapp über den Knöcheln.", "Beine strecken, oben kurz halten.", "Langsam absenken."]),
 "leg_curl_seated": ("Seated_Leg_Curl", ["HAMSTRINGS"], ["CALVES"], "ISOLATION", "PULL",
   ["Knie an der Drehachse, Oberschenkelpolster fest.", "Fersen unter das Polster.", "Beine nach unten beugen.", "Langsam zurück, nicht ins Hohlkreuz."]),
 "leg_curl_lying": ("Lying_Leg_Curls", ["HAMSTRINGS"], ["CALVES"], "ISOLATION", "PULL",
   ["Knie knapp über der Bankkante, Polster über den Fersen.", "Hüfte am Polster halten.", "Fersen Richtung Gesäß ziehen.", "Langsam senken."]),
 "leg_curl_standing": ("Standing_Leg_Curl", ["HAMSTRINGS"], ["CALVES"], "ISOLATION", "PULL",
   ["Standbein fest, Hüfte am Polster.", "Polster hinter die Ferse legen.", "Bein beugen, Ferse zum Gesäß.", "Kontrolliert senken."]),
 "leg_press": ("Leg_Press", ["QUADS"], ["GLUTES", "HAMSTRINGS"], "COMPOUND", "PUSH",
   ["Rücken und Gesäß flach auf die Lehne.", "Füße schulterbreit auf die Platte.", "Plattform wegdrücken, Knie nicht sperren.", "Kontrolliert zurück, Becken bleibt am Polster."]),
 "hack": ("Hack_Squat", ["QUADS"], ["GLUTES", "HAMSTRINGS"], "COMPOUND", "PUSH",
   ["Schultern unter die Polster, Rücken fest anlegen.", "Füße etwa schulterbreit.", "Sicherung lösen und tief beugen.", "Aus den Beinen hochdrücken, Knie nicht sperren."]),
 "squat_machine": ("Hack_Squat", ["QUADS", "GLUTES"], ["HAMSTRINGS", "LOWER_BACK"], "COMPOUND", "PUSH",
   ["Schultern unter die Polster, Füße etwa schulterbreit.", "Sicherung lösen.", "Kontrolliert tief beugen.", "Kraftvoll hochdrücken."]),
 "calf_seated": ("Seated_Calf_Raise", ["CALVES"], [], "ISOLATION", "PUSH",
   ["Ballen auf die Platte, Knie unter dem Polster.", "Ferse tief sinken lassen (Dehnung).", "Hoch auf die Zehenspitzen drücken.", "Oben kurz halten."]),
 "calf_standing": ("Standing_Calf_Raises", ["CALVES"], [], "ISOLATION", "PUSH",
   ["Schultern unter die Polster, Ballen auf die Kante.", "Ferse tief absenken.", "Hoch auf die Zehenspitzen.", "Kurz halten, langsam senken."]),
 "abductor": ("Thigh_Abductor", ["ABDUCTORS"], ["GLUTES"], "ISOLATION", "PUSH",
   ["Aufrecht sitzen, Polster außen an den Knien.", "Beine kontrolliert nach außen drücken.", "Kurz halten.", "Langsam zurück."]),
 "adductor": ("Thigh_Adductor", ["ADDUCTORS"], [], "ISOLATION", "PULL",
   ["Aufrecht sitzen, Polster innen an den Knien.", "Beine zusammendrücken.", "Kurz halten.", "Langsam öffnen."]),
 "glute_kick": ("One-Legged_Cable_Kickback", ["GLUTES"], ["HAMSTRINGS"], "ISOLATION", "PUSH",
   ["Stütz dich ab, Fuß am Polster.", "Bein nach hinten strecken, Gesäß anspannen.", "Oben kurz halten.", "Langsam zurück, Rücken bleibt stabil."]),
 "crunch": ("Ab_Crunch_Machine", ["ABS"], [], "ISOLATION", "PULL",
   ["Sitz so einstellen, dass die Drehachse auf Höhe des Nabels liegt.", "Griffe/Polster fassen.", "Oberkörper einrollen, Bauch anspannen.", "Langsam zurück."]),
 "rotary": ("Torso_Rotation", ["ABS"], [], "ISOLATION", "PULL",
   ["Becken fixieren, Polster an Arme/Schultern.", "Oberkörper aus dem Rumpf drehen.", "Kurz halten.", "Kontrolliert zurück, andere Seite wiederholen."]),
 "low_back": ("Hyperextensions_Back_Extensions", ["LOWER_BACK"], ["GLUTES", "HAMSTRINGS"], "ISOLATION", "PULL",
   ["Becken fixieren, Polster an Schulterblättern.", "Aus dem unteren Rücken aufrichten.", "Nicht überstrecken.", "Langsam zurück."]),
 "glute_ham": ("Reverse_Hyperextension", ["GLUTES", "HAMSTRINGS"], ["LOWER_BACK"], "COMPOUND", "PULL",
   ["Oberkörper aufs Polster, Beine hängen.", "Beine kontrolliert bis in Körperlinie anheben.", "Gesäß anspannen.", "Ohne Schwung zurück."]),
 "neck": ("Neck_Press", ["NECK"], ["TRAPS"], "ISOLATION", "PUSH",
   ["Kopf an das Polster, Sitz einstellen.", "Mit dem Kopf gegen den Widerstand drücken.", "Kurz halten.", "Sehr kontrolliert zurück, leichtes Gewicht."]),
 "cable_cross": ("Cable_Crossover", ["CHEST"], ["FRONT_DELTS"], "ISOLATION", "PUSH",
   ["Leicht vorgebeugt, ein Fuß vor.", "Griffe in einem Bogen vor der Brust zusammenführen.", "Kurz halten.", "Langsam öffnen."]),
 "cable_row": ("Seated_Cable_Rows", ["UPPER_BACK"], ["LATS", "BICEPS"], "COMPOUND", "PULL",
   ["Aufrecht sitzen, Füße abstützen.", "Griff zum Bauch ziehen.", "Schulterblätter zusammen.", "Langsam strecken."]),
}

# Neue Muster aus dem Herstellerabgleich (Phase 18a). Eigene Texte.
P.update({
 "high_row": ("Leverage_High_Row", ["UPPER_BACK"], ["LATS", "BICEPS", "REAR_DELTS"], "COMPOUND", "PULL",
   ["Sitz so einstellen, dass die Oberschenkel fest unter dem Polster liegen.", "Griffe hoch vor dem Körper fassen, Arme gestreckt.", "Im Bogen nach unten/hinten bis neben die untere Brust ziehen.", "Kontrolliert zurück, Schulterblätter mitführen."]),
 "dy_row": ("Leverage_High_Row", ["LATS", "UPPER_BACK"], ["BICEPS", "REAR_DELTS"], "COMPOUND", "PULL",
   ["Brust ans Polster, Griffe im Untergriff vorn oben fassen.", "Ellbogen eng am Körper nach unten/hinten ziehen.", "Bis zur Taille ziehen, Latissimus anspannen.", "Langsam in die Dehnung zurück."]),
 "incline_press_steep": ("Leverage_Incline_Chest_Press", ["CHEST", "FRONT_DELTS"], ["TRICEPS"], "COMPOUND", "PUSH",
   ["Steile Lehne, Griffe auf Höhe der oberen Brust.", "Schulterblätter an die Lehne.", "Nach vorn oben drücken, Ellbogen nicht sperren.", "Kontrolliert zurück."]),
 "crunch_dual": ("Ab_Crunch_Machine", ["ABS"], [], "ISOLATION", "PULL",
   ["Sitz einstellen, Füße unter die Rollen.", "Griffe neben dem Kopf fassen.", "Oberkörper einrollen und gleichzeitig die Knie anheben.", "Langsam zurück, Spannung halten."]),
 "leg_curl_kneeling": ("Lying_Leg_Curls", ["HAMSTRINGS"], ["CALVES"], "ISOLATION", "PULL",
   ["Knie auf das Polster, Knie auf Höhe der Drehachse.", "Unterarme aufstützen, Polster an der unteren Wade.", "Ferse Richtung Gesäß beugen.", "Langsam strecken."]),
 "tbar_unsupported": ("T-Bar_Row_with_Handle", ["UPPER_BACK", "LATS"], ["BICEPS", "REAR_DELTS", "LOWER_BACK"], "COMPOUND", "PULL",
   ["Auf die Fußplattformen stellen, Hüfte beugen, Rücken gerade.", "Griff mit gestreckten Armen fassen.", "Zum Bauch ziehen, Ellbogen nach hinten.", "Kontrolliert senken, Rumpfhaltung bleibt."]),
 "machine_bench_lying": ("Leverage_Chest_Press", ["CHEST"], ["FRONT_DELTS", "TRICEPS"], "COMPOUND", "PUSH",
   ["Wie beim Bankdrücken auf die Bank legen, Füße fest am Boden.", "Griffe neben der Brust fassen.", "Nach oben drücken, bis die Arme fast gestreckt sind.", "Langsam bis neben die Brust zurück."]),
 "fly_lying": ("Dumbbell_Flyes", ["CHEST"], ["FRONT_DELTS"], "ISOLATION", "PUSH",
   ["Auf die Bank legen, Füße auf die Ablage.", "Griffe mit leicht gebeugten Armen seitlich fassen.", "Arme im Bogen über der Brust zusammenführen.", "Langsam öffnen bis zur Dehnung."]),
 "hip_thrust_machine": ("Barbell_Hip_Thrust", ["GLUTES"], ["HAMSTRINGS"], "ISOLATION", "PUSH",
   ["Schulterblätter ans Rückenpolster, Füße auf die Plattform.", "Hüftpolster auf die Hüftknochen legen.", "Hüfte bis in die Waagrechte hochschieben, Gesäß anspannen.", "Kontrolliert absenken."]),
 "pendulum_squat": ("Hack_Squat", ["QUADS", "GLUTES"], ["HAMSTRINGS"], "COMPOUND", "PUSH",
   ["Rücken ans Polster, Schultern unter die Polster.", "Füße auf die schräge Platte.", "Tief beugen, Knie weit nach vorn.", "Kraftvoll hochdrücken."]),
 "squat_press_lever": ("Leg_Press", ["QUADS", "GLUTES"], ["HAMSTRINGS"], "COMPOUND", "PUSH",
   ["Rücken ans feste Polster, Füße auf die Fußplatten.", "Griffe seitlich fassen, Sicherung lösen.", "Platten nach vorn oben wegdrücken, Knie nicht sperren.", "Kontrolliert zurück in die tiefe Position."]),
 "reverse_v_squat": ("Hack_Squat", ["QUADS"], ["GLUTES"], "COMPOUND", "PUSH",
   ["Gesicht zur Maschine, Brust ans Polster, Schultern unter die Polster.", "Füße auf die Plattform.", "Hüfte nach hinten unten beugen.", "Hochdrücken, Brust bleibt am Polster."]),
 "belt_squat": ("Barbell_Squat", ["QUADS", "GLUTES"], ["HAMSTRINGS"], "COMPOUND", "PUSH",
   ["Hüftgurt anlegen und an der Kette einhängen.", "Auf die Plattform stellen, Bügel greifen.", "Aufrecht tief beugen.", "Aus den Beinen hochdrücken."]),
 "glute_standing_radial": ("One-Legged_Cable_Kickback", ["GLUTES"], ["HAMSTRINGS"], "ISOLATION", "PUSH",
   ["Brust ans Polster, Griffe fassen, Standbein fest.", "Polster hinter den Oberschenkel des Arbeitsbeins.", "Bein nach hinten drücken, Gesäß anspannen.", "Langsam zurück."]),
 "multi_hip_standing": ("Thigh_Abductor", ["ABDUCTORS"], ["GLUTES"], "ISOLATION", "PUSH",
   ["Plattform so einstellen, dass die Hüfte auf Höhe der Drehachse liegt.", "Polster außen über dem Knie, Griffe fassen.", "Bein seitlich abspreizen, Oberkörper bleibt ruhig.", "Langsam zurück."]),
 "crunch_lying": ("Ab_Crunch_Machine", ["ABS"], [], "ISOLATION", "PULL",
   ["Auf den Rücken legen, Griffe fassen.", "Polster auf die obere Brust.", "Schultern einrollen, Bauch anspannen.", "Langsam ablegen."]),
 "ab_swing": ("Ab_Crunch_Machine", ["ABS"], [], "ISOLATION", "PULL",
   ["Auf den Pendelsitz knien, Unterarme auf die Polster.", "Füße am Polster einhaken.", "Knie nach vorn oben zur Brust ziehen, Rücken runden.", "Kontrolliert zurückschwingen."]),
 "leg_press_lever": ("Leg_Press", ["QUADS"], ["GLUTES", "HAMSTRINGS"], "COMPOUND", "PUSH",
   ["Rücken und Gesäß an die Lehne.", "Füße schulterbreit auf die Platte.", "Platte im Bogen wegdrücken, Knie nicht sperren.", "Kontrolliert zurück."]),
 "leg_press_seated_lever": ("Leg_Press", ["QUADS"], ["GLUTES", "HAMSTRINGS"], "COMPOUND", "PUSH",
   ["Aufrecht sitzen, Rücken an der Lehne.", "Füße auf die beiden Platten.", "Nach vorn wegdrücken, auch einbeinig möglich.", "Langsam zurück."]),
 "assist_standing": ("Dip_Machine", ["LATS", "TRICEPS"], ["BICEPS", "CHEST"], "COMPOUND", "PULL",
   ["Gegengewicht wählen (mehr Gewicht = leichter).", "Auf die Fußplatte stellen, Griffe fassen.", "Klimmzug oder Dip ausführen, die Platte schiebt mit.", "Langsam zurück."]),
 "rotary_kneeling": ("Torso_Rotation", ["ABS"], [], "ISOLATION", "PULL",
   ["Auf das Kniepolster knien, Brust ans Polster.", "Griffe fassen, Schultern bleiben gerade.", "Becken mit der Kniebank zur Seite drehen.", "Kontrolliert zurück, Seite wechseln."]),
 "hoist_triceps_press": ("Machine_Triceps_Extension", ["TRICEPS"], [], "ISOLATION", "PUSH",
   ["Rücken an die Lehne, Griffe neben dem Kopf fassen.", "Ellbogen ruhig halten.", "Griffe nach vorn strecken, der Sitz schaukelt mit nach hinten.", "Kontrolliert zurück."]),
 "hoist_biceps_curl": ("Machine_Bicep_Curl", ["BICEPS"], ["FOREARMS"], "ISOLATION", "PULL",
   ["Rücken an die Lehne, Kabelgriffe fassen.", "Ellbogen am Körper halten.", "Griffe zu den Schultern curlen, der Sitz schaukelt nach hinten.", "Langsam strecken."]),
 "hoist_mid_row": ("Seated_Cable_Rows", ["UPPER_BACK"], ["LATS", "BICEPS", "REAR_DELTS"], "COMPOUND", "PULL",
   ["Füße auf die Stützen, Oberkörper frei.", "Griffe mit gestreckten Armen fassen.", "Zum Bauch ziehen, der Sitz hebt und kippt nach hinten.", "Kontrolliert zurück."]),
 "hoist_prone_leg_curl": ("Lying_Leg_Curls", ["HAMSTRINGS"], ["CALVES"], "ISOLATION", "PULL",
   ["Bäuchlings auflegen, Knie an der Drehachse.", "Knöchel unter die Rollen, Griffe fassen.", "Fersen zum Gesäß beugen, der Oberkörper taucht mit ab.", "Langsam strecken."]),
 "hoist_rotary_calf": ("Seated_Calf_Raise", ["CALVES"], [], "ISOLATION", "PUSH",
   ["Sitz auf die Beinlänge einstellen, Ballen auf die Platten.", "Beine fast gestreckt.", "Platten mit den Ballen wegdrücken.", "Langsam zurück in die Dehnung."]),
 "hoist_calf_seated_plate": ("Seated_Calf_Raise", ["CALVES"], [], "ISOLATION", "PUSH",
   ["Setz dich, das Polster liegt knapp über den Knien auf den Oberschenkeln, Griffe fassen.", "Ballen auf die Fußplatte, Fersen tief sinken lassen (Dehnung).", "Auf die Zehenspitzen drücken, das Polster hebt Hebel und Scheibe.", "Oben kurz halten, kontrolliert zurück."]),
 "hoist_abdominals": ("Ab_Crunch_Machine", ["ABS"], [], "ISOLATION", "PULL",
   ["Rücken an die Lehne, Füße hinter die Rollen.", "Griffe über dem Kopf fassen.", "Griffe nach unten ziehen und die Knie anheben.", "Kontrolliert zurück."]),
})
# Hoist-ROC-IT-Varianten mit Schaukelschlitten teilen Muskeln/Texte mit ihrem Grundmuster.
BASE = {
 "hoist_chest_press": "chest_press", "hoist_chest_press_plate": "chest_press", "chest_press_dual": "chest_press", "hammer_chest_press": "chest_press", "hammer_decline_press": "decline_press", "hammer_mts_decline_press": "decline_press", "hammer_incline_press": "incline_press", "hammer_incline_press_steep": "incline_press_steep", "gym_incline_press": "incline_press", "hammer_super_fly": "fly_lying", "dip_rear": "dip", "hoist_shoulder_press": "shoulder_press", "hoist_dip": "dip", "hoist_pulldown": "pulldown",
 "hoist_low_back": "low_back", "hoist_leg_ext": "leg_ext", "hoist_leg_curl": "leg_curl_seated", "hoist_leg_press": "leg_press",
 "hoist_pec_fly": "fly_straight", "hoist_lateral_raise": "lateral_raise", "hoist_inner_thigh": "adductor",
 "hoist_outer_thigh": "abductor", "hoist_glute_master": "glute_kick",
}
for k, v in BASE.items():
    P[k] = P[v]

# Gym80 3024–5012: eigene Bewegungen und Texte, Muskeln wie das Grundmuster.
P["gym_twister"] = (*P["rotary"][:5], ["Aufrecht sitzen, Oberkörper an die Polster, Oberschenkel seitlich fixieren.", "Oberkörper aus dem Rumpf zur Gegenseite drehen, Becken und Beine bleiben stehen.", "Kontrolliert zurückdrehen, die nächste Serie spiegelverkehrt."])
P["gym_reverse_fly"] = (*P["rear_delt"][:5], ["Brust ans Polster, Arme auf Schulterhöhe nach vorn, Ellbogen leicht gebeugt.", "Arme in einem waagerechten Bogen nach außen und hinten führen.", "Schulterblätter zusammenziehen, dann kontrolliert zurück."])
P["gym_abductor"] = (*P["abductor"][:5], ["Rücken ans Polster, Hände an die Griffe, Kniepolster außen.", "Beide Oberschenkel gleichzeitig nach außen drücken.", "Kontrolliert wieder schließen."])
P["gym_adductor"] = (*P["adductor"][:5], ["Rücken ans Polster, Beine gespreizt, Kniepolster innen.", "Beide Oberschenkel gleichzeitig nach innen drücken, Knie fast schließen.", "Kontrolliert wieder öffnen."])
P["gym_leg_press_seated"] = (*P["leg_press"][:5], ["Rücken an die Lehne, Füße hüftbreit auf die Platte, Knie etwa 90°.", "Beine strecken, bis die Knie fast gerade sind, Fersen bleiben auf der Platte.", "Kontrolliert zurück."])
P["gym_shoulder_press"] = (*P["shoulder_press"][:5], ["Rücken an die Lehne, Griffe auf Schulterhöhe.", "Beide Griffe nach oben drücken, bis die Arme fast gestreckt sind.", "Kontrolliert bis auf Schulterhöhe absenken."])
P["gym_back_ext"] = (*P["low_back"][:5], ["Füße abstützen, Polster am oberen Rücken, Rumpf nach vorn gebeugt.", "Das Polster nach hinten drücken, bis der Rumpf aufrecht bis leicht zurückgelehnt ist.", "Kontrolliert zurück."])
P["gym_pulldown_dual"] = (P["pulldown"][0], ["LATS", "UPPER_BACK"], ["BICEPS"], *P["pulldown"][3:5], ["Vor den Turm setzen, Oberschenkel unter die Polster, beide Griffe über dem Kopf fassen.", "Die Griffe in einer Latzugbewegung nach unten ziehen, Brust aufrichten.", "Kontrolliert wieder nach oben führen."])
P["gym_pulldown_single"] = (*P["gym_pulldown_dual"][:5], ["Vor den Turm setzen, Oberschenkel unter die Polster, einen Griff über dem Kopf fassen.", "Den Griff einarmig nach unten ziehen, Rumpf ruhig halten.", "Kontrolliert zurück, danach Seite wechseln."])
P["gym_glute_kickback"] = (*P["glute_kick"][:5], ["Mit Blick nach vorn stehen, Griffe fassen, einen Fuß auf das Trittpad hinter dem Standbein.", "Das Trittpad mit dem Bein nach hinten drücken, Gesäß anspannen.", "Kontrolliert zurück, danach Seite wechseln."])
P["gym_overhead_triceps"] = (*P["triceps"][:5], ["Sitzen, Griff hinter dem Kopf fassen, Oberarme zeigen nach oben.", "Nur die Unterarme nach oben strecken, die Oberarme bleiben still.", "Kontrolliert hinter den Kopf zurück."])
P["gym_crunch"] = (*P["crunch"][:5], ["Sitzen, Füße unter die Rollen klemmen, die beiden Griffe oben fassen.", "Arme und Füße in der Crunch-Bewegung zueinander führen.", "Kontrolliert wieder strecken."])

# Hoist ROC-IT Plate Loaded RPL-5203A/5356/5501A: eigene Texte nach dem Geräteschild.
P["hoist_hack_squat_plate"] = (*P["hack"][:5], ["Sitz einstellen und den Rücken fest an das Polster legen.", "Füße etwa schulterbreit auf das Fußbrett stellen, Griffe neben der Hüfte fassen.", "Aus den Beinen aufstehen, die Arme bleiben gestreckt und der Rücken am Polster.", "Langsam zurück in die Ausgangsposition."])
P["hoist_mid_row_plate"] = (*P["hoist_mid_row"][:5], ["Sitz und Brustpolster so einstellen, dass die Arme gestreckt die Griffe erreichen. Die Stifte müssen ganz eingerastet sein.", "Füße auf die Stützen stellen und die Griffe fassen.", "Griffe nach hinten zum Körper ziehen, der Sitz kippt dabei mit nach hinten.", "Kontrolliert zurück, bis die Arme gestreckt sind. Auch einarmig oder abwechselnd möglich."])
P["hoist_shoulder_press_plate"] = (*P["shoulder_press"][:5], ["Sitz so einstellen, dass die Griffe auf Schulterhöhe liegen.", "Rücken an die Lehne, Füße auf die Stützen, Griffe fassen.", "Griffe nach oben drücken, der Sitz kippt dabei leicht nach hinten.", "Kontrolliert bis auf Schulterhöhe absenken. Auch einarmig oder abwechselnd möglich."])

def m(brand, line, typ, name, pattern, model=None, de=None, id_model=None):
    """[id_model]: Modell für die ID (stabil halten, wenn das Modell erst später ergänzt wurde)."""
    return dict(brand=brand, line=line, type=typ, name=name, model=model, pattern=pattern,
                id_model=model if id_model is None else (id_model or None))

H, HS, G = "Hoist", "Hammer Strength", "Gym80"
M = []
# Hoist ROC-IT Selectorized (Modellnummern laut hoistfitness.com)
# Muster laut Abgleich mit hoistfitness.com/johnsonfitness.com: ROC-IT-Geräte schaukeln (hoist_*), Phase 18a.
for model, name, pat in [
 ("RS-1103","Triceps Extension","hoist_triceps_press"),("RS-1502","Lateral Raise","hoist_lateral_raise"),("RS-2101","Seated Dip","hoist_dip"),
 ("RS-2102","Biceps Curl","hoist_biceps_curl"),("RS-2201","Lat Pulldown","hoist_pulldown"),("RS-2203","Seated Mid Row","hoist_mid_row"),
 ("RS-2204","Low Back","hoist_low_back"),("RS-2301","Chest Press","hoist_chest_press"),("RS-2302","Pec Fly","hoist_pec_fly"),
 ("RS-2401","Leg Extension","hoist_leg_ext"),("RS-2402","Leg Curl","hoist_leg_curl"),("RS-2403","Leg Press","hoist_leg_press"),
 ("RS-2406","Inner Thigh","hoist_inner_thigh"),("RS-2407","Outer Thigh","hoist_outer_thigh"),("RS-2408","Prone Leg Curl","hoist_prone_leg_curl"),
 ("RS-2412","Glute Master","hoist_glute_master"),("RS-2415","Rotary Calf","hoist_rotary_calf"),("RS-2501","Shoulder Press","hoist_shoulder_press"),
 ("RS-2601","Abdominals","hoist_abdominals"),("RS-2602","Rotary Torso","rotary_kneeling"),("RS-2700","Chin/Dip Assist","assist_standing")]:
    M.append(m(H, "ROC-IT Selectorized", "STACK", name, pat, model))
# Hammer Strength MTS (Select)
# Produktcodes laut lifefitness.com (Phase 18a ergänzt; die ID bleibt ohne Code, damit bestehende Übungen erhalten bleiben).
for model, name, pat in [("MTSAB","MTS Abdominal Crunch","crunch_dual"),("MTSBC","MTS Iso-Lateral Biceps Curl","biceps"),("MTSCP","MTS Iso-Lateral Chest Press","chest_press"),
 ("MTSDP","MTS Iso-Lateral Decline Press","hammer_mts_decline_press"),("MTSFP","MTS Iso-Lateral Front Pulldown","pulldown_front"),("MTSHR","MTS Iso-Lateral High Row","high_row"),
 ("MTSIP","MTS Iso-Lateral Incline Press","incline_press"),("MTSRW","MTS Iso-Lateral Row","iso_row"),("MTSSP","MTS Iso-Lateral Shoulder Press","shoulder_press"),
 ("MTSTE","MTS Iso-Lateral Triceps Extension","triceps"),("MTSLE","MTS Iso-Lateral Leg Extension","leg_ext"),("MTSKC","MTS Iso-Lateral Kneeling Leg Curl","leg_curl_kneeling")]:
    M.append(m(HS, "MTS (Select)", "STACK", name, pat, model, id_model=""))
# Hammer Strength Plate-Loaded
for model, name, pat in [("PL-4W","4-Way Neck","neck"),("PL-TBR-01","T-Bar Row","tbar_unsupported"),("IL-BP","Iso-Lateral Bench Press","hammer_chest_press"),
 ("PL-AB","Abdominal / Oblique Crunch","crunch"),
 ("IL-CB","Iso-Lateral Chest / Back","hammer_chest_press"),("IL-DRW","Iso-Lateral D.Y. Row","dy_row"),("IL-DCP","Iso-Lateral Decline Chest Press","hammer_decline_press"),
 ("IL-PD","Iso-Lateral Front Lat Pulldown","pulldown_front"),("IL-HR","Iso-Lateral High Row","high_row"),("IL-HBP","Iso-Lateral Horizontal Bench Press","machine_bench_lying"),
 ("IL-IP","Iso-Lateral Incline Press","hammer_incline_press"),("IL-LR","Iso-Lateral Low Row","low_row"),("IL-ROW","Iso-Lateral Row","iso_row"),
 ("IL-SP","Iso-Lateral Shoulder Press","shoulder_press"),("IL-FMP","Iso-Lateral Super Incline Press","hammer_incline_press_steep"),("IL-WC","Iso-Lateral Wide Chest","hammer_decline_press"),
 ("IL-WPD","Iso-Lateral Wide Pulldown","pulldown"),("PL-LR","Lateral Raise","lateral_raise"),("PL-PO","Pullover","pullover"),("PL-BI","Seated Biceps","biceps"),
 ("PL-DIP","Seated Dip","dip"),("PL-SH","Seated / Standing Shrug","shrug"),("PL-FLY","Super Fly","hammer_super_fly"),("IL-TBR","Iso-Lateral T-Bar Row","tbar"),
 ("PL-GHRH","Glute Ham / Reverse Hyper","glute_ham"),("PL-GLD","Glute Drive","hip_thrust_machine"),("IL-LC","Iso-Lateral Leg Curl","leg_curl_lying"),
 ("PL-HSQ2","Hack Squat","hack"),("HSLLP","Linear Leg Press","leg_press"),("PL-CALF","Seated Calf Raise","calf_seated"),("IL-LE","Iso-Lateral Leg Extension","leg_ext"),
 ("PL-XSQ","Pendulum-X Squat","pendulum_squat"),("PL-SSP","Super Squat Press","squat_press_lever"),("PL-RVSQ","Reverse V-Squat","reverse_v_squat"),("PL-BSQ","Belt Squat","belt_squat")]:
    M.append(m(HS, "Plate-Loaded", "PLATE", name, pat, model, id_model=""))
# Hoist ROC-IT Plate Loaded (Modell laut hoistfitness.com und Typenschild)
M.append(m(H, "ROC-IT Plate-Loaded", "PLATE", "Chest Press", "hoist_chest_press_plate", "RPL-5301A"))
M.append(m(H, "ROC-IT Plate-Loaded", "PLATE", "Seated Calf Raise", "hoist_calf_seated_plate", "RPL-5363"))
M.append(m(H, "ROC-IT Plate-Loaded", "PLATE", "Mid Row", "hoist_mid_row_plate", "RPL-5203A"))
M.append(m(H, "ROC-IT Plate-Loaded", "PLATE", "Shoulder Press", "hoist_shoulder_press_plate", "RPL-5501A"))
M.append(m(H, "ROC-IT Plate-Loaded", "PLATE", "Hack Squat", "hoist_hack_squat_plate", "RPL-5356"))
# Gym80 Sygnum (Weight Stack) – Nummern laut gym80.de
for model, name, pat in [
 ("3001","Leg Extension","leg_ext"),("3002","Lying Leg Curl","leg_curl_lying"),("3003","Seated Leg Curl","leg_curl_seated"),
 ("3004","Kneeling Glutes Kick","glute_kick"),("3005","Gluteus Kick Radial","glute_standing_radial"),("3006","Total Hip Machine","multi_hip_standing"),
 ("3007","Lower Back Machine","low_back"),("3010","Biceps Machine","biceps"),
 ("3011","Triceps Extension","triceps"),("3012N","Pull Over Machine","pullover"),("3013","Standing Leg Curl","leg_curl_standing"),
 ("3014","Chest Crossover Machine","chest_lever_seated"),("3016","Seated Chest Press","chest_press_dual"),
 ("3017","Kneeling / Chinning-Dipping Machine","assist_dip_chin"),("3018","Standing Calf Raise Machine","calf_standing"),
 ("3020","Lat Pulldown Machine","pulldown"),("3021","Butterfly with Pads","fly"),("3022","Butterfly","fly_straight"),("3023N","Incline Chest Press","gym_incline_press"),
 ("3036","Dip Machine","dip_rear"),("3041","Chest Press Dual","chest_press_dual")]:
    M.append(m(G, "Sygnum", "STACK", name, pat, model))
# Gym80 3024–5012 (5011/5012 sind Kombigeräte mit je zwei Übungen)
for model, name, pat in [
 ("3024","Rotary Twister","gym_twister"),
 ("3025","Butterfly Reverse","gym_reverse_fly"),
 ("3028","Abductor Machine","gym_abductor"),
 ("3029","Adductor Machine","gym_adductor"),
 ("3030","Seated Leg Press","gym_leg_press_seated"),
 ("3032","Shoulder Press Machine","gym_shoulder_press"),
 ("3038","Back Extension Machine","gym_back_ext"),
 ("3044","Lat Pulldown Machine Dual","gym_pulldown_dual"),
 ("3044","Lat Pulldown Machine Dual Single Arm","gym_pulldown_single"),
 ("3069","Standing Glute Kickback","gym_glute_kickback"),
 ("3095","Overhead Triceps Extension – Straight Bar","gym_overhead_triceps"),
 ("3095","Overhead Triceps Extension – EZ Bar","gym_overhead_triceps"),
 ("3095","Overhead Triceps Extension – Rope","gym_overhead_triceps"),
 ("3095","Overhead Triceps Extension – V-Handle","gym_overhead_triceps"),
 ("3095","Overhead Triceps Extension – Single Handle","gym_overhead_triceps"),
 ("5011","Combo Abduction","gym_abductor"),
 ("5011","Combo Adduction","gym_adductor"),
 ("5012","Combo Abdominal","gym_crunch"),
 ("5012","Combo Back Extension","gym_back_ext"),
]:
    M.append(m(G, "Sygnum", "STACK", name, pat, model))
# Gym80 Pure Kraft (Plate-Loaded)
for model, name, pat in [
 ("4018","T-Bar Row","tbar"),("4023","45 Degrees Linear Leg Press","leg_press"),("4026","Seated Calf Raise","calf_seated"),
 ("4038N","Squat Machine","squat_machine"),("4159N","Hack Squat","hack"),
 ("4311","Lat Pulldown Dual","pulldown"),("4314","Seated Leg Press Dual","leg_press_seated_lever"),("4317","Ab Swing","ab_swing"),
 ("4318","Bent Over Row","tbar_unsupported"),("4319","Low Row Dual","low_row"),("4320","Shoulder Press Dual","shoulder_press"),
 ("4321","Gluteus Kick Machine","glute_kick"),("4322","Seated Row Dual","row_seated"),("4324","45 Degrees Pivot Leg Press","leg_press_lever"),
 ("4325","Shoulder Lateral Raise Dual","lateral_raise")]:
    M.append(m(G, "Pure Kraft", "PLATE", name, pat, model))

OWN_STEPS = {
    "Combo Abduction": ["Beinpolster nach außen drehen und den Bewegungsbereich einstellen.", "Beide Oberschenkel gleichzeitig nach außen drücken.", "Kontrolliert wieder schließen."],
    "Combo Adduction": ["Beinpolster nach innen drehen und den Bewegungsbereich einstellen.", "Beide Oberschenkel gleichzeitig nach innen drücken, Knie fast schließen.", "Kontrolliert wieder öffnen."],
    "Combo Back Extension": ["Polster an den oberen Rücken stellen, Rumpf vorgebeugt.", "Rumpf nach hinten bis aufrecht oder leicht darüber strecken.", "Kontrolliert zurück."],
}

out, seen = [], set()
for x in M:
    ref, prim, sec, mech, force, instr = P[x["pattern"]]
    imgs = IMG.get(ref) or []
    if not imgs:
        sys.exit(f"keine Bilder für {ref}")
    slug = lambda s: "".join(c if c.isalnum() else "-" for c in s.lower()).strip("-")
    mid = "-".join(filter(None, [slug(x["brand"]), slug(x["line"]), slug(x["id_model"] or ""), slug(x["name"])]))
    mid = "-".join(p for p in mid.split("-") if p)
    assert mid not in seen, mid
    seen.add(mid)
    out.append(dict(
        id=mid, brand=x["brand"], line=x["line"], type=x["type"], model=x["model"],
        name=x["name"], primary=prim, secondary=sec, mechanic=mech, force=force,
        instructions=OWN_STEPS.get(x["name"], instr), images=imgs, demoRef=ref, pattern=x["pattern"],
    ))
dest = ROOT / "app/src/main/assets/machines.json"
dest.write_text(json.dumps(out, ensure_ascii=False, indent=1) + "\n")
print(len(out), "Geräte,", len({o['demoRef'] for o in out}), "Demo-Referenzen ->", dest)
