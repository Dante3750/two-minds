package io.github.dante3750.twominds.ui

// Hindi and Malayalam for the Settings page, safety tools, update/offline screens and "What's new" (update 1.1).
// Merged into HI / ML and TEMPLATES / TEMPLATES_ML.

val HI_MORE: Map<String, String> = mapOf(
    // what's new
    "Play in English, हिन्दी or മലയാളം" to "English, हिन्दी या മലയാളം में खेलें",
    "Sign up with a 6-digit email code" to "ईमेल पर आए 6 अंकों के कोड से साइन अप करें",
    "Continue with Google" to "Google से जारी रखें",
    "Quick match always finds an opponent" to "क्विक मैच में अब हमेशा कोई विरोधी मिलेगा",
    "New Settings: notifications, text size and more" to "नई सेटिंग्स: नोटिफ़िकेशन, टेक्स्ट का आकार और बहुत कुछ",
    "Block or report a player from their profile" to "किसी खिलाड़ी की प्रोफ़ाइल से उसे ब्लॉक या रिपोर्ट करें",
    "What's new" to "नया क्या है", "Got it" to "समझ गए",
    // settings page
    "Account" to "अकाउंट", "Signed in with this email" to "इस ईमेल से साइन इन", "Change password" to "पासवर्ड बदलें",
    "We email you a code first" to "पहले हम आपको ईमेल पर कोड भेजेंगे", "Text size" to "टेक्स्ट का आकार", "Large" to "बड़ा", "Larger" to "और बड़ा",
    "Theme" to "थीम", "Reduce animations" to "एनिमेशन कम करें", "Fewer moving effects" to "कम हिलने-डुलने वाले इफ़ेक्ट", "Game" to "गेम",
    "Sound & vibration" to "आवाज़ और वाइब्रेशन", "Sounds" to "आवाज़ें", "Vibration" to "वाइब्रेशन", "On this phone" to "इस फ़ोन पर",
    "Challenges" to "चैलेंज", "When a friend challenges you" to "जब कोई दोस्त आपको चैलेंज करे", "Challenge results" to "चैलेंज के नतीजे",
    "When someone plays your challenge" to "जब कोई आपका चैलेंज खेले", "Partner" to "पार्टनर", "Love notes and your daily questions" to "लव नोट्स और आपके रोज़ के सवाल",
    "Streak reminder" to "स्ट्रीक रिमाइंडर", "An evening nudge before a streak ends" to "स्ट्रीक टूटने से पहले शाम को एक याद",
    "Quiet hours" to "शांत समय", "Nothing from 11pm to 8am" to "रात 11 से सुबह 8 बजे तक कुछ नहीं",
    "Help & feedback" to "मदद और सुझाव", "Report a problem" to "समस्या बताएँ", "Something broken or confusing" to "कुछ टूटा हुआ या उलझा हुआ",
    "Send an idea" to "आइडिया भेजें", "What would make the game better?" to "गेम को और बेहतर क्या बनाएगा?",
    "Rate Two Minds" to "Two Minds को रेटिंग दें", "On Google Play" to "Google Play पर", "Privacy & safety" to "प्राइवेसी और सुरक्षा",
    "Blocked players" to "ब्लॉक किए गए खिलाड़ी", "About" to "ऐप के बारे में", "An update is available" to "नया अपडेट उपलब्ध है",
    "You have the latest version" to "आपके पास सबसे नया वर्ज़न है", "Admin inbox" to "एडमिन इनबॉक्स", "Feedback, reports and crashes" to "सुझाव, रिपोर्ट और क्रैश",
    "Language, theme, notifications, account" to "भाषा, थीम, नोटिफ़िकेशन, अकाउंट",
    // feedback
    "Problem" to "समस्या", "Idea" to "आइडिया", "Other" to "अन्य", "What happened? What did you expect?" to "क्या हुआ? आप क्या उम्मीद कर रहे थे?",
    "Tell us your idea" to "अपना आइडिया बताइए", "Your app version and phone model are sent with it, so we can fix things faster." to "इसके साथ आपके ऐप का वर्ज़न और फ़ोन मॉडल भी भेजा जाता है, ताकि हम जल्दी ठीक कर सकें।",
    "Send" to "भेजें", "Thanks! We read every message." to "धन्यवाद! हम हर मैसेज पढ़ते हैं।",
    // password
    "Send the code" to "कोड भेजें", "Type the code from the email and your new password (8 or more characters)." to "ईमेल वाला कोड और अपना नया पासवर्ड (8 या ज़्यादा अक्षर) लिखें।",
    "New password" to "नया पासवर्ड", "Save new password" to "नया पासवर्ड सेव करें", "Password changed" to "पासवर्ड बदल गया",
    // blocking and reporting
    "Nobody blocked" to "किसी को ब्लॉक नहीं किया", "Blocked players can't add you, challenge you or be matched with you." to "ब्लॉक किए गए खिलाड़ी आपको न जोड़ सकते हैं, न चैलेंज कर सकते हैं, न आपके साथ मैच हो सकते हैं।",
    "They can't add you, challenge you or be matched with you." to "वे आपको न जोड़ सकते हैं, न चैलेंज कर सकते हैं, न आपके साथ मैच हो सकते हैं।",
    "Unblock" to "अनब्लॉक", "What's wrong? Reports are private: they won't know it was you." to "क्या गलत है? रिपोर्ट निजी रहती है: उन्हें पता नहीं चलेगा कि आपने की।",
    "Offensive name or picture" to "आपत्तिजनक नाम या तस्वीर", "Rude or hurtful messages" to "बदतमीज़ी या दुख देने वाले मैसेज", "Cheating" to "चीटिंग",
    "Something else" to "कुछ और", "Anything else we should know? (optional)" to "कुछ और बताना चाहें? (ज़रूरी नहीं)", "Send report" to "रिपोर्ट भेजें",
    "Reported and blocked" to "रिपोर्ट और ब्लॉक कर दिया", "Thanks, we'll take a look" to "धन्यवाद, हम देखेंगे",
    "They won't be able to add you, challenge you or be matched with you, and you'll stop being friends. They aren't told. You can unblock them in Settings." to
        "वे आपको न जोड़ पाएँगे, न चैलेंज कर पाएँगे, न आपके साथ मैच होंगे, और आपकी दोस्ती खत्म हो जाएगी। उन्हें बताया नहीं जाता। आप सेटिंग्स में उन्हें अनब्लॉक कर सकते हैं।",
    "quick match" to "क्विक मैच", "level up!" to "लेवल अप!", "new this week!" to "इस हफ़्ते नया!", "new!" to "नया!", "Bonus round · ×2" to "बोनस राउंड · ×2",
    "Paper" to "काग़ज़", "Ink" to "स्याही",
    "Friends" to "दोस्त", "Request sent" to "रिक्वेस्ट भेजी गई", "Accept request" to "रिक्वेस्ट स्वीकार करें", "You're friends" to "आप दोस्त हैं", "Waiting for them to accept" to "उनके स्वीकार करने का इंतज़ार है",
    "Block" to "ब्लॉक करें", "Yes, block" to "हाँ, ब्लॉक करें", "You blocked this player. Unblock them in Settings first." to "आपने इस खिलाड़ी को ब्लॉक किया है। पहले सेटिंग्स में अनब्लॉक करें।",
    // offline / update
    "No internet" to "इंटरनेट नहीं है", "Two Minds needs the internet to play. Check your Wi-Fi or mobile data, then try again." to "Two Minds खेलने के लिए इंटरनेट चाहिए। अपना Wi-Fi या मोबाइल डेटा देखें, फिर दोबारा कोशिश करें।",
    "Try again" to "फिर कोशिश करें", "Time to update" to "अपडेट करने का समय", "This version of Two Minds is too old to play. Update to keep your progress and friends: it takes a minute." to
        "Two Minds का यह वर्ज़न खेलने के लिए पुराना हो गया है। अपनी प्रोग्रेस और दोस्त बनाए रखने के लिए अपडेट करें: बस एक मिनट लगेगा।",
    "Update now" to "अभी अपडेट करें", "Update available" to "अपडेट उपलब्ध है", "New features and fixes" to "नए फ़ीचर और सुधार",
    "Quick match is resting for a bit. Try a practice match!" to "क्विक मैच थोड़ी देर आराम कर रहा है। प्रैक्टिस मैच खेलिए!",
    "One match today keeps it going" to "आज एक मैच खेलें और स्ट्रीक बचाएँ",
    "Tap to accept and play" to "स्वीकार करें और खेलें", "Open Two Minds to join" to "जुड़ने के लिए Two Minds खोलें", "Challenge them now" to "अभी उन्हें चैलेंज करें",
)

