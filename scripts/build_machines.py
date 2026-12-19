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
   ["Seitlich neben die Maschine auf den Sitz setzen, Füße fest am Boden.", "Griff auf Schulterhöhe fassen, Ellbogen leicht gebeugt.", "Griff mit dem Arm in einem Bogen vor die Brust führen, Brust anspannen.", "Langsam zurück bis zur Dehnung, dann Seite wechseln."]),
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

def m(brand, line, typ, name, pattern, model=None, de=None):
    return dict(brand=brand, line=line, type=typ, name=name, model=model, pattern=pattern)

H, HS, G = "Hoist", "Hammer Strength", "Gym80"
M = []
# Hoist ROC-IT Selectorized (Modellnummern laut hoistfitness.com)
for model, name, pat in [
 ("RS-1103","Triceps Extension","triceps"),("RS-1502","Lateral Raise","lateral_raise"),("RS-2101","Seated Dip","dip"),
 ("RS-2102","Biceps Curl","biceps"),("RS-2201","Lat Pulldown","pulldown"),("RS-2203","Seated Mid Row","row_seated"),
 ("RS-2204","Low Back","low_back"),("RS-2301","Chest Press","chest_press"),("RS-2302","Pec Fly","fly_straight"),
 ("RS-2401","Leg Extension","leg_ext"),("RS-2402","Leg Curl","leg_curl_seated"),("RS-2403","Leg Press","leg_press"),
 ("RS-2406","Inner Thigh","adductor"),("RS-2407","Outer Thigh","abductor"),("RS-2408","Prone Leg Curl","leg_curl_lying"),
 ("RS-2412","Glute Master","glute_kick"),("RS-2415","Rotary Calf","calf_seated"),("RS-2501","Shoulder Press","shoulder_press"),
 ("RS-2601","Abdominals","crunch"),("RS-2602","Rotary Torso","rotary"),("RS-2700","Chin/Dip Assist","assist_dip_chin")]:
    M.append(m(H, "ROC-IT Selectorized", "STACK", name, pat, model))
# Hammer Strength MTS (Select)
for name, pat in [("MTS Abdominal Crunch","crunch"),("MTS Iso-Lateral Biceps Curl","biceps"),("MTS Iso-Lateral Chest Press","chest_press"),
 ("MTS Iso-Lateral Decline Press","decline_press"),("MTS Iso-Lateral Front Pulldown","pulldown_front"),("MTS Iso-Lateral High Row","high_row"),
 ("MTS Iso-Lateral Incline Press","incline_press"),("MTS Iso-Lateral Row","iso_row"),("MTS Iso-Lateral Shoulder Press","shoulder_press"),
 ("MTS Iso-Lateral Triceps Extension","triceps"),("MTS Iso-Lateral Leg Extension","leg_ext"),("MTS Iso-Lateral Kneeling Leg Curl","leg_curl_lying")]:
    M.append(m(HS, "MTS (Select)", "STACK", name, pat))
# Hammer Strength Plate-Loaded
for name, pat in [("4-Way Neck","neck"),("T-Bar Row","tbar"),("Iso-Lateral Bench Press","chest_press"),("Abdominal / Oblique Crunch","crunch"),
 ("Iso-Lateral Chest / Back","chest_press"),("Iso-Lateral D.Y. Row","iso_row"),("Iso-Lateral Decline Chest Press","decline_press"),
 ("Iso-Lateral Front Lat Pulldown","pulldown_front"),("Iso-Lateral High Row","high_row"),("Iso-Lateral Horizontal Bench Press","chest_press"),
 ("Iso-Lateral Incline Press","incline_press"),("Iso-Lateral Low Row","low_row"),("Iso-Lateral Row","iso_row"),
 ("Iso-Lateral Shoulder Press","shoulder_press"),("Iso-Lateral Super Incline Press","incline_press"),("Iso-Lateral Wide Chest","fly"),
 ("Iso-Lateral Wide Pulldown","pulldown"),("Lateral Raise","lateral_raise"),("Pullover","pullover"),("Seated Biceps","biceps"),
 ("Seated Dip","dip"),("Seated / Standing Shrug","shrug"),("Super Fly","fly_straight"),("Iso-Lateral T-Bar Row","tbar"),
 ("Glute Ham / Reverse Hyper","glute_ham"),("Glute Drive","glute_kick"),("Iso-Lateral Leg Curl","leg_curl_lying"),
 ("Hack Squat","hack"),("Linear Leg Press","leg_press"),("Seated Calf Raise","calf_seated"),("Iso-Lateral Leg Extension","leg_ext"),
 ("Pendulum-X Squat","squat_machine"),("Super Squat Press","squat_machine"),("Reverse V-Squat","squat_machine"),("Belt Squat","squat_machine")]:
    M.append(m(HS, "Plate-Loaded", "PLATE", name, pat))
