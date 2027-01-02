package dev.patrickgold.florisboard.dictate.typing

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CzechSuggestionsTest {
    private val words = CzechSuggestions(mapOf(
        "byt" to 186, "být" to 225, "musím" to 216, "koupit" to 189,
        "rada" to 180, "řada" to 175, "ráda" to 207, "pošli" to 178,
        "příliš" to 202, "potřeba" to 185, "potřebuji" to 198,
        "potřebuju" to 204, "potřeb" to 151, "potřebujeme" to 200,
    ))

    private fun offer(w: String, prev: String? = null, limit: Int = 3) =
        words.suggest(w, prev, limit) { if (it == "musím být") 51L else 0L }

    @Test
    fun keepsRealSpellingsUnlessContextFavoursAnotherForm() {
        assertEquals("byt", offer("byt").first())
        assertEquals("byt", offer("byt", "koupit").first())
        assertEquals("být", offer("byt", "musím").first())
        assertEquals("být", offer("byt", "musim").first())
        assertEquals(listOf("rada", "ráda", "řada"), offer("rada"))
        assertEquals("byt", words.suggest("byt", "x", 3) { if (it == "x být") 1L else 0L }.first())
    }

    @Test
    fun findsAccentedPrefixesWithoutDiscardingExplicitMarks() {
        val suggestions = offer("potreb")
        assertTrue("potřebuji" in suggestions && "potřeba" in suggestions)
        assertEquals(listOf("pošli"), offer("Posli"))
        assertEquals("příliš", offer("přili").first())
        assertTrue(offer("ráda").isEmpty())
        assertTrue(offer("rádá").isEmpty())
    }

    @Test
    fun aWholeWordComesBeforeItsCompletionsUnlessItIsRare() {
        val forms = CzechSuggestions(mapOf("musí" to 205, "musím" to 216))
        assertEquals(listOf("musí", "musím"), forms.suggest("musi", null, 3) { 0L })
        assertEquals("potřebuji", offer("potreb").first())
    }

    @Test
    fun aWordTaughtWithoutItsAccentsDoesNotEndTheCzechSuggestions() {
        // Space keeps `posli` as typed, and the second time the keyboard has learned it.
        assertEquals(
            listOf("pošli", "poslíček", "posli", "poslíčka", "poli"),
            CzechSuggestions.order(
                forms = listOf("pošli", "poslíček", "poslíčka"), strip = listOf("posli", "poli"),
                first = emptySet(), keep = setOf("posli"), limit = 8,
            ),
        )
    }

    @Test
    fun theUsersOwnWordsStayInTheStrip() {
        val forms = List(8) { "pět$it" }
        // Eight Czech spellings would fill the strip and push a name out of it.
        assertEquals(
            listOf("pět0", "pět1", "petřík", "pět2"),
            CzechSuggestions.order(forms, listOf("petřík", "pet"), first = emptySet(), keep = setOf("petřík"), limit = 4),
        )
        // What the user stored behind a shortcut goes on leading, and nothing is listed twice.
        assertEquals(
            listOf("petr@example.com", "pět0", "pět1", "pět2"),
            CzechSuggestions.order(
                forms, listOf("petr@example.com", "pět1"), first = setOf("petr@example.com"), keep = setOf("pět1"), limit = 4,
            ),
        )
    }

    @Test
    fun aStripWithoutOwnWordsPutsTheCzechSpellingsFirst() {
        assertEquals(
            listOf("příliš", "přílišné", "prilis"),
            CzechSuggestions.order(
                listOf("příliš", "přílišné"), listOf("prilis"), first = emptySet(), keep = emptySet(), limit = 8,
            ),
        )
    }

    @Test
    fun aWordInCapitalsGetsItsAccentsToo() {
        // Without them the normal strip takes over, and there Space turns POSLI into POLI.
        assertEquals(listOf("pošli"), offer("POSLI"))
        assertTrue(offer("PosLI").isEmpty())
    }

    @Test
    fun respectsBoundsAndLeavesAcronymsAndMixedCaseAlone() {
        for (x in listOf("USA", "EU", "follow-up", "eMail", "a@b", "a1b", "a", "", "a".repeat(90))) {
            assertFalse(CzechSuggestions.accepts(x))
        }
        assertEquals(listOf("rada"), offer("rada", limit = 1))
        assertTrue(offer("rada", limit = 0).isEmpty())
        assertTrue(CzechSuggestions(emptyMap()).suggest("byt", null, 3) { 0L }.isEmpty())
    }
}
