package de.gymtracker.core.glossary

/** Fachbegriff mit kurzer, alltagstauglicher Erklärung (höchstens zwei Sätze). */
data class Term(val title: String, val text: String)

/**
 * Kurze Erklärungen für Kraftsport- und Bodybuilding-Begriffe, die in der App auftauchen.
 * Die Texte sind eigene Formulierungen, bewusst knapp und ohne Fachjargon.
 */
enum class GlossaryTerm(val term: Term) {
    RIR(Term("RIR (Reps in Reserve)", "Wie viele saubere Wiederholungen du am Satzende noch geschafft hättest. RIR 0 heißt: keine einzige mehr möglich, RIR 2: noch zwei.")),
    DELOAD(Term("Deload", "Eine leichtere Woche mit weniger Gewicht und weniger Sätzen. Sie hilft, sich zu erholen, wenn du dich nach mehreren harten Wochen ausgelaugt fühlst.")),
    DOUBLE_PROGRESSION(Term("Doppelte Progression", "Erst die Wiederholungen steigern, bis du in allen Sätzen das obere Ende des Bereichs schaffst. Dann das Gewicht erhöhen und wieder unten im Bereich anfangen.")),
    LINEAR(Term("Lineare Progression", "Jedes Training ein kleines Stück mehr Gewicht, solange die Wiederholungen klappen. Funktioniert vor allem am Anfang und bei Grundübungen.")),
    RIR_AUTOREGULATED(Term("RIR-geregelt", "Das Gewicht richtet sich danach, wie schwer sich die Sätze anfühlen. War der RIR höher als geplant, geht es hoch, war er niedriger, bleibt oder sinkt es.")),
    REP_RANGE(Term("Wiederholungsbereich", "Die Spanne an Wiederholungen pro Satz, z. B. 8–12. Wähle das Gewicht so, dass du innerhalb dieser Spanne bleibst.")),
    REST(Term("Satzpause", "Die Pause zwischen zwei Sätzen. Schwere Grundübungen brauchen meist 2–3 Minuten, kleine Übungen 1–2 Minuten.")),
    SUPERSET(Term("Supersatz", "Zwei Übungen direkt nacheinander, erst danach Pause. Spart Zeit, am besten mit Übungen für unterschiedliche Muskeln.")),
    DROP_SET(Term("Drop-Satz", "Nach dem Satz sofort das Gewicht reduzieren und ohne Pause weitermachen. Eine Intensitätstechnik für das Ende einer Übung.")),
    WARMUP(Term("Aufwärmsätze", "Leichtere Sätze vor den Arbeitssätzen, um Gelenke und Technik vorzubereiten. Sie zählen nicht zum Trainingsvolumen.")),
    WORKING_SET(Term("Arbeitssatz", "Ein Satz, der wirklich fordert, also nah am Muskelversagen. Nur diese Sätze zählen fürs Volumen.")),
    PARTIAL_REPS(Term("Teilwiederholungen", "Wiederholungen ohne vollen Bewegungsumfang, meist wenn volle nicht mehr gehen. Sie werden getrennt von vollen Wiederholungen gezählt.")),
    VOLUME(Term("Volumen", "Wie viel du trainierst: hier meist die Zahl harter Arbeitssätze pro Muskel und Woche. Gewicht mal Wiederholungen heißt Tonnage.")),
    E1RM(Term("Geschätztes 1RM", "Das Gewicht, das du vermutlich genau einmal schaffen würdest, hochgerechnet aus deinen Sätzen. Gut, um Fortschritt über verschiedene Wiederholungszahlen zu vergleichen.")),
    PERIODIZATION(Term("Periodisierung", "Die Planung, wie sich Gewicht, Wiederholungen und Anstrengung über mehrere Wochen verändern. So bleibt der Fortschritt planbar.")),
    PROGRESSIVE_OVERLOAD(Term("Progressive Overload", "Mit der Zeit mehr leisten: mehr Gewicht, mehr Wiederholungen oder mehr Sätze. Das ist der wichtigste Reiz für Kraft und Muskelaufbau.")),
    HYPERTROPHY(Term("Hypertrophie", "Muskelaufbau. Typisch sind mittlere Wiederholungen (etwa 6–15) mit Sätzen nah am Muskelversagen.")),
    STRENGTH(Term("Kraft", "Ziel ist, schwerere Gewichte zu bewegen. Typisch sind wenige Wiederholungen (etwa 3–6) und längere Pausen.")),
    POWERBUILDING(Term("Kraft + Hypertrophie", "Kombination: schwere Grundübungen für Kraft, dazu Übungen mit mehr Wiederholungen für Muskelaufbau.")),
    SPLIT(Term("Split", "Wie die Muskelgruppen auf die Trainingstage verteilt werden, z. B. Ganzkörper, Ober-/Unterkörper oder Push/Pull/Beine.")),
    COMPOUND(Term("Grundübung", "Eine Übung über mehrere Gelenke, die viele Muskeln gleichzeitig trainiert, z. B. Kniebeuge, Bankdrücken oder Rudern.")),
    ISOLATION(Term("Isolationsübung", "Eine Übung über ein Gelenk für einen Muskel, z. B. Bizepscurl oder Beinstrecker.")),
    FOCUS(Term("Fokus-Muskeln", "Muskeln, die mehr Sätze pro Woche bekommen als der Rest, weil du sie gezielt verbessern willst.")),
    EXPERIENCE(Term("Trainingserfahrung", "Anfänger bekommen einfache, geführte Übungen und etwas weniger Volumen. Fortgeschrittene bekommen freie Grundübungen, mehr Volumen und Wellen-Periodisierung.")),
    TRAINING_MAX(Term("Trainingsmaximum", "Ein etwas vorsichtigeres 1RM, meist rund 90 % deines echten Maximums. Die Prozentangaben im Kraftblock beziehen sich darauf.")),
    TRAINING_LEVEL(Term("Stärke-Level", "Grobe Einordnung deiner Kraft je Muskelgruppe im Verhältnis zum Körpergewicht. Ein Richtwert, kein Wettkampfmaßstab.")),
}
