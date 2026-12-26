# Nur verkleinern, nicht umbenennen: Der Quellcode ist offen, und Fehlermeldungen (simpleName) sowie Stacktraces bleiben lesbar.
-dontobfuscate

# LiteRT-LM (Foto-Erkennung): Der native Code ruft diese Klassen und Methoden über ihre Namen auf. Die Bibliothek bringt keine eigenen Regeln mit.
-keep class com.google.ai.edge.litertlm.** { *; }
-keep class com.google.ai.edge.litert.** { *; }
