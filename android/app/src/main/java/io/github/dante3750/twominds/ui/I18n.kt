package io.github.dante3750.twominds.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Hindi for the whole app without touching every screen: text is translated where it is drawn (Txt, fields,
 * notifications, share text). Exact lines are looked up in [HI]; lines built from names and numbers match a
 * pattern in [TEMPLATES] ({0}, {1} … are the changing parts, and those parts are translated too).
 * Anything not listed simply stays in English. Question and answer text is drawn with raw = true and never
 * goes through here.
 */
object Lang {
    var lang by mutableStateOf("en")
    val hi get() = lang == "hi"
    val ml get() = lang == "ml"
    private var loaded = false
    fun init(ctx: Context) {
        if (loaded) return; loaded = true
        val p = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)
        lang = p.getString("lang", null) ?: java.util.Locale.getDefault().language.let { if (it == "hi" || it == "ml") it else "en" }
    }
    fun set(ctx: Context, l: String) {
        lang = l; ctx.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().putString("lang", l).apply()
    }
}

fun tr(s: String): String {
    if (Lang.lang == "en" || s.isBlank()) return s
    val table = if (Lang.ml) ML else HI
    table[s]?.let { return it }
    val t = s.trim()
    if (t != s) table[t]?.let { return s.replace(t, it) }
    val dot = '·' in s
    for ((re, out, hasDot) in if (Lang.ml) COMPILED_ML else COMPILED) {
        if (dot && !hasDot) continue   // let "{0} · {1}" split it first
        val m = re.matchEntire(s) ?: continue
        var o = out
        m.groupValues.drop(1).forEachIndexed { i, g -> o = o.replace("{$i}", tr(g)) }
        return o
    }
    return s
}

private val COMPILED: List<Triple<Regex, String, Boolean>> by lazy { compile(TEMPLATES) }
private val COMPILED_ML: List<Triple<Regex, String, Boolean>> by lazy { compile(TEMPLATES_ML) }

private fun compile(list: List<Pair<String, String>>): List<Triple<Regex, String, Boolean>> =
    list.map { (en, hi) ->
        val parts = Regex("\\{\\d\\}").split(en).map { Regex.escape(it) }
        val idx = Regex("\\{(\\d)\\}").findAll(en).map { it.groupValues[1].toInt() }.toList()
        // groups come out in the English order; rename {n} in the Hindi to the group's position
        var h = hi
        idx.forEachIndexed { pos, n -> h = h.replace("{$n}", "{#$pos}") }
        h = h.replace("{#", "{")
        Triple(Regex(parts.joinToString("(.+?)")), h, '·' in en)
    }