# Gym80 Sygnum (Weight Stack) – Nummern laut gym80.de
for model, name, pat in [
 ("3001","Leg Extension","leg_ext"),("3002","Lying Leg Curl","leg_curl_lying"),("3003","Seated Leg Curl","leg_curl_seated"),
 ("3004","Kneeling Glutes Kick","glute_kick"),("3005","Gluteus Kick Radial","glute_kick"),("3006","Total Hip Machine","abductor"),
 ("3007","Lower Back Machine","low_back"),("3008","Abdominal Crunch","crunch"),("3010","Biceps Machine","biceps"),
 ("3011","Triceps Extension","triceps"),("3012N","Pull Over Machine","pullover"),("3013","Standing Leg Curl","leg_curl_standing"),
 ("3014","Chest Crossover Machine","chest_lever_seated"),("3016","Seated Chest Press","chest_press"),
 ("3017","Kneeling / Chinning-Dipping Machine","assist_dip_chin"),("3018","Standing Calf Raise Machine","calf_standing"),
 ("3020","Lat Pulldown Machine","pulldown"),("3021","Butterfly with Pads","fly"),("3022","Butterfly","fly_straight"),("3023N","Incline Chest Press","incline_press")]:
    M.append(m(G, "Sygnum", "STACK", name, pat, model))
# Gym80 Pure Kraft (Plate-Loaded)
for model, name, pat in [
 ("4018","T-Bar Row","tbar"),("4023","45 Degrees Linear Leg Press","leg_press"),("4026","Seated Calf Raise","calf_seated"),
 ("4038N","Squat Machine","squat_machine"),("4159N","Hack Squat","hack"),("4307","Lying Abdominal","crunch"),
 ("4311","Lat Pulldown Dual","pulldown"),("4314","Seated Leg Press Dual","leg_press"),("4317","Ab Swing","crunch"),
 ("4318","Bent Over Row","iso_row"),("4319","Low Row Dual","low_row"),("4320","Shoulder Press Dual","shoulder_press"),
 ("4321","Gluteus Kick Machine","glute_kick"),("4322","Seated Row Dual","row_seated"),("4324","45 Degrees Pivot Leg Press","leg_press"),
 ("4325","Shoulder Lateral Raise Dual","lateral_raise")]:
    M.append(m(G, "Pure Kraft", "PLATE", name, pat, model))

out, seen = [], set()
for x in M:
    ref, prim, sec, mech, force, instr = P[x["pattern"]]
    imgs = IMG.get(ref) or []
    if not imgs:
        sys.exit(f"keine Bilder für {ref}")
    slug = lambda s: "".join(c if c.isalnum() else "-" for c in s.lower()).strip("-")
    mid = "-".join(filter(None, [slug(x["brand"]), slug(x["line"]), slug(x["model"] or ""), slug(x["name"])]))
    mid = "-".join(p for p in mid.split("-") if p)
    assert mid not in seen, mid
    seen.add(mid)
    out.append(dict(
        id=mid, brand=x["brand"], line=x["line"], type=x["type"], model=x["model"],
        name=x["name"], primary=prim, secondary=sec, mechanic=mech, force=force,
        instructions=instr, images=imgs, demoRef=ref, pattern=x["pattern"],
    ))
dest = ROOT / "app/src/main/assets/machines.json"
dest.write_text(json.dumps(out, ensure_ascii=False, indent=1) + "\n")
print(len(out), "Geräte,", len({o['demoRef'] for o in out}), "Demo-Referenzen ->", dest)
