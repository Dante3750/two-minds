#!/usr/bin/env python3
"""Builds supabase/migrations/0030_film_topics.sql: two quiz topics, "Film Dialogues" and "Fill the Title".
The dialogue or the title is the same in every language; only the question around it is translated."""
import json, os, re
ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
def q(s): return "'" + str(s).replace("'", "''") + "'"
def norm(s): return re.sub(r'[\s!-/:-@\[-`{-~]+', '', s.lower())

# (dialogue, film, three other films, difficulty)
DIALOGUES = [
 ("Kitne aadmi the?", "Sholay", ["Deewaar", "Zanjeer", "Don"], 1),
 ("Mere paas maa hai.", "Deewaar", ["Sholay", "Trishul", "Shakti"], 1),
 ("Mogambo khush hua!", "Mr. India", ["Karma", "Tezaab", "Ram Lakhan"], 1),
 ("Rishte mein toh hum tumhare baap lagte hain, naam hai Shahenshah!", "Shahenshah", ["Agneepath", "Coolie", "Mard"], 2),
 ("Don ko pakadna mushkil hi nahi, namumkin hai.", "Don", ["Dhoom", "Race", "Baazigar"], 1),
 ("Bade bade deshon mein aisi chhoti chhoti baatein hoti rehti hain, Senorita.", "Dilwale Dulhania Le Jayenge", ["Kuch Kuch Hota Hai", "Dil To Pagal Hai", "Mohabbatein"], 1),
 ("Jaa Simran jaa, jee le apni zindagi.", "Dilwale Dulhania Le Jayenge", ["Kabhi Khushi Kabhie Gham", "Pardes", "Hum Aapke Hain Koun..!"], 1),
 ("Pushpa, I hate tears.", "Amar Prem", ["Anand", "Aradhana", "Kati Patang"], 3),
 ("How's the josh?", "Uri: The Surgical Strike", ["Shershaah", "Border", "Lakshya"], 1),
 ("Mhaari chhoriyan chhoron se kam hai ke?", "Dangal", ["Sultan", "Chak De! India", "Mary Kom"], 1),
 ("Aal izz well.", "3 Idiots", ["PK", "Munna Bhai M.B.B.S.", "Taare Zameen Par"], 1),
 ("Picture abhi baaki hai mere dost.", "Om Shanti Om", ["Main Hoon Na", "Happy New Year", "Chennai Express"], 1),
 ("Ek chutki sindoor ki keemat tum kya jaano, Ramesh babu?", "Om Shanti Om", ["Devdas", "Kal Ho Naa Ho", "Veer-Zaara"], 2),
 ("Agar kisi cheez ko dil se chaho, toh poori kainaat usse tumse milane ki koshish mein lag jaati hai.", "Om Shanti Om", ["Jab Tak Hai Jaan", "Rab Ne Bana Di Jodi", "Dil Se"], 2),
 ("Babumoshai, zindagi badi honi chahiye, lambi nahi.", "Anand", ["Namak Haraam", "Bawarchi", "Golmaal"], 2),
 ("Thappad se darr nahi lagta sahab, pyaar se lagta hai.", "Dabangg", ["Wanted", "Ready", "Bodyguard"], 1),
 ("Main apni favourite hoon!", "Jab We Met", ["Queen", "Love Aaj Kal", "Wake Up Sid"], 1),
 ("Haar kar jeetne wale ko baazigar kehte hain.", "Baazigar", ["Darr", "Anjaam", "Khiladi"], 1),
 ("Ek baar jo maine commitment kar di, uske baad toh main khud ki bhi nahi sunta.", "Wanted", ["Dabangg", "Kick", "Tere Naam"], 1),
 ("Tension lene ka nahi, sirf dene ka.", "Munna Bhai M.B.B.S.", ["Vaastav", "Hera Pheri", "Satya"], 2),
 ("Hum jahan khade ho jaate hain, line wahi se shuru hoti hai.", "Kaalia", ["Lawaaris", "Naseeb", "Shaan"], 3),
 ("Pyaar dosti hai.", "Kuch Kuch Hota Hai", ["Dil To Pagal Hai", "Mohabbatein", "Kal Ho Naa Ho"], 1),
 ("Mere Karan Arjun aayenge!", "Karan Arjun", ["Ram Lakhan", "Khalnayak", "Trimurti"], 1),
 ("Crime Master Gogo naam hai mera, aankhen nikal ke gotiyan khelta hoon main.", "Andaz Apna Apna", ["Hera Pheri", "Chupke Chupke", "Hungama"], 1),
 ("Utha le re baba!", "Hera Pheri", ["Phir Hera Pheri", "Welcome", "Golmaal"], 1),
 ("Control Uday, control!", "Welcome", ["No Entry", "Housefull", "Dhamaal"], 1),
 ("Kaun kambakht hai jo bardasht karne ke liye peeta hai?", "Devdas", ["Saawariya", "Kal Ho Naa Ho", "Pardes"], 2),
 ("Tareekh pe tareekh, tareekh pe tareekh!", "Damini", ["Ghayal", "Ghatak", "Gadar"], 1),
 ("Main udna chahta hoon, daudna chahta hoon, girna bhi chahta hoon, bas rukna nahi chahta.", "Yeh Jawaani Hai Deewani", ["Zindagi Na Milegi Dobara", "Wake Up Sid", "Tamasha"], 2),
 ("Dosti ka ek usool hai madam: no sorry, no thank you.", "Maine Pyar Kiya", ["Hum Aapke Hain Koun..!", "Saajan", "Hum Saath-Saath Hain"], 2),
 ("Tumse na ho payega.", "Gangs of Wasseypur", ["Mirzapur", "Omkara", "Haider"], 2),
 ("Apna time aayega!", "Gully Boy", ["Zindagi Na Milegi Dobara", "Rock On!!", "Dil Dhadakne Do"], 1),
 ("May the Force be with you.", "Star Wars", ["Star Trek", "Dune", "Avatar"], 1),
 ("I'll be back.", "The Terminator", ["RoboCop", "Predator", "Die Hard"], 1),
 ("Why so serious?", "The Dark Knight", ["Joker", "Batman Begins", "Suicide Squad"], 1),
 ("Houston, we have a problem.", "Apollo 13", ["Gravity", "Interstellar", "The Martian"], 2),
 ("I'm the king of the world!", "Titanic", ["The Lion King", "Avatar", "Gladiator"], 1),
 ("Life is like a box of chocolates.", "Forrest Gump", ["Cast Away", "The Green Mile", "Big"], 1),
 ("To infinity and beyond!", "Toy Story", ["Cars", "Up", "Wall-E"], 1),
 ("Just keep swimming.", "Finding Nemo", ["Moana", "The Little Mermaid", "Shark Tale"], 1),
 ("I am Groot.", "Guardians of the Galaxy", ["Thor", "Avengers: Endgame", "Ant-Man"], 1),
 ("With great power comes great responsibility.", "Spider-Man", ["Iron Man", "Batman Begins", "Superman"], 1),
 ("Wakanda forever!", "Black Panther", ["Captain America: Civil War", "Thor: Ragnarok", "Captain Marvel"], 1),
 ("You shall not pass!", "The Lord of the Rings: The Fellowship of the Ring", ["The Hobbit: An Unexpected Journey", "Harry Potter and the Philosopher's Stone", "The Chronicles of Narnia"], 1),
 ("After all this time? Always.", "Harry Potter and the Deathly Hallows – Part 2", ["Twilight", "The Hunger Games", "Fantastic Beasts and Where to Find Them"], 2),
 ("I'm gonna make him an offer he can't refuse.", "The Godfather", ["Scarface", "Goodfellas", "The Irishman"], 2),
 ("You can't handle the truth!", "A Few Good Men", ["The Firm", "Top Gun", "Jerry Maguire"], 3),
 ("I see dead people.", "The Sixth Sense", ["The Others", "Ghost", "The Conjuring"], 2),
 ("E.T. phone home.", "E.T. the Extra-Terrestrial", ["Close Encounters of the Third Kind", "Jurassic Park", "Men in Black"], 1),
 ("There's no place like home.", "The Wizard of Oz", ["Home Alone", "Mary Poppins", "Peter Pan"], 2),
 ("Do or do not. There is no try.", "The Empire Strikes Back", ["Return of the Jedi", "The Phantom Menace", "Rogue One"], 3),
 ("Hakuna matata!", "The Lion King", ["Madagascar", "The Jungle Book", "Zootopia"], 1),
]
# (title with ___, the missing word, three wrong words, difficulty)
BLANKS = [
 ("Kabhi Khushi Kabhie ___", "Gham", ["Sukh", "Pyaar", "Dard"], 1),
 ("Dil Chahta ___", "Hai", ["Tha", "Yaar", "Pyaar"], 1),
 ("Zindagi Na Milegi ___", "Dobara", ["Kabhi", "Phir Se", "Yahan"], 1),
 ("Yeh Jawaani Hai ___", "Deewani", ["Mastani", "Kahani", "Suhani"], 1),
 ("Dilwale Dulhania Le ___", "Jayenge", ["Aayenge", "Chale", "Jaana"], 1),
 ("Jab We ___", "Met", ["Meet", "Fell", "Danced"], 1),
 ("Rang De ___", "Basanti", ["Rani", "Holi", "Bahaar"], 1),
 ("Taare Zameen ___", "Par", ["Pe", "Mein", "Se"], 1),
 ("Chak De! ___", "India", ["Hockey", "Bharat", "Jawan"], 1),
 ("Bajrangi ___", "Bhaijaan", ["Bhai", "Babu", "Bhaiyaa"], 1),
 ("Munna Bhai ___", "M.B.B.S.", ["L.L.B.", "I.A.S.", "B.A."], 1),
 ("Gangs of ___", "Wasseypur", ["Mumbai", "Dhanbad", "Bihar"], 1),
 ("Om Shanti ___", "Om", ["Shanti", "Ram", "Hari"], 1),
 ("Andaz Apna ___", "Apna", ["Tumhara", "Hamara", "Sabka"], 1),
 ("Jo Jeeta Wohi ___", "Sikandar", ["Raja", "Badshah", "Baazigar"], 2),
 ("Kabir ___", "Singh", ["Khan", "Kapoor", "Sharma"], 1),
 ("Gully ___", "Boy", ["Gang", "Rani", "Raja"], 1),
 ("Dil Dhadakne ___", "Do", ["Lage", "Laga", "Na Do"], 2),
 ("Bhool ___", "Bhulaiyaa", ["Bhulaiyan", "Bhulayi", "Bhulakkad"], 2),
 ("Pyaar Ka ___", "Punchnama", ["Panchayat", "Punchline", "Paigaam"], 2),
 ("Tanu Weds ___", "Manu", ["Tanu", "Raju", "Sonu"], 1),
 ("Ae Dil Hai ___", "Mushkil", ["Mera", "Deewana", "Pagal"], 1),
 ("Bajirao ___", "Mastani", ["Peshwa", "Kashibai", "Maratha"], 1),
 ("3 ___", "Idiots", ["Friends", "Jokers", "Brothers"], 1),
 ("Kabhi Alvida Naa ___", "Kehna", ["Jaana", "Bolna", "Rona"], 2),
 ("Kal Ho Naa ___", "Ho", ["Hai", "Kal", "Aaj"], 1),
 ("Lage Raho Munna ___", "Bhai", ["Bhaiya", "Babu", "Bhau"], 1),
 ("Kumbalangi ___", "Nights", ["Days", "Stories", "Boys"], 1),
 ("Bangalore ___", "Days", ["Nights", "Diaries", "Boys"], 1),
 ("Ustad ___", "Hotel", ["Cafe", "House", "Kitchen"], 1),
 ("Manjummel ___", "Boys", ["Girls", "Brothers", "Days"], 1),
 ("Jaya Jaya Jaya Jaya ___", "Hey", ["Ho", "Ha", "Hi"], 2),
 ("Maheshinte ___", "Prathikaaram", ["Pranayam", "Yathra", "Kalyanam"], 2),
 ("Thondimuthalum ___", "Driksakshiyum", ["Kallanum", "Policum", "Kadhayum"], 3),
 ("Bheeshma ___", "Parvam", ["Yudham", "Katha", "Vadham"], 2),
 ("Ennu Ninte ___", "Moideen", ["Kanchana", "Ammu", "Shahid"], 2),
 ("Ayyappanum ___", "Koshiyum", ["Kuttanum", "Chackochanum", "Mathaiyum"], 2),
 ("Minnal ___", "Murali", ["Mohan", "Manu", "Madhu"], 1),
 ("Android Kunjappan Version ___", "5.25", ["2.0", "4.4", "10"], 3),
 ("North 24 ___", "Kaatham", ["Kilometer", "Railway", "Station"], 3),
 ("The Lord of the ___", "Rings", ["Kings", "Dragons", "Seas"], 1),
 ("Harry Potter and the Philosopher's ___", "Stone", ["Ring", "Secret", "Wand"], 1),
 ("The Shawshank ___", "Redemption", ["Escape", "Prison", "Revenge"], 1),
 ("Pirates of the ___", "Caribbean", ["Pacific", "Atlantic", "Seven Seas"], 1),
 ("Back to the ___", "Future", ["Past", "Start", "Beginning"], 1),
 ("Gone with the ___", "Wind", ["Storm", "Rain", "Sun"], 2),
 ("The Silence of the ___", "Lambs", ["Wolves", "Night", "Hills"], 2),
 ("Mission: ___", "Impossible", ["Possible", "Unstoppable", "Critical"], 1),
 ("Spider-Man: No Way ___", "Home", ["Out", "Back", "Up"], 1),
 ("Everything Everywhere All at ___", "Once", ["Time", "Night", "Last"], 2),
 ("Raiders of the Lost ___", "Ark", ["Temple", "City", "Treasure"], 2),
]
TOPICS = [('dialogues', 'Film Dialogues', 'chat', '#ff7a45', 'pop', 30), ('blanks', 'Fill the Title', 'pen', '#7856ff', 'pop', 31)]
HI_D, ML_D = 'यह डायलॉग किस फ़िल्म का है?\n“{0}”', 'ഈ ഡയലോഗ് ഏത് സിനിമയിലേതാണ്?\n“{0}”'
HI_B, ML_B = 'फ़िल्म का नाम पूरा करो:\n{0}', 'സിനിമയുടെ പേര് പൂരിപ്പിക്കുക:\n{0}'
rows = []
for d, a, w, lvl in DIALOGUES:
    assert len(w) == 3 and len({a, *w}) == 4, d
    en = f'Which film is this dialogue from?\n“{d}”'
    tr = {'hi': {'q': HI_D.format(d), 'a': a, 'w': w}, 'ml': {'q': ML_D.format(d), 'a': a, 'w': w}}
    rows.append(('dialogues', en, a, w, lvl, tr))
