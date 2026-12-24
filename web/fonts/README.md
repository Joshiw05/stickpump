Ersatzschriften für Zeichen, die die eingebaute Schrift der Web-App nicht kennt. Ohne sie lädt Compose sie von Google nach, das verbietet die Sicherheitsregel der App.

- `symbols.ttf`: Pfeile, Haken, griechische und kyrillische Buchstaben aus DejaVu Sans, erzeugt mit
  `pyftsubset DejaVuSans.ttf --unicodes="U+0250-1EFF,U+2000-2BFF" --layout-features= --no-hinting`
- `emoji.ttf`: einfarbige Emojis für Notizen aus Noto Emoji (Gewicht 400), ohne die Zeichen aus `symbols.ttf`
- `circled.ttf`: Zeichen im Kreis (ⓘ) aus Noto Sans Symbols (Gewicht 400), `--unicodes="U+2460-24FF"`