val TEMPLATES_MORE: List<Pair<String, String>> = listOf(
    "Version {0}" to "वर्ज़न {0}",
    "We'll email a 6-digit code to {0}. If you signed up with Google, this sets a password too." to "हम {0} पर 6 अंकों का कोड भेजेंगे। अगर आपने Google से साइन अप किया था, तो इससे पासवर्ड भी बन जाएगा।",
    "Unblocked {0}" to "{0} अनब्लॉक हो गए",
    "Report {0}" to "{0} को रिपोर्ट करें",
    "Also block {0}" to "{0} को ब्लॉक भी करें",
    "Block {0}?" to "{0} को ब्लॉक करें?",
    "{0} is blocked" to "{0} ब्लॉक हो गए",
    "Keep your {0}-day streak 🔥" to "अपनी {0} दिन की स्ट्रीक बचाएँ 🔥",
    "{0} accepted your friend request 🎉" to "{0} ने आपकी फ़्रेंड रिक्वेस्ट स्वीकार कर ली 🎉",
    "{0} sent you a friend request" to "{0} ने आपको फ़्रेंड रिक्वेस्ट भेजी",
    "{0} wants to play live now ⚡" to "{0} अभी लाइव खेलना चाहते हैं ⚡",
)

val ML_MORE: Map<String, String> = mapOf(
    "Play in English, हिन्दी or മലയാളം" to "English, हिन्दी അല്ലെങ്കിൽ മലയാളത്തിൽ കളിക്കാം",
    "Sign up with a 6-digit email code" to "ഇമെയിലിൽ വരുന്ന 6 അക്ക കോഡ് കൊണ്ട് സൈൻ അപ്പ് ചെയ്യാം",
    "Continue with Google" to "Google ഉപയോഗിച്ച് തുടരുക",
    "Quick match always finds an opponent" to "ക്വിക്ക് മാച്ചിൽ ഇനി എപ്പോഴും ഒരു എതിരാളിയെ കിട്ടും",
    "New Settings: notifications, text size and more" to "പുതിയ സെറ്റിംഗ്സ്: നോട്ടിഫിക്കേഷൻ, ടെക്സ്റ്റ് വലിപ്പം എന്നിവയും മറ്റും",
    "Block or report a player from their profile" to "ഒരു കളിക്കാരനെ അവരുടെ പ്രൊഫൈലിൽ നിന്ന് ബ്ലോക്ക് ചെയ്യുകയോ റിപ്പോർട്ട് ചെയ്യുകയോ ചെയ്യാം",
    "What's new" to "പുതിയതെന്ത്", "Got it" to "ശരി",
    "Account" to "അക്കൗണ്ട്", "Signed in with this email" to "ഈ ഇമെയിലിൽ സൈൻ ഇൻ ചെയ്തു", "Change password" to "പാസ്‌വേഡ് മാറ്റുക",
    "We email you a code first" to "ആദ്യം ഞങ്ങൾ ഇമെയിലിൽ ഒരു കോഡ് അയയ്ക്കും", "Text size" to "ടെക്സ്റ്റ് വലിപ്പം", "Large" to "വലുത്", "Larger" to "കൂടുതൽ വലുത്",
    "Theme" to "തീം", "Reduce animations" to "ആനിമേഷനുകൾ കുറയ്ക്കുക", "Fewer moving effects" to "ചലിക്കുന്ന ഇഫക്റ്റുകൾ കുറവ്", "Game" to "ഗെയിം",
    "Sound & vibration" to "ശബ്ദവും വൈബ്രേഷനും", "Sounds" to "ശബ്ദങ്ങൾ", "Vibration" to "വൈബ്രേഷൻ", "On this phone" to "ഈ ഫോണിൽ",
    "Challenges" to "ചലഞ്ചുകൾ", "When a friend challenges you" to "ഒരു കൂട്ടുകാരൻ ചലഞ്ച് ചെയ്യുമ്പോൾ", "Challenge results" to "ചലഞ്ച് ഫലങ്ങൾ",
    "When someone plays your challenge" to "ആരെങ്കിലും നിങ്ങളുടെ ചലഞ്ച് കളിക്കുമ്പോൾ", "Partner" to "പാർട്ണർ", "Love notes and your daily questions" to "ലവ് നോട്ടുകളും ദിവസേനയുള്ള ചോദ്യങ്ങളും",
    "Streak reminder" to "സ്ട്രീക്ക് ഓർമ്മപ്പെടുത്തൽ", "An evening nudge before a streak ends" to "സ്ട്രീക്ക് മുറിയുന്നതിന് മുൻപ് വൈകുന്നേരം ഒരു ഓർമ്മപ്പെടുത്തൽ",
    "Quiet hours" to "നിശബ്ദ സമയം", "Nothing from 11pm to 8am" to "രാത്രി 11 മുതൽ രാവിലെ 8 വരെ ഒന്നുമില്ല",
    "Help & feedback" to "സഹായവും അഭിപ്രായവും", "Report a problem" to "പ്രശ്നം അറിയിക്കുക", "Something broken or confusing" to "എന്തെങ്കിലും തകരാറോ ആശയക്കുഴപ്പമോ",
    "Send an idea" to "ഒരു ആശയം അയയ്ക്കുക", "What would make the game better?" to "ഗെയിം കൂടുതൽ നന്നാക്കാൻ എന്ത് ചെയ്യാം?",
    "Rate Two Minds" to "Two Minds-ന് റേറ്റിംഗ് നൽകുക", "On Google Play" to "Google Play-യിൽ", "Privacy & safety" to "സ്വകാര്യതയും സുരക്ഷയും",
    "Blocked players" to "ബ്ലോക്ക് ചെയ്ത കളിക്കാർ", "About" to "ആപ്പിനെക്കുറിച്ച്", "An update is available" to "പുതിയ അപ്ഡേറ്റ് ലഭ്യമാണ്",
    "You have the latest version" to "നിങ്ങളുടേത് ഏറ്റവും പുതിയ പതിപ്പാണ്", "Admin inbox" to "അഡ്മിൻ ഇൻബോക്സ്", "Feedback, reports and crashes" to "അഭിപ്രായങ്ങൾ, റിപ്പോർട്ടുകൾ, ക്രാഷുകൾ",
    "Language, theme, notifications, account" to "ഭാഷ, തീം, നോട്ടിഫിക്കേഷൻ, അക്കൗണ്ട്",
    "Problem" to "പ്രശ്നം", "Idea" to "ആശയം", "Other" to "മറ്റുള്ളവ", "What happened? What did you expect?" to "എന്ത് സംഭവിച്ചു? നിങ്ങൾ എന്താണ് പ്രതീക്ഷിച്ചത്?",
    "Tell us your idea" to "നിങ്ങളുടെ ആശയം പറയൂ", "Your app version and phone model are sent with it, so we can fix things faster." to "വേഗത്തിൽ ശരിയാക്കാൻ, നിങ്ങളുടെ ആപ്പ് പതിപ്പും ഫോൺ മോഡലും ഇതിനൊപ്പം അയയ്ക്കും.",
    "Send" to "അയയ്ക്കുക", "Thanks! We read every message." to "നന്ദി! ഞങ്ങൾ എല്ലാ സന്ദേശങ്ങളും വായിക്കും.",
    "Send the code" to "കോഡ് അയയ്ക്കുക", "Type the code from the email and your new password (8 or more characters)." to "ഇമെയിലിലെ കോഡും പുതിയ പാസ്‌വേഡും (8 അല്ലെങ്കിൽ കൂടുതൽ അക്ഷരങ്ങൾ) നൽകുക.",
    "New password" to "പുതിയ പാസ്‌വേഡ്", "Save new password" to "പുതിയ പാസ്‌വേഡ് സേവ് ചെയ്യുക", "Password changed" to "പാസ്‌വേഡ് മാറ്റി",
    "Nobody blocked" to "ആരെയും ബ്ലോക്ക് ചെയ്തിട്ടില്ല", "Blocked players can't add you, challenge you or be matched with you." to "ബ്ലോക്ക് ചെയ്തവർക്ക് നിങ്ങളെ ചേർക്കാനോ ചലഞ്ച് ചെയ്യാനോ നിങ്ങളോടൊപ്പം മാച്ച് ആകാനോ കഴിയില്ല.",
    "They can't add you, challenge you or be matched with you." to "അവർക്ക് നിങ്ങളെ ചേർക്കാനോ ചലഞ്ച് ചെയ്യാനോ നിങ്ങളോടൊപ്പം മാച്ച് ആകാനോ കഴിയില്ല.",
    "Unblock" to "അൺബ്ലോക്ക്", "What's wrong? Reports are private: they won't know it was you." to "എന്താണ് പ്രശ്നം? റിപ്പോർട്ട് സ്വകാര്യമാണ്: നിങ്ങളാണെന്ന് അവർ അറിയില്ല.",
    "Offensive name or picture" to "മോശം പേര് അല്ലെങ്കിൽ ചിത്രം", "Rude or hurtful messages" to "മോശമായ അല്ലെങ്കിൽ വേദനിപ്പിക്കുന്ന സന്ദേശങ്ങൾ", "Cheating" to "ചീറ്റിംഗ്",
    "Something else" to "മറ്റെന്തെങ്കിലും", "Anything else we should know? (optional)" to "ഞങ്ങൾ അറിയേണ്ട മറ്റെന്തെങ്കിലും? (നിർബന്ധമില്ല)", "Send report" to "റിപ്പോർട്ട് അയയ്ക്കുക",
    "Reported and blocked" to "റിപ്പോർട്ട് ചെയ്തു, ബ്ലോക്ക് ചെയ്തു", "Thanks, we'll take a look" to "നന്ദി, ഞങ്ങൾ പരിശോധിക്കാം",
    "They won't be able to add you, challenge you or be matched with you, and you'll stop being friends. They aren't told. You can unblock them in Settings." to
        "അവർക്ക് നിങ്ങളെ ചേർക്കാനോ ചലഞ്ച് ചെയ്യാനോ നിങ്ങളോടൊപ്പം മാച്ച് ആകാനോ കഴിയില്ല, നിങ്ങളുടെ സൗഹൃദവും അവസാനിക്കും. അവരെ അറിയിക്കില്ല. സെറ്റിംഗ്സിൽ നിന്ന് അൺബ്ലോക്ക് ചെയ്യാം.",
    "quick match" to "ക്വിക്ക് മാച്ച്", "level up!" to "ലെവൽ അപ്പ്!", "new this week!" to "ഈ ആഴ്ച പുതിയത്!", "new!" to "പുതിയത്!", "Bonus round · ×2" to "ബോണസ് റൗണ്ട് · ×2",
    "Paper" to "കടലാസ്", "Ink" to "മഷി",
    "Friends" to "കൂട്ടുകാർ", "Request sent" to "റിക്വസ്റ്റ് അയച്ചു", "Accept request" to "റിക്വസ്റ്റ് സ്വീകരിക്കുക", "You're friends" to "നിങ്ങൾ കൂട്ടുകാരാണ്", "Waiting for them to accept" to "അവർ സ്വീകരിക്കാൻ കാത്തിരിക്കുന്നു",
    "Block" to "ബ്ലോക്ക് ചെയ്യുക", "Yes, block" to "അതെ, ബ്ലോക്ക് ചെയ്യുക", "You blocked this player. Unblock them in Settings first." to "നിങ്ങൾ ഈ കളിക്കാരനെ ബ്ലോക്ക് ചെയ്തിട്ടുണ്ട്. ആദ്യം സെറ്റിംഗ്സിൽ അൺബ്ലോക്ക് ചെയ്യുക.",
    "No internet" to "ഇന്റർനെറ്റ് ഇല്ല", "Two Minds needs the internet to play. Check your Wi-Fi or mobile data, then try again." to "Two Minds കളിക്കാൻ ഇന്റർനെറ്റ് വേണം. Wi-Fi അല്ലെങ്കിൽ മൊബൈൽ ഡാറ്റ നോക്കിയിട്ട് വീണ്ടും ശ്രമിക്കുക.",
    "Try again" to "വീണ്ടും ശ്രമിക്കുക", "Time to update" to "അപ്ഡേറ്റ് ചെയ്യാൻ സമയമായി", "This version of Two Minds is too old to play. Update to keep your progress and friends: it takes a minute." to
        "Two Minds-ന്റെ ഈ പതിപ്പ് കളിക്കാൻ പഴയതായി. നിങ്ങളുടെ പുരോഗതിയും കൂട്ടുകാരും നിലനിർത്താൻ അപ്ഡേറ്റ് ചെയ്യുക: ഒരു മിനിറ്റ് മതി.",
    "Update now" to "ഇപ്പോൾ അപ്ഡേറ്റ് ചെയ്യുക", "Update available" to "അപ്ഡേറ്റ് ലഭ്യമാണ്", "New features and fixes" to "പുതിയ ഫീച്ചറുകളും തിരുത്തലുകളും",
    "Quick match is resting for a bit. Try a practice match!" to "ക്വിക്ക് മാച്ച് കുറച്ച് നേരം വിശ്രമത്തിലാണ്. ഒരു പ്രാക്ടീസ് മാച്ച് കളിക്കൂ!",
    "One match today keeps it going" to "ഇന്ന് ഒരു മാച്ച് കളിച്ചാൽ സ്ട്രീക്ക് തുടരും",
    "Tap to accept and play" to "സ്വീകരിച്ച് കളിക്കാൻ ടാപ്പ് ചെയ്യുക", "Open Two Minds to join" to "ചേരാൻ Two Minds തുറക്കൂ", "Challenge them now" to "ഇപ്പോൾ അവരെ ചലഞ്ച് ചെയ്യൂ",
)

