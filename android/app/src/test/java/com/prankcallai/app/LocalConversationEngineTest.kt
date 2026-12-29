package com.prankcallai.app

import com.prankcallai.app.ai.CharacterCatalog
import com.prankcallai.app.ai.LocalConversationEngine
import com.prankcallai.app.data.model.CallLanguage
import com.prankcallai.app.data.model.ChatTurn
import com.prankcallai.app.data.model.PersonalityIntensity
import com.prankcallai.app.data.model.PrankCallConfig
import com.prankcallai.app.data.model.Sender
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalConversationEngineTest {

    private val engine = LocalConversationEngine()

    @Test
    fun catalogContainsAllSixRequiredCharacters() {
        val names = CharacterCatalog.allCharacters.map { it.name }.toSet()
        assertEquals(6, names.size)
        assertTrue("Detective Kumar" in names)
        assertTrue("Delivery Anna" in names)
        assertTrue("Professor AI" in names)
        assertTrue("Customer Care Bot" in names)
        assertTrue("Alien Visitor" in names)
        assertTrue("Random Character" in names)
    }

    @Test
    fun randomCharacterResolvesToConcretePersona() {
        val resolved = CharacterCatalog.resolveForCall("random_character")
        assertFalse(resolved.isRandomPicker)
    }

    @Test
    fun openingGreetingAlwaysDisclosesPrankCallAi() {
        val detective = CharacterCatalog.findById("detective_kumar")
        val opening = engine.buildOpeningLine(detective, "Mosh", CallLanguage.THANGLISH)
        assertTrue(opening.contains("PrankCall AI"))
        assertTrue(opening.contains("Detective Kumar"))
        assertTrue(opening.contains("Mosh"))
    }

    @Test
    fun phoneValidationEnforcesE164Format() {
        val valid = PrankCallConfig(countryCode = "+91", localPhoneNumber = "98765 43210")
        assertTrue(valid.isPhoneValid())
        assertEquals("+919876543210", valid.fullE164Number)

        val invalid = PrankCallConfig(countryCode = "+91", localPhoneNumber = "123")
        assertFalse(invalid.isPhoneValid())
    }

    @Test
    fun consecutiveRepliesDoNotRepeatForSameInput() {
        val detective = CharacterCatalog.findById("detective_kumar")
        val history = mutableListOf<ChatTurn>()
        val seen = mutableSetOf<String>()

        repeat(4) {
            val reply = engine.generateReply(
                character = detective,
                friendName = "Mosh",
                language = CallLanguage.THANGLISH,
                history = history,
                userMessage = "Enna investigation?",
                intensity = PersonalityIntensity.FUNNY
            )
            assertTrue("Expected unique reply but repeated: $reply", seen.add(reply))
            history.add(ChatTurn(sender = Sender.USER, text = "Enna investigation?"))
            history.add(ChatTurn(sender = Sender.AI, text = reply))
        }
    }

    @Test
    fun tamilAndEnglishLanguagesReturnLocalizedResponses() {
        val alien = CharacterCatalog.findById("alien_visitor")
        val tamilOpening = engine.buildOpeningLine(alien, "Arun", CallLanguage.TAMIL)
        val englishOpening = engine.buildOpeningLine(alien, "Arun", CallLanguage.ENGLISH)

        assertTrue(tamilOpening.contains("Arun"))
        assertTrue(tamilOpening.any { it in '\u0B80'..'\u0BFF' })
        assertTrue(englishOpening.contains("PrankCall AI"))
    }

    @Test
    fun retryExcludesPreviousResponse() {
        val delivery = CharacterCatalog.findById("delivery_anna")
        val first = engine.generateReply(
            character = delivery,
            friendName = "Priya",
            language = CallLanguage.ENGLISH,
            history = emptyList(),
            userMessage = "Who is calling?",
            intensity = PersonalityIntensity.WILD
        )
        val retried = engine.generateReply(
            character = delivery,
            friendName = "Priya",
            language = CallLanguage.ENGLISH,
            history = emptyList(),
            userMessage = "Who is calling?",
            intensity = PersonalityIntensity.WILD,
            excludedReplies = setOf(first)
        )
        assertNotEquals(first, retried)
    }
}
