# Stickpump auf dem iPhone installieren (Sideloading)

Noch nie auf einem echten iPhone ausprobiert. Vorher im Android-Teil eine Sicherung erstellen, sie lässt sich unter iOS wiederherstellen.

1. SideStore oder AltStore nach deren Anleitung auf dem iPhone einrichten (sidestore.io, altstore.io). Dafür braucht es einmalig einen Computer und eine Apple-ID.
2. Auf GitHub unter "Actions" den letzten grünen Lauf von "CI" öffnen, das Artefakt `ios` laden und entpacken.
3. `Stickpump-unsigned.ipa` auf das iPhone bringen und in SideStore oder AltStore über das Plus öffnen. Die App wird dabei mit deiner Apple-ID signiert.
4. Falls iOS nachfragt: Einstellungen > Allgemein > VPN und Geräteverwaltung > der Apple-ID vertrauen. Unter Einstellungen > Datenschutz und Sicherheit den Entwicklermodus einschalten.

Mit einer kostenlosen Apple-ID gilt die Signatur 7 Tage und muss danach in SideStore oder AltStore erneuert werden. Die Daten bleiben dabei erhalten.
Höchstens drei so installierte Apps sind gleichzeitig möglich. Apple Health geht mit einer kostenlosen Apple-ID nicht.
