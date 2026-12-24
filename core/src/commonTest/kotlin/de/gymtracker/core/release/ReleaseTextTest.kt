package de.gymtracker.core.release

import kotlin.test.Test
import kotlin.test.assertEquals

class ReleaseTextTest {
    @Test fun headingBulletAndSpansLoseTheirMarkers() {
        val lines = ReleaseText.parse("### Änderungen\n\n**Wichtig:** neue ID `de.x`.\n- **iPhone:** unter [app](https://app.stickpump.de), offline\n\n---\n\n- **Kanal:** Beta")
        assertEquals(
            listOf(
                ReleaseLine(listOf(ReleaseSpan("Änderungen")), heading = true),
                ReleaseLine(listOf(ReleaseSpan("Wichtig:", bold = true), ReleaseSpan(" neue ID "), ReleaseSpan("de.x"), ReleaseSpan("."))),
                ReleaseLine(
                    listOf(ReleaseSpan("iPhone:", bold = true), ReleaseSpan(" unter "), ReleaseSpan("app", url = "https://app.stickpump.de"), ReleaseSpan(", offline")),
                    bullet = true,
                ),
            ),
            lines,
        )
    }

    @Test fun linkInsideBoldAndWindowsLineEndings() {
        assertEquals(
            listOf(ReleaseLine(listOf(ReleaseSpan("Neu ", bold = true), ReleaseSpan("hier", bold = true, url = "https://a.de")))),
            ReleaseText.parse("**Neu [hier](https://a.de)**\r\n\r\n---\r\nRest"),
        )
    }

    @Test fun otherLinkTargetsAndUnclosedMarkersStayPlainText() {
        assertEquals(listOf(ReleaseLine(listOf(ReleaseSpan("x")))), ReleaseText.parse("[x](intent:evil)"))
        assertEquals(listOf(ReleaseLine(listOf(ReleaseSpan("2 ** 3 und [offen")))), ReleaseText.parse("2 ** 3 und [offen"))
        assertEquals(emptyList(), ReleaseText.parse(""))
    }
}