val HI: Map<String, String> = HI_MORE + mapOf(
    // tabs, common
    "Play" to "खेलें", "Topics" to "टॉपिक", "Friends" to "दोस्त", "Profile" to "प्रोफ़ाइल", "Home" to "होम",
    "Back" to "वापस", "Cancel" to "रद्द करें", "Done" to "हो गया", "Save" to "सेव करें", "Open" to "खोलें", "See" to "देखें",
    "See all" to "सब देखें", "Start" to "शुरू करें", "Continue" to "आगे बढ़ें", "Add" to "जोड़ें", "Accept" to "मंज़ूर करें",
    "Decline" to "मना करें", "Join now" to "अभी जुड़ें", "Not now" to "अभी नहीं", "Loading…" to "लोड हो रहा है…",
    "Saving…" to "सेव हो रहा है…", "Something went wrong" to "कुछ गड़बड़ हो गई", "On" to "चालू", "Off" to "बंद",
    "None" to "कोई नहीं", "All" to "सभी", "Less" to "कम", "You" to "आप", "VS" to "VS", "NEW" to "नया", "Quit" to "छोड़ें",
    "Two Minds" to "Two Minds", "Send with" to "इससे भेजें", "Mixed Bag" to "मिला-जुला", "Daily Duel" to "डेली मुकाबला",
    "A friend" to "एक दोस्त", "Everyone" to "सभी", "Anyone" to "कोई भी",

    // sign in
    "Head-to-head trivia. Same question, ten seconds, the fastest right answer wins." to "आमने-सामने क्विज़। एक ही सवाल, दस सेकंड, सबसे तेज़ सही जवाब जीतता है।",
    "Your email" to "आपका ईमेल", "Password" to "पासवर्ड", "8+ characters for a new account" to "नए अकाउंट के लिए 8+ अक्षर",
    "New here? This creates your account. Already have one? This signs you in." to "नए हैं? इससे आपका अकाउंट बन जाएगा। पहले से अकाउंट है? इससे आप साइन इन हो जाएँगे।",
    "Forgot password?" to "पासवर्ड भूल गए?",
    "Type your email first, then tap Forgot password." to "पहले अपना ईमेल लिखें, फिर ‘पासवर्ड भूल गए?’ दबाएँ।",
    "We emailed you a link to set a new password. Open it, choose a new password, then sign in here." to "हमने नया पासवर्ड बनाने का लिंक ईमेल किया है। उसे खोलें, नया पासवर्ड चुनें, फिर यहाँ साइन इन करें।",
    "Your account keeps your friends, levels and history on any phone." to "आपके अकाउंट में आपके दोस्त, लेवल और पुराने मैच किसी भी फ़ोन पर रहते हैं।",
    "What should we call you?" to "हम आपको क्या बुलाएँ?", "Username" to "यूज़रनेम", "@username" to "@username",
    "Friends find you by this. 3 to 16 letters, numbers or _." to "दोस्त आपको इसी से ढूँढेंगे। 3 से 16 अक्षर, नंबर या _।",
    "Your colour" to "आपका रंग", "Start playing" to "खेलना शुरू करें",
    "This email isn't confirmed yet. Open the link in the email we sent, then tap Continue again." to "यह ईमेल अभी कन्फ़र्म नहीं है। हमारे भेजे ईमेल का लिंक खोलें, फिर दोबारा ‘आगे बढ़ें’ दबाएँ।",
    "Wrong password for this email (new accounts need at least 8 characters)." to "इस ईमेल का पासवर्ड गलत है (नए अकाउंट के लिए कम से कम 8 अक्षर चाहिए)।",
    "Wrong password for this email." to "इस ईमेल का पासवर्ड गलत है।",
    "Wrong password for this email. If this is a new account, too many people signed up just now, so try again in an hour." to "इस ईमेल का पासवर्ड गलत है। अगर यह नया अकाउंट है, तो अभी बहुत लोगों ने साइन अप किया है, एक घंटे बाद फिर कोशिश करें।",
    "Account created! Tap the link in the email we just sent (a web page opening is fine), then come back here and tap Continue again." to "अकाउंट बन गया! अभी भेजे ईमेल का लिंक दबाएँ (वेब पेज खुले तो कोई बात नहीं), फिर यहाँ लौटकर दोबारा ‘आगे बढ़ें’ दबाएँ।",
    "That sign-in link has expired. Ask for a new one." to "यह साइन-इन लिंक पुराना हो गया है। नया लिंक मँगाएँ।",
    "This build isn't connected to the game server yet." to "यह वर्ज़न अभी गेम सर्वर से जुड़ा नहीं है।",
    "Can't reach the server. Check your internet." to "सर्वर से कनेक्ट नहीं हो पा रहा। अपना इंटरनेट देखें।",
    "Use a password of at least 6 characters." to "कम से कम 6 अक्षरों का पासवर्ड रखें।",
    "Too many emails sent from the app just now. Try again in an hour." to "अभी ऐप से बहुत ईमेल भेजे गए हैं। एक घंटे बाद फिर कोशिश करें।",
    "That code didn't work. Check the newest email, or ask for a new code." to "यह कोड काम नहीं किया। सबसे नया ईमेल देखें या नया कोड मँगाएँ।",
    "Language" to "भाषा", "Continue with Google" to "Google से आगे बढ़ें", "or with email" to "या ईमेल से",
    "No Google account on this phone. Add one in Settings, or use email." to "इस फ़ोन में कोई Google अकाउंट नहीं है। सेटिंग्स में जोड़ें या ईमेल से साइन इन करें।",
    "Google sign-in didn't work here. Use email instead." to "यहाँ Google साइन-इन नहीं चला। ईमेल से साइन इन करें।",
    "Check your email" to "अपना ईमेल देखें", "6-digit code" to "6 अंकों का कोड", "Confirm" to "कन्फ़र्म करें",
    "Send a new code" to "नया कोड भेजें", "Change email" to "ईमेल बदलें", "Can't find it? Check spam. It comes from Two Minds." to "नहीं मिला? स्पैम फ़ोल्डर देखें। ईमेल Two Minds से आता है।",
    "New code sent. Use the newest email." to "नया कोड भेज दिया। सबसे नए ईमेल वाला कोड डालें।", "Set a new password" to "नया पासवर्ड बनाएँ",
    "New password (8+ characters)" to "नया पासवर्ड (8+ अक्षर)", "Save and sign in" to "सेव करें और साइन इन करें",
    "That code is wrong or has expired. Check the newest email, or tap Send a new code." to "यह कोड गलत है या पुराना हो गया है। सबसे नया ईमेल देखें, या ‘नया कोड भेजें’ दबाएँ।",
    "Use a password of at least 8 characters." to "कम से कम 8 अक्षरों का पासवर्ड रखें।",

    // home
    "Match history" to "मैच हिस्ट्री", "Your profile" to "आपकी प्रोफ़ाइल", "Start a streak" to "स्ट्रीक शुरू करें",
    "Tap to answer" to "जवाब देने के लिए दबाएँ", "Quick match on…" to "क्विक मैच, किस पर…", "Play live with…" to "लाइव खेलें, किसके साथ…",
    "Challenge on…" to "चैलेंज, किस पर…", "Practice on…" to "प्रैक्टिस, किस पर…", "Couple" to "कपल",
    "From this week's news" to "इस हफ़्ते की खबरों से", "Same 7 for everyone today" to "आज सबके लिए वही 7 सवाल",
    "Open couple corner" to "कपल कॉर्नर खोलें", "Your topics" to "आपके टॉपिक", "Popular topics" to "लोकप्रिय टॉपिक",
    "Recent matches" to "हाल के मैच", "⚡ QUICK MATCH" to "⚡ क्विक मैच", "Find an opponent" to "विरोधी ढूँढें",
    "Pick a topic. Anyone playing it right now gets matched with you." to "टॉपिक चुनें। अभी उसे खेल रहे किसी भी खिलाड़ी से आपका मैच होगा।",
    "Any topic" to "कोई भी टॉपिक",

    // topics
    "Knowledge" to "ज्ञान", "Pop culture" to "पॉप कल्चर", "World" to "दुनिया", "Sports & games" to "खेल और गेम्स",
    "Search topics" to "टॉपिक खोजें", "Loading topics…" to "टॉपिक लोड हो रहे हैं…",
    "7 rounds · last one counts double" to "7 राउंड · आखिरी राउंड के अंक दोगुने", "Fresh questions from the news every week" to "हर हफ़्ते खबरों से नए सवाल",
    "Quick match with anyone playing now" to "अभी खेल रहे किसी से भी क्विक मैच", "With a friend" to "दोस्त के साथ", "They play later" to "वे बाद में खेलेंगे",
    "Challenge a friend" to "दोस्त को चैलेंज करें", "Lands in their inbox" to "उनके इनबॉक्स में पहुँचेगा", "Challenge…" to "चैलेंज…",
    "Leaderboard" to "लीडरबोर्ड", "Nobody yet. Be the first on the board." to "अभी कोई नहीं। बोर्ड पर पहले आप आइए।", "(you)" to "(आप)",
    "General Knowledge" to "सामान्य ज्ञान", "Brain Teasers" to "दिमागी पहेलियाँ", "History" to "इतिहास", "Science" to "विज्ञान",
    "Space" to "अंतरिक्ष", "Animals" to "जानवर", "Tech & Internet" to "टेक और इंटरनेट", "Bollywood" to "बॉलीवुड",
    "Hollywood" to "हॉलीवुड", "Music" to "संगीत", "Love & Romance" to "प्यार और रोमांस", "Geography" to "भूगोल",
    "Capitals & Flags" to "राजधानियाँ और झंडे", "India" to "भारत", "Food & Drink" to "खाना-पीना", "Cricket" to "क्रिकेट",
    "Sports" to "खेल", "Video Games" to "वीडियो गेम्स", "Emoji Guess" to "इमोजी पहचानो", "Flags" to "झंडे",
    "Mythology" to "पौराणिक कथाएँ", "Books" to "किताबें", "TV Shows" to "टीवी शो", "Art & Culture" to "कला और संस्कृति",
    "Current Affairs" to "करंट अफ़ेयर्स",

    // match
    "Practice" to "प्रैक्टिस", "Live" to "लाइव", "Quick match" to "क्विक मैच", "Challenge" to "चैलेंज", "Daily" to "डेली",
    "Press back again to quit" to "छोड़ने के लिए फिर से बैक दबाएँ", "First match" to "पहला मैच", "Tap again to quit" to "छोड़ने के लिए फिर दबाएँ",
    "same for all" to "सबके लिए एक जैसा", "plays your link" to "आपका लिंक खेलेगा", "BONUS ROUND · ×2" to "बोनस राउंड · ×2",
    "NEW THIS WEEK" to "इस हफ़्ते नया", "Waiting for the final score…" to "फ़ाइनल स्कोर का इंतज़ार…", "Adding up…" to "जोड़ रहे हैं…",
    "Same 7 questions for all" to "सबके लिए वही 7 सवाल", "Whoever opens your link" to "जो भी आपका लिंक खोले",
    "Easy" to "आसान", "Normal" to "सामान्य", "Hard" to "कठिन", "BONUS ROUND" to "बोनस राउंड",
    "WON" to "जीते", "LOST" to "हारे", "DRAW" to "बराबरी", "PLAYED" to "खेले",
    "Today's score is already in. This one is practice" to "आज का स्कोर पहले ही जुड़ चुका है। यह प्रैक्टिस है",
    "Add a friend first: share your code from the Friends tab." to "पहले कोई दोस्त जोड़ें: दोस्त टैब से अपना कोड शेयर करें।",
    "Go to Friends" to "दोस्त टैब पर जाएँ",

    // results
    "Waiting for the other score…" to "दूसरे स्कोर का इंतज़ार…", "Practice done" to "प्रैक्टिस पूरी", "Daily Duel done" to "डेली मुकाबला पूरा",
    "Challenge ready" to "चैलेंज तैयार", "You win!" to "आप जीत गए!", "It's a draw!" to "मुकाबला बराबर!", "Daily practice" to "डेली प्रैक्टिस",
    "Practice: no XP. Today's Daily score is already in." to "प्रैक्टिस: कोई XP नहीं। आज का डेली स्कोर पहले ही जुड़ चुका है।",
    "Who played it" to "किसने खेला", "Send it to someone" to "किसी को भेजें",
    "Anyone with the link plays the same 7 questions. Their score shows up here." to "लिंक वाला कोई भी वही 7 सवाल खेलेगा। उसका स्कोर यहाँ दिखेगा।",
    "Send the challenge" to "चैलेंज भेजें", "Rematch" to "फिर से खेलें", "Challenge back" to "पलटकर चैलेंज करें", "Share this result" to "यह नतीजा शेयर करें",
    "Better luck next time 😘" to "अगली बार किस्मत साथ दे 😘", "You're too smart ❤️" to "आप बहुत स्मार्ट हो ❤️", "Same brain ❤️" to "एक जैसा दिमाग ❤️",
    "Note sent ❤️" to "नोट भेज दिया ❤️", "Write my own in Couple corner" to "कपल कॉर्नर में अपना लिखूँ", "See every round" to "हर राउंड देखें",
    "LEVEL UP" to "लेवल अप",

    // friends
    "Request sent" to "रिक्वेस्ट भेज दी", "You are friends now!" to "अब आप दोस्त हैं!", "Already friends" to "पहले से दोस्त हैं",
    "Request already sent" to "रिक्वेस्ट पहले ही भेजी जा चुकी है", "That's you!" to "यह तो आप हैं!",
    "No player with that username or code" to "इस यूज़रनेम या कोड का कोई खिलाड़ी नहीं", "Copy friend code" to "फ़्रेंड कोड कॉपी करें",
    "Friend code copied" to "फ़्रेंड कोड कॉपी हो गया", "Invite a friend" to "दोस्त को बुलाएँ", "Username or friend code" to "यूज़रनेम या फ़्रेंड कोड",
    "Friend requests" to "फ़्रेंड रिक्वेस्ट", "Play a match against anyone (not a bot) to get on the board." to "बोर्ड पर आने के लिए किसी असली खिलाड़ी (बॉट नहीं) से मैच खेलें।",
    "Points from every match this week. Resets Monday." to "इस हफ़्ते के हर मैच के पॉइंट। सोमवार को फिर से शुरू।", "No friends yet" to "अभी कोई दोस्त नहीं",
    "Tap Invite a friend and send it, or type their username or code above. Once they accept, play live or challenge them from here." to "‘दोस्त को बुलाएँ’ दबाकर भेजें, या ऊपर उनका यूज़रनेम या कोड लिखें। मंज़ूर होते ही यहीं से लाइव खेलें या चैलेंज करें।",
    "Requests you sent" to "आपकी भेजी रिक्वेस्ट", "Waiting for them to accept" to "उनके मंज़ूर करने का इंतज़ार", "online" to "ऑनलाइन", "online now" to "अभी ऑनलाइन", "on" to "चालू", "off" to "बंद",

    // profile
    "Played" to "खेले", "Won" to "जीते", "Correct" to "सही", "Name" to "नाम", "Your name" to "आपका नाम", "Colour" to "रंग",
    "Avatar frame" to "अवतार फ़्रेम", "Edit name, colour and frame" to "नाम, रंग और फ़्रेम बदलें", " · top tier!" to " · सबसे ऊँचा टियर!",
    "Points from matches against people this month. Each tier unlocks an avatar frame." to "इस महीने असली खिलाड़ियों से मैचों के पॉइंट। हर टियर पर एक नया अवतार फ़्रेम खुलता है।",
    "Top topics" to "टॉप टॉपिक", "Look" to "लुक", "Settings" to "सेटिंग्स", "Answer time" to "जवाब का समय", "10 seconds" to "10 सेकंड",
    "15 seconds" to "15 सेकंड", "Practice bot" to "प्रैक्टिस बॉट", "Feedback" to "फ़ीडबैक", "Notifications" to "नोटिफ़िकेशन",
    "Good ones join the game for everyone" to "अच्छे सवाल सबके लिए गेम में जुड़ते हैं", "Admin" to "एडमिन", "Sign out" to "साइन आउट",
    "Privacy policy" to "प्राइवेसी पॉलिसी", "Delete my account" to "मेरा अकाउंट डिलीट करें",
    "Questions include ones from Open Trivia DB (CC BY-SA 4.0) and The Trivia API (CC BY-NC 4.0)." to "कुछ सवाल Open Trivia DB (CC BY-SA 4.0) और The Trivia API (CC BY-NC 4.0) से हैं।",
    "Best" to "बेस्ट", "Add friend" to "दोस्त जोड़ें", "No matches yet" to "अभी कोई मैच नहीं",
    "Play anything and it shows up here, round by round." to "कुछ भी खेलें, वह यहाँ राउंड दर राउंड दिखेगा।",
    "Tap a match to see every question and both answers." to "हर सवाल और दोनों के जवाब देखने के लिए मैच दबाएँ।", "Every round" to "हर राउंड",
    "Thanks, reported" to "धन्यवाद, रिपोर्ट हो गया", "Report a wrong question" to "गलत सवाल की रिपोर्ट करें", "Report" to "रिपोर्ट करें",
    "Thanks! We'll check it" to "धन्यवाद! हम इसे देखेंगे", "no answer" to "कोई जवाब नहीं", "Delete your account?" to "अपना अकाउंट डिलीट करें?",
    "This permanently deletes your account, profile, matches, friends, couple streak and notes. It can't be undone." to "इससे आपका अकाउंट, प्रोफ़ाइल, मैच, दोस्त, कपल स्ट्रीक और नोट्स हमेशा के लिए मिट जाएँगे। यह वापस नहीं होगा।",
    "Type DELETE to confirm" to "पक्का करने के लिए DELETE लिखें", "Your account was deleted" to "आपका अकाउंट डिलीट हो गया", "Keep my account" to "मेरा अकाउंट रहने दें",
    "January" to "जनवरी", "February" to "फ़रवरी", "March" to "मार्च", "April" to "अप्रैल", "May" to "मई", "June" to "जून",
    "July" to "जुलाई", "August" to "अगस्त", "September" to "सितंबर", "October" to "अक्टूबर", "November" to "नवंबर", "December" to "दिसंबर",
    "Night" to "रात", "Dim" to "डिम", "Light" to "लाइट",

    // levels, tiers, badges
    "Rookie" to "नौसिखिया", "Quizzer" to "क्विज़र", "Brainiac" to "दिमागदार", "Mastermind" to "मास्टरमाइंड", "Genius" to "जीनियस",
    "Legend" to "लेजेंड", "Grandmaster" to "ग्रैंडमास्टर", "Novice" to "शुरुआती", "Apprentice" to "सीखने वाला", "Expert" to "एक्सपर्ट", "Master" to "मास्टर",
    "Bronze" to "ब्रॉन्ज़", "Silver" to "सिल्वर", "Gold" to "गोल्ड", "Platinum" to "प्लैटिनम", "Diamond" to "डायमंड",
    "First win" to "पहली जीत", "Win any match" to "कोई भी मैच जीतें", "On a roll" to "जीत की लहर", "Win 10 matches" to "10 मैच जीतें",
    "Hat-trick" to "हैट्रिक", "Win 3 in a row" to "लगातार 3 जीतें", "Flawless" to "बेदाग", "7 of 7 correct" to "7 में से 7 सही",
    "Speed demon" to "तूफ़ानी रफ़्तार", "Score 140+ in a match" to "एक मैच में 140+ स्कोर", "Perfect balance" to "पूरा संतुलन", "Draw a match" to "मैच बराबर करें",
    "Explorer" to "खोजी", "Play 5 topics" to "5 टॉपिक खेलें", "Globetrotter" to "दुनिया का सैलानी", "Play 12 topics" to "12 टॉपिक खेलें",
    "Early bird" to "सुबह का पंछी", "Finish a Daily Duel" to "एक डेली मुकाबला पूरा करें", "Week of fire" to "आग वाला हफ़्ता",
    "Play 7 days in a row" to "लगातार 7 दिन खेलें", "Unstoppable" to "रुकना मना है", "Play 30 days in a row" to "लगातार 30 दिन खेलें",
    "Long-distance win" to "दूर से जीत", "Win a challenge link" to "चैलेंज लिंक जीतें", "Face to face" to "आमने-सामने", "Win a live match" to "लाइव मैच जीतें",

    // couple
    "Couple corner" to "कपल कॉर्नर", "Pass-the-phone games" to "फ़ोन घुमाओ गेम्स", "Playing with" to "किसके साथ", "Their name" to "उनका नाम",
    "How well do you know me?" to "मुझे कितना जानते हो?", "One answers in secret, the other guesses" to "एक चुपके से जवाब दे, दूसरा अंदाज़ा लगाए",
    "Who's more likely to…" to "कौन ज़्यादा करेगा…", "Vote in secret, then see if you agree" to "चुपके से वोट करें, फिर देखें आप सहमत हैं या नहीं",
    "Change partner" to "पार्टनर बदलें", "Your streak and notes stay saved if you pick each other again later." to "बाद में फिर एक-दूसरे को चुनें तो स्ट्रीक और नोट्स सेव रहेंगे।",
    "Yes, change" to "हाँ, बदलें", "Pair up with your person" to "अपने खास इंसान के साथ जोड़ी बनाएँ",
    "Pick a friend as your partner. When they pick you too, you both get 3 questions about each other every day, a shared streak and love notes." to "किसी दोस्त को पार्टनर चुनें। जब वे भी आपको चुनेंगे, तो रोज़ एक-दूसरे के बारे में 3 सवाल, साझा स्ट्रीक और लव नोट्स मिलेंगे।",
    "Waiting for them to pick you back in their Couple corner." to "उनके कपल कॉर्नर में आपको चुनने का इंतज़ार।", "Choose from my friends" to "मेरे दोस्तों में से चुनें",
    "Pick someone else" to "किसी और को चुनें", "Who's your partner?" to "आपका पार्टनर कौन है?",
    "Answer today's questions to start your streak" to "स्ट्रीक शुरू करने के लिए आज के सवालों के जवाब दें", "Day streak" to "दिन की स्ट्रीक",
    "Best streak" to "बेस्ट स्ट्रीक", "Guessed right" to "सही अंदाज़ा", "Us today" to "आज हम", "Send a nudge" to "याद दिलाएँ",
    "Your turn for today's 3 questions 😘" to "आज के 3 सवालों में आपकी बारी 😘", "Nudge sent" to "याद दिला दिया",
    "3 questions about you two" to "आप दोनों के बारे में 3 सवाल", "You two are basically one mind." to "आप दोनों तो बिल्कुल एक दिमाग हो।",
    "Nicely in sync!" to "बढ़िया तालमेल!", "Plenty to learn about each other. Talk about it tonight 😄" to "एक-दूसरे के बारे में अभी बहुत जानना बाकी है। आज रात इस पर बात करें 😄",
    "You guessed" to "आपका अंदाज़ा", "New questions tomorrow. Keep the streak going!" to "कल नए सवाल। स्ट्रीक जारी रखें!",
    "Miss you" to "तुम्हारी याद आ रही है", "Good game ❤️" to "अच्छा खेला ❤️", "Rematch? 😏" to "फिर से? 😏", "You're too smart" to "तुम बहुत स्मार्ट हो",
    "Lucky win 😤" to "किस्मत से जीते 😤", "Proud of you" to "तुम पर गर्व है", "Love notes" to "लव नोट्स", "Send note" to "नोट भेजें",
    "No notes yet. Say something nice!" to "अभी कोई नोट नहीं। कुछ प्यारा लिखो!", "I'm ready" to "मैं तैयार हूँ",
    "Not bad. Keep learning each other!" to "बुरा नहीं। एक-दूसरे को जानते रहो!", "Time for a long chat…" to "लंबी बातचीत का वक्त…",
    "You two think alike" to "आप दोनों एक जैसा सोचते हो", "You see things differently" to "आप चीज़ों को अलग नज़र से देखते हो", "Play again" to "फिर खेलें",
    "Suggest a question" to "सवाल सुझाएँ",
    "Good questions get approved and join the game for everyone. Write it so there's exactly one right answer." to "अच्छे सवाल मंज़ूर होकर सबके गेम में जुड़ते हैं। ऐसे लिखें कि सही जवाब बस एक ही हो।",
    "Topic" to "टॉपिक", "Pick a topic" to "टॉपिक चुनें", "Which topic?" to "कौन सा टॉपिक?", "Question" to "सवाल",
    "e.g. Which planet has the most moons?" to "जैसे: किस ग्रह के सबसे ज़्यादा चाँद हैं?", "Right answer" to "सही जवाब", "The right answer" to "सही जवाब",
    "Three wrong answers" to "तीन गलत जवाब", "Send for review" to "जाँच के लिए भेजें", "Thanks! It's waiting for review" to "धन्यवाद! यह जाँच के इंतज़ार में है",
    "Review questions" to "सवाल जाँचें", "All clear" to "सब साफ़", "No suggested questions waiting." to "कोई सुझाया सवाल बाकी नहीं।",
    "Reject" to "नामंज़ूर", "Approve" to "मंज़ूर", "Added to the game" to "गेम में जुड़ गया",

    // waiting
    "Search stopped after 3 minutes" to "3 मिनट बाद खोज रुक गई", "Finding an opponent" to "विरोधी ढूँढ रहे हैं", "Play a bot instead" to "इसकी जगह बॉट से खेलें",
    "Search again" to "फिर खोजें", "They said not now. Try later, or send a challenge they can play anytime." to "उन्होंने अभी नहीं कहा। बाद में कोशिश करें, या ऐसा चैलेंज भेजें जो वे कभी भी खेल सकें।",
    "Send a challenge instead" to "इसकी जगह चैलेंज भेजें", "Opening the challenge…" to "चैलेंज खुल रहा है…", "Your challenge" to "आपका चैलेंज",
    "They haven't finished playing yet." to "उन्होंने अभी खेलना पूरा नहीं किया।", "See the scores" to "स्कोर देखें", "Accept challenge" to "चैलेंज मंज़ूर करें",

    // notifications
    "Challenges and friends" to "चैलेंज और दोस्त", "When someone challenges you, beats your score or adds you as a friend" to "जब कोई आपको चैलेंज करे, आपका स्कोर हराए या आपको दोस्त बनाए",
    "beat you" to "ने आपको हराया", "lost to you" to "आपसे हार गए", "tied with you" to "आपके बराबर रहे", "Your turn ❤️" to "आपकी बारी ❤️",
    "Your partner answered today's 3 questions about you two" to "आपके पार्टनर ने आप दोनों के बारे में आज के 3 सवालों के जवाब दे दिए",
    "New friend request" to "नई फ़्रेंड रिक्वेस्ट", "Someone wants to play with you on Two Minds" to "कोई आपके साथ Two Minds खेलना चाहता है",
)