val TEMPLATES_ML_MORE: List<Pair<String, String>> = listOf(
    "Version {0}" to "പതിപ്പ് {0}",
    "We'll email a 6-digit code to {0}. If you signed up with Google, this sets a password too." to "{0} എന്ന വിലാസത്തിലേക്ക് 6 അക്ക കോഡ് അയയ്ക്കും. Google ഉപയോഗിച്ചാണ് സൈൻ അപ്പ് ചെയ്തതെങ്കിൽ, ഇതുവഴി ഒരു പാസ്‌വേഡും ഉണ്ടാക്കാം.",
    "Unblocked {0}" to "{0} അൺബ്ലോക്ക് ചെയ്തു",
    "Report {0}" to "{0}-നെ റിപ്പോർട്ട് ചെയ്യുക",
    "Also block {0}" to "{0}-നെ ബ്ലോക്കും ചെയ്യുക",
    "Block {0}?" to "{0}-നെ ബ്ലോക്ക് ചെയ്യണോ?",
    "{0} is blocked" to "{0} ബ്ലോക്ക് ചെയ്യപ്പെട്ടു",
    "Keep your {0}-day streak 🔥" to "നിങ്ങളുടെ {0} ദിവസത്തെ സ്ട്രീക്ക് നിലനിർത്തൂ 🔥",
    "{0} accepted your friend request 🎉" to "{0} നിങ്ങളുടെ ഫ്രണ്ട് റിക്വസ്റ്റ് സ്വീകരിച്ചു 🎉",
    "{0} sent you a friend request" to "{0} നിങ്ങൾക്ക് ഫ്രണ്ട് റിക്വസ്റ്റ് അയച്ചു",
    "{0} wants to play live now ⚡" to "{0} ഇപ്പോൾ ലൈവ് കളിക്കാൻ ആഗ്രഹിക്കുന്നു ⚡",
)
