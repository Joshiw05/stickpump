package de.gymtracker.core.i18n

import de.gymtracker.core.catalog.ExerciseGrouping
import de.gymtracker.core.workout.NumberInput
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

    @Test fun inputFormattersFollowTheLanguage() {
        AppLocale.language = AppLanguage.DE
        assertEquals("1.634", NumberInput.formatGrouped(1634))
        assertEquals("2,3", NumberInput.formatDecimals(2.25, 1))
        AppLocale.language = AppLanguage.EN
        try {
            assertEquals("1,634", NumberInput.formatGrouped(1634))
            assertEquals("-2,230", NumberInput.formatGrouped(-2230))
            assertEquals("2.3", NumberInput.formatDecimals(2.25, 1))
        } finally {
            AppLocale.language = AppLanguage.DE
        }
    }

    @Test fun variantLabelsAreOnlyTranslatedForDisplay() {
        AppLocale.language = AppLanguage.DE
        assertEquals("Einarmig · Kurzhantel", ExerciseGrouping.displayLabel("Einarmig · Kurzhantel"))
        AppLocale.language = AppLanguage.EN
        try {
            assertEquals("Single-arm · Dumbbell", ExerciseGrouping.displayLabel("Einarmig · Kurzhantel"))
            assertEquals("Hoist · Default", ExerciseGrouping.displayLabel("Hoist · Standard"))
        } finally {
            AppLocale.language = AppLanguage.DE
        }
    }

    @Test
    fun countsUseSingularForOne() {
        assertEquals("1 Übung", exercisesText(1))
        assertEquals("0 Übungen", exercisesText(0))
        assertEquals("3 Sätze", setsText(3))
    }
}
