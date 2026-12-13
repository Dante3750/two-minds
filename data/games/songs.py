# Hum & Guess songs: (title in Latin letters, native-script title or None, film/artist, lang, level)
# Titles and film names only (facts), never lyrics.
SONGS = [
  # existing ones: native titles added
  ('Tujhe Dekha To', 'तुझे देखा तो', 'Dilwale Dulhania Le Jayenge', 'hi', 1), ('Chaiyya Chaiyya', 'छैयाँ छैयाँ', 'Dil Se', 'hi', 1), ('Jai Ho', 'जय हो', 'Slumdog Millionaire', 'hi', 1),
  ('Kal Ho Naa Ho', 'कल हो ना हो', 'Kal Ho Naa Ho', 'hi', 1), ('Tum Hi Ho', 'तुम ही हो', 'Aashiqui 2', 'hi', 2), ('Kesariya', 'केसरिया', 'Brahmastra', 'hi', 2),
  ('Lungi Dance', 'लुंगी डांस', 'Chennai Express', 'hi', 2), ('Sheila Ki Jawani', 'शीला की जवानी', 'Tees Maar Khan', 'hi', 2), ('Kajra Re', 'कजरा रे', 'Bunty Aur Babli', 'hi', 2),
  ('Channa Mereya', 'चन्ना मेरेया', 'Ae Dil Hai Mushkil', 'hi', 3), ('Kun Faya Kun', 'कुन फ़या कुन', 'Rockstar', 'hi', 3), ('Gerua', 'गेरुआ', 'Dilwale', 'hi', 3),
  ('Malhari', 'मल्हारी', 'Bajirao Mastani', 'hi', 3), ('Apna Time Aayega', 'अपना टाइम आएगा', 'Gully Boy', 'hi', 3),
  ('Jimikki Kammal', 'ജിമിക്കി കമ്മൽ', 'Velipadinte Pusthakam', 'ml', 1), ('Manikya Malaraya Poovi', 'മാണിക്യ മലരായ പൂവി', 'Oru Adaar Love', 'ml', 1), ('Malare', 'മലരേ', 'Premam', 'ml', 1),
  ('Kudukku', 'കുടുക്ക്', 'Love Action Drama', 'ml', 2), ('Illuminati', None, 'Aavesham', 'ml', 2), ('Darshana', 'ദർശന', 'Hridayam', 'ml', 2),
  ('Appangal Embadum', 'അപ്പങ്ങൾ എമ്പാടും', 'Ustad Hotel', 'ml', 3), ('Aluva Puzhayude Theerathu', 'ആലുവ പുഴയുടെ തീരത്ത്', 'Premam', 'ml', 3), ('Pavizha Mazha', 'പവിഴ മഴ', 'Athiran', 'ml', 3),
  # new Hindi
  ('Mere Sapno Ki Rani', 'मेरे सपनों की रानी', 'Aradhana', 'hi', 1), ('Kuch Kuch Hota Hai', 'कुछ कुछ होता है', 'Kuch Kuch Hota Hai', 'hi', 1),
  ('Dil To Pagal Hai', 'दिल तो पागल है', 'Dil To Pagal Hai', 'hi', 1), ('Ek Do Teen', 'एक दो तीन', 'Tezaab', 'hi', 1), ('Badtameez Dil', 'बदतमीज़ दिल', 'Yeh Jawaani Hai Deewani', 'hi', 1),
  ('London Thumakda', 'लंदन ठुमकदा', 'Queen', 'hi', 1), ('Dhoom Machale', 'धूम मचाले', 'Dhoom', 'hi', 1), ('Chak De India', 'चक दे इंडिया', 'Chak De! India', 'hi', 1),
  ('Yeh Dosti', 'ये दोस्ती', 'Sholay', 'hi', 1), ('Jhoome Jo Pathaan', 'झूमे जो पठान', 'Pathaan', 'hi', 1), ('Balam Pichkari', 'बलम पिचकारी', 'Yeh Jawaani Hai Deewani', 'hi', 1),
  ('Rang Barse', 'रंग बरसे', 'Silsila', 'hi', 1), ('Bole Chudiyan', 'बोले चूड़ियाँ', 'Kabhi Khushi Kabhie Gham', 'hi', 2), ('Desi Girl', 'देसी गर्ल', 'Dostana', 'hi', 2),
  ('Mauja Hi Mauja', 'मौजा ही मौजा', 'Jab We Met', 'hi', 2), ('Senorita', 'सेनोरिटा', 'Zindagi Na Milegi Dobara', 'hi', 2), ('Gallan Goodiyaan', 'गल्लां गुडियां', 'Dil Dhadakne Do', 'hi', 2),
  ('Raataan Lambiyan', 'रातां लम्बियां', 'Shershaah', 'hi', 2), ('Chaleya', 'चलेया', 'Jawan', 'hi', 2), ('What Jhumka?', 'व्हाट झुमका?', 'Rocky Aur Rani Kii Prem Kahaani', 'hi', 2),
  ('Ainvayi Ainvayi', 'ऐंवयी ऐंवयी', 'Band Baaja Baaraat', 'hi', 2), ('Jhoom Barabar Jhoom', 'झूम बराबर झूम', 'Jhoom Barabar Jhoom', 'hi', 2),
  ('Tujh Mein Rab Dikhta Hai', 'तुझ में रब दिखता है', 'Rab Ne Bana Di Jodi', 'hi', 2), ('Pehla Nasha', 'पहला नशा', 'Jo Jeeta Wohi Sikandar', 'hi', 2),
  ('Lag Ja Gale', 'लग जा गले', 'Woh Kaun Thi?', 'hi', 3), ('Pal Pal Dil Ke Paas', 'पल पल दिल के पास', 'Blackmail', 'hi', 3), ('Tum Se Hi', 'तुम से ही', 'Jab We Met', 'hi', 3),
  ('Agar Tum Saath Ho', 'अगर तुम साथ हो', 'Tamasha', 'hi', 3), ('Ae Watan', 'ऐ वतन', 'Raazi', 'hi', 3), ('Zinda', 'ज़िंदा', 'Bhaag Milkha Bhaag', 'hi', 3),
  ('Galliyan', 'गलियाँ', 'Ek Villain', 'hi', 3), ('Satranga', 'सतरंगा', 'Animal', 'hi', 3), ('Tere Vaaste', 'तेरे वास्ते', 'Zara Hatke Zara Bachke', 'hi', 3),
  ('Mere Desh Ki Dharti', 'मेरे देश की धरती', 'Upkar', 'hi', 3),
  # new Malayalam
  ('Ente Khalbile', 'എന്റെ ഖൽബിലെ', 'Classmates', 'ml', 1), ('Thumbi Vaa', 'തുമ്പി വാ', 'Olangal', 'ml', 1), ('Karimizhi Kuruviye', 'കരിമിഴി കുരുവിയെ', 'Meesa Madhavan', 'ml', 1),
  ('Omanathinkal Kidavo', 'ഓമനത്തിങ്കൾ കിടാവോ', 'Traditional lullaby', 'ml', 1), ('Kuttanadan Punchayile', 'കുട്ടനാടൻ പുഞ്ചയിലെ', 'Traditional boat song', 'ml', 1),
  ('Muthuchippi Poloru', 'മുത്തുച്ചിപ്പി പോലൊരു', 'Thattathin Marayathu', 'ml', 1), ('Aaradhike', 'ആരാധികേ', 'Ambili', 'ml', 1), ('Rathipushpam', 'രതിപുഷ്പം', 'Bheeshma Parvam', 'ml', 1),
  ('Anuraagathin Velayil', 'അനുരാഗത്തിൻ വേളയിൽ', 'Thattathin Marayathu', 'ml', 2), ('Parayuvaan', 'പറയുവാൻ', 'Ishq', 'ml', 2), ('Mizhiyil Ninnum', 'മിഴിയിൽ നിന്നും', 'Mayaanadhi', 'ml', 2),
  ('Uyiril Thodum', 'ഉയിരിൽ തൊടും', 'Kumbalangi Nights', 'ml', 2), ('Kalakkatha', 'കലക്കാത്ത', 'Ayyappanum Koshiyum', 'ml', 2), ('Thaniye Mizhikal', 'തനിയെ മിഴികൾ', 'Guppy', 'ml', 2),
  ('Nee Himamazhayayi', 'നീ ഹിമമഴയായ്', 'Edakkad Battalion 06', 'ml', 2), ('Kizhakku Pookkum', 'കിഴക്കു പൂക്കും', 'Anwar', 'ml', 2), ('Lailakame', 'ലൈലാകമേ', 'Ezra', 'ml', 2),
  ('Ponveene', 'പൊൻവീണേ', 'Thaalavattam', 'ml', 3), ('Oru Murai Vanthu Paarthaya', 'ഒരു മുറൈ വന്ത് പാർത്തായാ', 'Manichitrathazhu', 'ml', 3),
  ('Pazhamthamizh Pattizhayum', 'പഴംതമിഴ് പാട്ടിഴയും', 'Manichitrathazhu', 'ml', 3), ('Chandanamani Vathil', 'ചന്ദനമണിവാതിൽ', 'Marikkunnilla Njan', 'ml', 3),
  ('Pinneyum Pinneyum', 'പിന്നെയും പിന്നെയും', 'Krishnagudiyil Oru Pranayakalathu', 'ml', 3), ('Ormakal Odi Kalikkuvan', 'ഓർമ്മകൾ ഓടിക്കളിക്കുവാൻ', 'Mukhachithram', 'ml', 3),
  # new English
  ('Old MacDonald Had a Farm', None, 'Nursery rhyme', 'en', 1), ('The Wheels on the Bus', None, 'Nursery rhyme', 'en', 1), ('We Wish You a Merry Christmas', None, 'Christmas song', 'en', 1),
  ('Happy', None, 'Pharrell Williams', 'en', 1), ('Hello', None, 'Adele', 'en', 2), ('Baby', None, 'Justin Bieber', 'en', 2), ('Closer', None, 'The Chainsmokers', 'en', 2),
  ('Faded', None, 'Alan Walker', 'en', 2), ('Uptown Funk', None, 'Mark Ronson ft. Bruno Mars', 'en', 2), ('Dance Monkey', None, 'Tones and I', 'en', 2),
  ('Blinding Lights', None, 'The Weeknd', 'en', 2), ('Yellow Submarine', None, 'The Beatles', 'en', 2), ('Bohemian Rhapsody', None, 'Queen', 'en', 3),
  ('Billie Jean', None, 'Michael Jackson', 'en', 3), ('See You Again', None, 'Wiz Khalifa ft. Charlie Puth', 'en', 3), ('Counting Stars', None, 'OneRepublic', 'en', 3),
  ('Let Her Go', None, 'Passenger', 'en', 3),
]
