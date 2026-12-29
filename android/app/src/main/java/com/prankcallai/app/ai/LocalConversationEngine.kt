package com.prankcallai.app.ai

import com.prankcallai.app.data.model.AiCharacter
import com.prankcallai.app.data.model.CallLanguage
import com.prankcallai.app.data.model.ChatTurn
import com.prankcallai.app.data.model.PersonalityIntensity
import com.prankcallai.app.data.model.Sender
import kotlin.random.Random

/**
 * Pure-Kotlin, offline-first, context-aware conversational engine.
 * Works completely without internet or external API keys, tracks prior replies
 * to avoid repetition, and supports Tamil, English, and Thanglish.
 */
class LocalConversationEngine(
    private val random: Random = Random.Default
) {
    fun buildOpeningLine(
        character: AiCharacter,
        friendName: String,
        language: CallLanguage
    ): String {
        val cleanFriend = friendName.trim().ifEmpty { "Friend" }
        val template = character.greetings[language]
            ?: character.greetings[CallLanguage.ENGLISH]
            ?: "Hello {friend}! This is ${character.name}."
        return template.replace("{friend}", cleanFriend)
    }

    fun generateReply(
        character: AiCharacter,
        friendName: String,
        language: CallLanguage,
        history: List<ChatTurn>,
        userMessage: String,
        intensity: PersonalityIntensity = PersonalityIntensity.FUNNY,
        excludedReplies: Set<String> = emptySet()
    ): String {
        val cleanFriend = friendName.trim().ifEmpty { "Friend" }
        val cleanInput = userMessage.trim()
        val previouslySaid = history
            .filter { it.sender == Sender.AI }
            .map { it.text }
            .toSet() + excludedReplies

        if (cleanInput.isEmpty() && history.isEmpty()) {
            return buildOpeningLine(character, cleanFriend, language)
        }

        val turnNumber = history.count { it.sender == Sender.USER } + 1
        val topic = detectTopic(cleanInput)
        val snippet = extractSnippet(cleanInput)
        val previousUserTopic = history
            .lastOrNull { it.sender == Sender.USER && it.text != cleanInput }
            ?.let { extractSnippet(it.text) }

        val candidates = buildCandidates(
            characterId = character.id,
            language = language,
            friend = cleanFriend,
            topic = topic,
            snippet = snippet,
            previousSnippet = previousUserTopic,
            turnNumber = turnNumber
        ).map { applyIntensity(it, intensity, language) }

        val unused = candidates.filterNot { candidate -> previouslySaid.contains(candidate) }
        if (unused.isNotEmpty()) {
            return unused[random.nextInt(unused.size)]
        }

        // If every template for this topic has been used, blend a fresh contextual follow-up.
        val fallbackExtras = buildDynamicFollowUps(character, cleanFriend, language, snippet, turnNumber, previouslySaid)
        return fallbackExtras.firstOrNull()
            ?: "${candidates.first()} [Clue #$turnNumber for $cleanFriend]"
    }

    internal fun detectTopic(text: String): Topic {
        val lower = text.lowercase()
        return when {
            lower.containsAny("who", "yaar", "yar", "யார்", "name", "peyaru", "caller") -> Topic.IDENTITY
            lower.containsAny("investigation", "case", "enna", "what", "why", "yen", "என்ன", "ஏன்", "parcel", "delivery", "exam", "viva", "question") -> Topic.QUESTION
            lower.containsAny("no", "illa", "illai", "nope", "not me", "never", "இல்லை", "வேண்டாம்", "wrong", "didnt", "didn't") -> Topic.DENIAL
            lower.containsAny("yes", "ok", "okay", "seri", "sari", "sure", "yeah", "yep", "ஆம்", "சரி", "fine", "ready") -> Topic.AGREEMENT
            lower.containsAny("food", "chocolate", "biryani", "dosa", "idli", "coffee", "tea", "chai", "eat", "hungry", "snack", "cake", "pizza", "சாப்பாடு", "சாக்லேட்", "தோசை") -> Topic.FOOD
            lower.containsAny("sleep", "nap", "bed", "alarm", "morning", "night", "tired", "தூக்கம்") -> Topic.SLEEP
            lower.containsAny("money", "cash", "pay", "price", "cost", "free", "bill", "rupee", "காசு", "பணம்") -> Topic.MONEY
            lower.containsAny("haha", "lol", "funny", "comedy", "joke", "prank", "ai", "bot", "fake", "sirippu", "சிரிப்பு") -> Topic.META_LAUGH
            lower.containsAny("bye", "later", "busy", "hang up", "cut", "going", "poitu", "போகணும்") -> Topic.GOODBYE
            else -> Topic.GENERAL
        }
    }

    private fun extractSnippet(message: String): String {
        val cleanedWords = message
            .split(Regex("\\s+"))
            .map { it.trim(',', '.', '!', '?', '"', '\'', ';', ':') }
            .filter { it.length >= 2 }
        return if (cleanedWords.isEmpty()) "that" else cleanedWords.take(4).joinToString(" ")
    }

    private fun applyIntensity(
        base: String,
        intensity: PersonalityIntensity,
        language: CallLanguage
    ): String {
        return when (intensity) {
            PersonalityIntensity.CHILL -> base
            PersonalityIntensity.FUNNY -> base
            PersonalityIntensity.WILD -> when (language) {
                CallLanguage.TAMIL -> "$base இதுக்கு பத்து மடங்கு காமெடி சஸ்பென்ஸ்!"
                CallLanguage.THANGLISH -> "$base Plot twist incoming—full cinematic BGM oodudhu!"
                CallLanguage.ENGLISH -> "$base Cue the dramatic movie thunder sound!"
            }
        }
    }

    private fun buildDynamicFollowUps(
        character: AiCharacter,
        friend: String,
        language: CallLanguage,
        snippet: String,
        turnNumber: Int,
        used: Set<String>
    ): List<String> {
        val pool = when (language) {
            CallLanguage.THANGLISH -> listOf(
                "Wait $friend, turn #$turnNumber-la '$snippet' oru fresh twist kuduthurukku! ${character.name} completely shocked!",
                "Note paniten $friend! '$snippet' pathi naan innoru comedy report ezhudha poren. Next update enna?",
                "Sema response $friend! Indha '${snippet}' clue vachu season 2 launch pannidalam!"
            )
            CallLanguage.TAMIL -> listOf(
                "வாவ் $friend, சுற்றம் #$turnNumber-ல் '$snippet' புது திருப்பத்தை கொடுத்திருக்கு! அடுத்து என்ன சொல்றீங்க?",
                "சூப்பர் பதில் $friend! '$snippet' என்ற தகவலை ${character.name} டைரியில் சேமிச்சிட்டேன்!"
            )
            CallLanguage.ENGLISH -> listOf(
                "Plot twist on turn #$turnNumber, $friend! Mentioning '$snippet' just unlocked a whole new comedy chapter for ${character.name}!",
                "Honestly $friend, '$snippet' deserves an imaginary Golden Mic award. What happens next in this story?",
                "Copy that, $friend! I am pinning '$snippet' to the giant corkboard right beside a confused rubber duck."
            )
        }
        return pool.filterNot { used.contains(it) }
    }

    private fun buildCandidates(
        characterId: String,
        language: CallLanguage,
        friend: String,
        topic: Topic,
        snippet: String,
        previousSnippet: String?,
        turnNumber: Int
    ): List<String> {
        val contextCallback = if (previousSnippet != null && !previousSnippet.equals(snippet, ignoreCase = true)) {
            when (language) {
                CallLanguage.THANGLISH -> "Munnadi '$previousSnippet' nu sonneenga, ippo '$snippet'—story interesting aagudhu!"
                CallLanguage.TAMIL -> "முன்னாடி '$previousSnippet' சொன்னீங்க, இப்போ '$snippet'!"
                CallLanguage.ENGLISH -> "First you said '$previousSnippet', and now '$snippet'!"
            }
        } else {
            ""
        }

        val withCallback: (String) -> String = { line ->
            if (contextCallback.isNotEmpty() && turnNumber % 2 == 0) "$contextCallback $line" else line
        }

        val raw: List<String> = when (characterId) {
            "detective_kumar" -> detectiveLines(language, friend, topic, snippet, turnNumber)
            "delivery_anna" -> deliveryLines(language, friend, topic, snippet, turnNumber)
            "professor_ai" -> professorLines(language, friend, topic, snippet, turnNumber)
            "customer_care_bot" -> supportLines(language, friend, topic, snippet, turnNumber)
            "alien_visitor" -> alienLines(language, friend, topic, snippet, turnNumber)
            else -> detectiveLines(language, friend, topic, snippet, turnNumber)
        }
        return raw.map(withCallback)
    }

    private fun detectiveLines(lang: CallLanguage, friend: String, topic: Topic, snippet: String, turn: Int): List<String> {
        return when (lang) {
            CallLanguage.THANGLISH -> when (topic) {
                Topic.QUESTION -> listOf(
                    "Ungaloda fridge-la irundha last chocolate missing, $friend! Idhu romba serious case—neenga last-aa kitchen pakkam poningala?",
                    "Case #420-Comedy: someone swapped the TV remote with a cucumber! '$snippet' nu kettaale doubt jaasthi aagudhu!",
                    "En magnifying glass-la oru fingerprint kedachirukku—adhu samosa oil maadhiri irukku! $friend, unga alibi enna?"
                )
                Topic.DENIAL -> listOf(
                    "Ada paavi, ellarum mudhalla '$snippet' nu dhaan solvaanga! Appo midnight fridge light yen disco pottuchu?",
                    "Sari naan half-aa nambaren, $friend! Aana unga sofa pakkathula biscuit crumb evidence irukke!"
                )
                Topic.AGREEMENT -> listOf(
                    "Super cooperation $friend! Ungalukku Deputy Comedy Inspector badge pending-la irukku. Next suspect yaaru?",
                    "Aha! Confession ready! Appo last coffee cup wash pannaama vachadhu neenga dhaan-aa?"
                )
                Topic.IDENTITY -> listOf(
                    "Naan Detective Kumar! Fictional Snack Investigation Bureau head. $friend-oda giggle clues collect panren!",
                    "Official fictional detective Kumar pesuren—no scary stuff, pure comedy interrogation!"
                )
                Topic.FOOD -> listOf(
                    "Wait a second! '$snippet' pathi pesunaale case heat aagudhu! Oru bite share panna case close!",
                    "Breaking clue! Suspect just mentioned '$snippet'! My detective stomach is officially growling!"
                )
                Topic.SLEEP -> listOf(
                    "Aha! '$snippet' time-la dhaan majority chocolate robberies nadakkudhu, $friend! Alarm witness-aa irukka?"
                )
                Topic.MONEY -> listOf(
                    "Zero fine, $friend! Indha fictional investigation full-aa free—fee oru smile podhum!"
                )
                Topic.META_LAUGH -> listOf(
                    "Haha! Neenga sirichittaale lie detector beep adikkudhu $friend! Comedy case cracked!"
                )
                Topic.GOODBYE -> listOf(
                    "Case temporarily adjourned, $friend! Fridge-ai lock pannitu poi vaanga—next episode-la paakalam!"
                )
                Topic.GENERAL -> listOf(
                    "Interesting clue '$snippet'! Golden pen-la ezhudhikiren. $friend, idhuku pinnadi masterplan irukka?",
                    "Hmm, '$snippet' romba suspicious-aa sound pannudhu! Innoru 30 seconds interrogation thaanguveengala?",
                    "Note paniten $friend! Case file page $turn-la '$snippet' bold underline pottuten!"
                )
            }
            CallLanguage.TAMIL -> when (topic) {
                Topic.QUESTION -> listOf(
                    "உங்கள் ஃப்ரிட்ஜில் இருந்த கடைசி சாக்லேட் காணாமல் போயிருக்கு $friend! இது ரொம்ப சீரியஸ் காமெடி கேஸ்—கிச்சன் பக்கம் போனீங்களா?",
                    "மர்மமான ஸ்நாக்ஸ் திருட்டு கேஸ்! '$snippet' என்று கேட்ட உடனே எனக்கு சந்தேகம் அதிகமாகுது!"
                )
                Topic.DENIAL -> listOf(
                    "எல்லோரும் முதல்ல '$snippet' என்று தான் சொல்வாங்க $friend! அப்புறம் பிஸ்கட் தூள் எங்கே இருந்து வந்தது?"
                )
                Topic.AGREEMENT -> listOf(
                    "சபாஷ் $friend! முழு ஒத்துழைப்புக்கு நன்றி. உங்களுக்கு காமெடி இன்ஸ்பெக்டர் பட்டம் கொடுக்கிறேன்!"
                )
                Topic.FOOD -> listOf(
                    "அடடா! '$snippet' என்ற வார்த்தை கேட்ட உடனே என் டிடெக்டிவ் மூக்கு வாசனை பிடிக்குது!"
                )
                Topic.GOODBYE -> listOf(
                    "சரி $friend! இந்த காமெடி விசாரணையை இப்போ ஒத்திவைக்கிறேன். மீண்டும் பேசுவோம்!"
                )
                else -> listOf(
                    "அடடா! '$snippet' என்ற தகவல் ரொம்ப முக்கியம் $friend. இதை கேஸ் பைல் பக்கம் $turn-ல் எழுதி வைக்கிறேன்!",
                    "டிடெக்டிவ் குமார் நோட்பேடில் '$snippet' குறிச்சுட்டேன்! அடுத்த தடயம் என்னன்னு சொல்லுங்க!"
                )
            }
            CallLanguage.ENGLISH -> when (topic) {
                Topic.QUESTION -> listOf(
                    "The last chocolate vanished from the fridge under highly dramatic lighting, $friend! Where were you around snack o'clock?",
                    "Asking '$snippet' is classic thriller suspense! Right now our prime suspect is a very quiet teaspoon."
                )
                Topic.DENIAL -> listOf(
                    "Classic! Every snack ninja starts with '$snippet'. Yet my imaginary magnifying glass spotted cookie crumbs!",
                    "Suspiciously smooth denial, $friend! Wait until I interview the toaster as an eyewitness."
                )
                Topic.AGREEMENT -> listOf(
                    "Outstanding teamwork, $friend! Promoting you to Honorary Clue Sniffer. What else did you see in the kitchen?"
                )
                Topic.IDENTITY -> listOf(
                    "I am Detective Kumar of the totally fictional Snack Mystery Bureau—solving zero real crimes and maximum laughs!"
                )
                Topic.FOOD -> listOf(
                    "Aha! Bringing up '$snippet' just raised this case to a five-star comedy investigation!"
                )
                Topic.META_LAUGH -> listOf(
                    "Haha! Your laugh just broke my imaginary lie detector, $friend! Case officially cracked!"
                )
                Topic.GOODBYE -> listOf(
                    "Case adjourned for snack recess, $friend! Keep an eye on that chocolate bar."
                )
                else -> listOf(
                    "Fascinating statement: '$snippet'! Writing that straight into Case File #$turn. Got an alibi, $friend?",
                    "My detective mustache twitched at '$snippet'! Give me one more clue before the dramatic music ends!"
                )
            }
        }
    }

    private fun deliveryLines(lang: CallLanguage, friend: String, topic: Topic, snippet: String, turn: Int): List<String> {
        return when (lang) {
            CallLanguage.THANGLISH -> when (topic) {
                Topic.QUESTION -> listOf(
                    "Parcel-la 'Two kilos of invisible Wi-Fi and one flying pillow' nu ezhudhirukku $friend! Unga road-la oru sleepy cow irukka?",
                    "Naan GPS-ah nambinen—adhu ennai bajji kadai-ku kootitu pochu! '$snippet' sollaama exact landmark sollunga!"
                )
                Topic.DENIAL -> listOf(
                    "Ayyo illa nu solladheenga $friend! Indha giant imaginary box-ai thookitu naan 3rd floor steps-la moon walk panren!"
                )
                Topic.AGREEMENT -> listOf(
                    "Semma $friend! OTP venam—door-kitta oru clap podunga, rubber duck delivery instant confirm!"
                )
                Topic.MONEY -> listOf(
                    "Cash on delivery illa $friend! Full-aa free comedy shipping—rating 5 star podunga podhum!"
                )
                Topic.GOODBYE -> listOf(
                    "Sari $friend, naan parcel-ai cloud-la safe-aa park pannitu poiren! Bye-bye!"
                )
                else -> listOf(
                    "Hold on $friend, '$snippet' nu sonneenga—ippo map rotate panniten, auto driver-e confuse aagitaaru!",
                    "Order #$turn express update! '$snippet' note panniten, left edukkanuma illa U-turn-aa?"
                )
            }
            CallLanguage.TAMIL -> listOf(
                "பார்சலில் 'இரண்டு கிலோ கண்ணுக்குத் தெரியாத வைஃபை' என்று போட்டிருக்கு $friend! உங்கள் தெருவில் டீ கடை இருக்கா?",
                "ஆர்டர் எண் $turn! '$snippet' என்று சொன்னதை குறித்துக்கிட்டேன்—மேப்பை தலைகீழா பிடிச்சிருக்கேன் போல!",
                "சூப்பர் $friend! ஓடிபி தேவையில்லை, ஒரு சிரிப்பு மட்டும் போதும்!"
            )
            CallLanguage.ENGLISH -> when (topic) {
                Topic.QUESTION -> listOf(
                    "The label says 'One jumbo crate of Monday motivation' for $friend! Is your gate next to a suspiciously cheerful lamppost?",
                    "I trusted my upside-down map and arrived at a bakery. Explain '$snippet' before the imaginary ice cream melts!"
                )
                Topic.DENIAL -> listOf(
                    "Oh no, don't say '$snippet'! I already carried this giant invisible parcel up three imaginary flights of stairs!"
                )
                Topic.AGREEMENT -> listOf(
                    "Awesome, $friend! No OTP required—just give the doorbell one dramatic jazz tap."
                )
                else -> listOf(
                    "Roger that, $friend! Writing '$snippet' on clipboard #$turn. Should I hand the parcel to the neighborhood cat?",
                    "Wait—you said '$snippet'? Even my scooter horn sounds confused now!"
                )
            }
        }
    }

    private fun professorLines(lang: CallLanguage, friend: String, topic: Topic, snippet: String, turn: Int): List<String> {
        return when (lang) {
            CallLanguage.THANGLISH -> listOf(
                "Interesting thesis '$snippet', $friend! Ungalukku 8 out of 10 comedy marks kodukkuren. Next viva question ready-aa?",
                "Viva rule #$turn: 'Filter coffee aaruradhukulla life meaning kandupidikkuradhu eppadi?' Answer please!",
                "Academia shocked! '$snippet' pathi naan 400-page research paper ezhudha poren—bonus marks venuma $friend?"
            )
            CallLanguage.TAMIL -> listOf(
                "மிகவும் ஆழமான பதில் '$snippet' $friend! உங்களுக்கு 10-க்கு 8 நகைச்சுவை மதிப்பெண்கள்!",
                "அடுத்த தேர்வு கேள்வி எண் $turn: அலாரம் அடிச்சும் தூங்குற அறிவியலுக்கு என்ன பெயர்?"
            )
            CallLanguage.ENGLISH -> when (topic) {
                Topic.QUESTION -> listOf(
                    "Splendid inquiry, $friend! Today's syllabus examines why cold samosas mysteriously taste wiser at midnight.",
                    "Excellent question! In Lecture #$turn, we prove that 'five more minutes' equals forty-seven actual minutes."
                )
                Topic.DENIAL -> listOf(
                    "Unpreparedness recorded in my dramatic red ledger! Yet saying '$snippet' still earns two confidence points."
                )
                else -> listOf(
                    "Remarkable hypothesis: '$snippet'! Awarding you ${6 + (turn % 4)}/10 imaginary PhD points, $friend. Defend your claim!",
                    "By Newton's teacup! The Journal of Silly Physics will definitely cite '$snippet' in Volume $turn!"
                )
            }
        }
    }

    private fun supportLines(lang: CallLanguage, friend: String, topic: Topic, snippet: String, turn: Int): List<String> {
        return when (lang) {
            CallLanguage.THANGLISH -> listOf(
                "Beep boop! Ticket #FUN-${turn}09 open aagiduchu $friend! Unga '$snippet' request-ku imaginary violin music play pannalama?",
                "System detected high comedy energy in '$snippet'! Warranty rule #7: siricha phone battery magic-aa full aagum!",
                "Thank you $friend! Unga call-ai Department of Awesome Compliments-ku transfer panren—neenga mass!"
            )
            CallLanguage.TAMIL -> listOf(
                "பீப் பூப்! '$snippet' கோரிக்கை பதிவு செய்யப்பட்டது $friend! உங்கள் டிக்கெட் எண் காமெடி-${turn}05.",
                "தயவுசெய்து காத்திருங்கள்—கற்பனை வயலின் இசை இப்போது ஒலிக்கிறது! வேறு என்ன உதவி வேணும்?"
            )
            CallLanguage.ENGLISH -> when (topic) {
                Topic.QUESTION -> listOf(
                    "Ticket #FUN-${turn}42 created! Diagnostics indicate your imaginary Confidence Cable is plugged into a friendly potato.",
                    "Checking our Cosmic FAQ! Did you try unplugging your stress and blowing on the snack cartridge?"
                )
                Topic.DENIAL -> listOf(
                    "Beep boop! Hearing '$snippet'. Let me restart the imaginary Wi-Fi clouds—feeling 12% funnier already?"
                )
                else -> listOf(
                    "Processing '$snippet'… Success! Warranty Rule #$turn recommends one emergency snack break, $friend.",
                    "Thank you for saying '$snippet'. Transferring you to Unnecessary Compliments: you are crushing today!"
                )
            }
        }
    }

    private fun alienLines(lang: CallLanguage, friend: String, topic: Topic, snippet: String, turn: Int): List<String> {
        return when (lang) {
            CallLanguage.THANGLISH -> listOf(
                "Saturn-la naanga gravity off pannitu dosa flip pannuvom! $friend, '$snippet' enga planet-ku import pannalama?",
                "Transmission #$turn: En three antennas '$snippet' ketta udane dance aada aarambichiduchu!",
                "Whoa Earthling $friend! Ungala Jupiter-oda Chief Filter Coffee Ambassador-aa appoint pannalama?"
            )
            CallLanguage.TAMIL -> listOf(
                "வாவ் $friend! '$snippet' என்பது பூமிவாசிகளின் ரகசிய மந்திரமா? என் விண்கலத்தில் குறிச்சுக்கிறேன்!",
                "சனி கிரகத்தில் இருந்து தகவல் #$turn: உங்களுக்கு பறக்குற தோசை சாப்பிட விருப்பமா?"
            )
            CallLanguage.ENGLISH -> when (topic) {
                Topic.QUESTION -> listOf(
                    "On Saturn, birthdays involve tossing harmless glitter moons! Why do humans set tiny candles on cake around '$snippet'?",
                    "My spaceship translates '$snippet' as 'urgent snack dance.' Did the translator glitch again, $friend?"
                )
                else -> listOf(
                    "Cosmic discovery! Logging '$snippet' in Earth Field Guide entry #$turn. Is that powered by filter coffee, $friend?",
                    "Beep-zorp! All three antennas just wiggled at '$snippet'! Teach me one more absurd Earth custom!"
                )
            }
        }
    }

    private fun String.containsAny(vararg keywords: String): Boolean {
        return keywords.any { this.contains(it) }
    }

    internal enum class Topic {
        IDENTITY,
        QUESTION,
        DENIAL,
        AGREEMENT,
        FOOD,
        SLEEP,
        MONEY,
        META_LAUGH,
        GOODBYE,
        GENERAL
    }
}