/** Lines with names or numbers in them. More specific patterns go first; "{0} · {1}" last splits anything left. */
val TEMPLATES: List<Pair<String, String>> = TEMPLATES_MORE + listOf(
    "We sent a 6-digit code to {0}. Type it here to finish creating your account." to "हमने {0} पर 6 अंकों का कोड भेजा है। अकाउंट बनाना पूरा करने के लिए उसे यहाँ लिखें।",
    "We sent a 6-digit code to {0}. Type it with your new password." to "हमने {0} पर 6 अंकों का कोड भेजा है। उसे अपने नए पासवर्ड के साथ लिखें।",
    "Hi, {0}!" to "नमस्ते, {0}!", "Hi, {0}" to "नमस्ते, {0}",
    "@{0} is taken. Try another." to "@{0} पहले से लिया हुआ है। कोई और आज़माएँ।",
    "{0} challenged you on Two Minds: {1}. {2} points to beat!\n{3}" to "{0} ने आपको Two Minds पर चैलेंज किया: {1}। हराने के लिए {2} पॉइंट!\n{3}",
    "Play Two Minds with me! Add me as a friend: @{0} (code {1})\n{2}" to "मेरे साथ Two Minds खेलो! मुझे दोस्त बनाओ: @{0} (कोड {1})\n{2}",
    "I beat {0} {1}–{2} at {3} on Two Minds!" to "मैंने Two Minds पर {3} में {0} को {1}–{2} से हराया!",
    "{0} beat me {1}–{2} at {3} on Two Minds. Rematch soon." to "{0} ने Two Minds पर {3} में मुझे {1}–{2} से हराया। जल्द ही बदला लूँगा।",
    "{0} and I drew {1}–{2} at {3} on Two Minds." to "Two Minds पर {3} में मेरा और {0} का मुकाबला {1}–{2} से बराबर रहा।",
    "{0}: can you beat their score?" to "{0}: क्या आप उनका स्कोर हरा सकते हैं?",
    "{0}: {1} vs your {2}" to "{0}: {1} बनाम आपके {2}",
    "{0} (you)" to "{0} (आप)",
    "{0} beat you" to "{0} ने आपको हराया", "{0} lost to you" to "{0} आपसे हार गए", "{0} tied with you" to "{0} आपके बराबर रहे",
    "{0} challenged you" to "{0} ने आपको चैलेंज किया", "{0} wants to play live" to "{0} लाइव खेलना चाहते हैं",
    "{0} played your challenge" to "{0} ने आपका चैलेंज खेला", "{0} to beat" to "हराने के लिए {0}",
    "you {0}–{1}" to "आप {0}–{1}", "{0} friend requests" to "{0} फ़्रेंड रिक्वेस्ट", "{0} friend request" to "{0} फ़्रेंड रिक्वेस्ट",
    "{0} XP to level {1}" to "लेवल {1} के लिए {0} XP", "{0}-day streak" to "{0} दिन की स्ट्रीक", "{0} pts this week" to "इस हफ़्ते {0} पॉइंट",
    "{0} pts" to "{0} पॉइंट", "{0} new this week" to "इस हफ़्ते {0} नए", "{0} new questions this week" to "इस हफ़्ते {0} नए सवाल",
    "Note from {0}" to "{0} का नोट", "All {0}" to "सभी {0}", "{0} new" to "{0} नए", "Level {0}" to "लेवल {0}", "Lv {0}" to "लेवल {0}",
    "{0} questions" to "{0} सवाल", "{0} you haven't seen" to "{0} जो आपने नहीं देखे", "best {0}" to "बेस्ट {0}",
    "No topic matches \"{0}\"" to "\"{0}\" से कोई टॉपिक नहीं मिला",
    "{0} bot" to "{0} बॉट", "their score to beat" to "हराने के लिए उनका स्कोर", "live now" to "अभी लाइव",
    "ROUND {0} OF {1}" to "राउंड {0} / {1}", "ROUND {0}" to "राउंड {0}", "{0} in a row" to "लगातार {0}",
    "You lead {0}–{1}" to "आप {0}–{1} से आगे", "{0} leads {1}–{2}" to "{0} {1}–{2} से आगे", "Level at {0}–{1}" to "{0}–{1} से बराबर",
    "{0} wins" to "{0} जीते", "Badge: {0}" to "बैज: {0}", "+{0} XP" to "+{0} XP",
    "Send {0} a note" to "{0} को नोट भेजें", "A note for {0}" to "{0} के लिए नोट",
    "Matched with {0}" to "{0} से मैच हुआ", "Anyone who picks {0} right now gets matched with you." to "अभी {0} चुनने वाले किसी से भी आपका मैच होगा।",
    "Searching… {0}s" to "खोज रहे हैं… {0} सेकंड", "No one's playing {0} right now" to "अभी कोई {0} नहीं खेल रहा",
    "{0} can't play now" to "{0} अभी नहीं खेल सकते", "Waiting for {0}" to "{0} का इंतज़ार",
    "{0} gets an invite in the app. Level {1}" to "{0} को ऐप में बुलावा जाएगा। लेवल {1}",
    "Same 7 questions, {0} seconds each. Score to beat: {1}" to "वही 7 सवाल, हर एक के लिए {0} सेकंड। हराने के लिए स्कोर: {1}",
    "You and {0} are friends now" to "अब आप और {0} दोस्त हैं", "This week · {0} days left" to "इस हफ़्ते · {0} दिन बाकी", "This week · {0} day left" to "इस हफ़्ते · {0} दिन बाकी",
    "{0} games" to "{0} मैच", "{0} game" to "{0} मैच", "Your friends · {0}" to "आपके दोस्त · {0}",
    "Play live with {0} on…" to "{0} के साथ लाइव खेलें, किस पर…", "Challenge {0} on…" to "{0} को चैलेंज करें, किस पर…",
    "Season · {0}" to "सीज़न · {0}", "{0} pts · {1} to {2}" to "{0} पॉइंट · {2} तक {1}", "{0} pts · top tier!" to "{0} पॉइंट · सबसे ऊँचा टियर!", "Badges · {0}" to "बैज · {0}", "You vs {0}" to "आप बनाम {0}",
    "Colour {0}" to "रंग {0}", "Frame {0}" to "फ़्रेम {0}", "Sound {0}" to "आवाज़ {0}", "Vibration {0}" to "वाइब्रेशन {0}",
    "right · +{0}" to "सही · +{0}",
    "Stop being partners with {0}?" to "{0} के साथ पार्टनरशिप खत्म करें?", "{0} picked you!" to "{0} ने आपको चुना!", "Pick {0} too" to "{0} को भी चुनें",
    "You picked {0}" to "आपने {0} को चुना", "Now ask {0} to pick you too" to "अब {0} से कहें कि वे भी आपको चुनें", "You & {0}" to "आप और {0}",
    "{0} days together in the game" to "गेम में साथ {0} दिन", "{0} day together in the game" to "गेम में साथ {0} दिन",
    "You've answered. The answers show up here as soon as {0} answers too." to "आपने जवाब दे दिए। {0} के जवाब देते ही दोनों के जवाब यहाँ दिखेंगे।",
    "{0} already answered. Your turn!" to "{0} जवाब दे चुके हैं। आपकी बारी!",
    "Answer about yourself, then guess what {0} said. You'll both see the answers once you're done." to "पहले अपने बारे में जवाब दें, फिर अंदाज़ा लगाएँ कि {0} ने क्या कहा। दोनों के पूरा करते ही जवाब दिखेंगे।",
    "Guess {0} · {1} of 3" to "{0} का अंदाज़ा · 3 में से {1}", "About you · {0} of 3" to "आपके बारे में · 3 में से {0}",
    "{0} of 6 right today" to "आज 6 में से {0} सही", "{0} guessed" to "{0} का अंदाज़ा", "Write to {0}…" to "{0} को लिखें…",
    "{0}'s turn" to "{0} की बारी", "Answer about yourself, in secret. {0}, look away!" to "अपने बारे में चुपके से जवाब दें। {0}, उधर देखो!",
    "Guess how {0} answered." to "अंदाज़ा लगाएँ कि {0} ने क्या जवाब दिया।", "Vote in secret. {0}, look away!" to "चुपके से वोट करें। {0}, उधर देखो!",
    "{0} really knows {1}!" to "{0} सच में {1} को अच्छे से जानते हैं!", "Who's more likely to {0}?" to "कौन ज़्यादा {0}?",
    "Wrong answer {0}" to "गलत जवाब {0}", "Something went wrong ({0})" to "कुछ गड़बड़ हो गई ({0})",
    "{0} vs {1}" to "{0} बनाम {1}", "{0} · {1}" to "{0} · {1}",
)
