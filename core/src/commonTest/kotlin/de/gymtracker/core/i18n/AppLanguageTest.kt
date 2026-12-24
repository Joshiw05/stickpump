package de.gymtracker.core.i18n

import kotlin.test.Test
import kotlin.test.assertEquals

class AppLanguageTest {
    @Test fun tagsMapToLanguages() {
        assertEquals(AppLanguage.EN, AppLanguage.fromTag("en-US"))
        assertEquals(AppLanguage.EN, AppLanguage.fromTag("EN"))
        assertEquals(AppLanguage.DE, AppLanguage.fromTag("de_DE"))
        assertEquals(AppLanguage.DE, AppLanguage.fromTag("fr"))
        assertEquals(AppLanguage.DE, AppLanguage.fromTag(null))
    }

    @Test fun numbersAndTextsFollowTheLanguage() {
        AppLocale.language = AppLanguage.DE
        assertEquals("82,5", "82.5".localDecimal())
        assertEquals("7.234", 7234.groupedThousands())
        assertEquals("Hallo", tr("Hallo", "Hello"))
        AppLocale.language = AppLanguage.EN
        try {
            assertEquals("82.5", "82.5".localDecimal())
            assertEquals("7,234", 7234.groupedThousands())
            assertEquals("-1,000", (-1000).groupedThousands())
            assertEquals("Hello", tr("Hallo", "Hello"))
        } finally {
            AppLocale.language = AppLanguage.DE
        }
    }
}