for t, a, w, lvl in BLANKS:
    assert len(w) == 3 and len({a, *w}) == 4 and '___' in t, t
    en = f'Finish the film title:\n{t}'
    tr = {'hi': {'q': HI_B.format(t), 'a': a, 'w': w}, 'ml': {'q': ML_B.format(t), 'a': a, 'w': w}}
    rows.append(('blanks', en, a, w, lvl, tr))
assert len({norm(r[1]) for r in rows}) == len(rows)
out = ['-- generated by data/films/build_films.py — do not edit by hand', 'begin;',
       'insert into public.topics (id, name, icon, color, category, position) values',
       ',\n'.join(f'({q(i)},{q(n)},{q(ic)},{q(c)},{q(cat)},{pos})' for i, n, ic, c, cat, pos in TOPICS),
       'on conflict (id) do update set name = excluded.name, icon = excluded.icon, color = excluded.color, category = excluded.category;',
       'insert into public.questions (topic_id, q, a, w, difficulty, source, license, norm, tr) values',
       ',\n'.join(f"({q(t)},{q(qq)},{q(a)},array[{','.join(q(x) for x in w)}],{lvl},'claude','original',{q(norm(qq))},{q(json.dumps(tr, ensure_ascii=False))}::jsonb)" for t, qq, a, w, lvl, tr in rows),
       'on conflict (norm) do update set tr = excluded.tr;', 'commit;']
open(os.path.join(ROOT, 'supabase', 'migrations', '0030_film_topics.sql'), 'w', encoding='utf-8').write('\n'.join(out) + '\n')
print(len(DIALOGUES), 'dialogues,', len(BLANKS), 'titles')
