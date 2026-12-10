package nl.constantdynamics.geheugen.logic

/** A mini-lesson: one idea about short-term memory, with something to try and where it comes from. */
data class Lesson(val id: String, val title: String, val line: String, val body: List<String>, val tryIt: String, val source: String)

/** Strategy tips per game and the mini-lessons. Strategies help most (they are what you take into daily life). */
object Coach {
    fun tips(game: Game): List<String> = when (game) {
        Game.DIGITS -> listOf(
            "Groepeer per drie: 4 8 2 9 1 7 wordt 482 · 917.",
            "Zeg het rijtje in je hoofd steeds opnieuw, in een vast ritme.",
            "Zie je een jaartal, een tijd of een huisnummer? Gebruik het.",
        )
        Game.DIGITS_BACK -> listOf(
            "Groepeer eerst per twee of drie, en draai dan elk groepje om.",
            "Zie de cijfers voor je als een rij op een bord, en lees die van rechts naar links.",
            "Begin bij het laatste cijfer: dat zit nog het verst vooraan in je hoofd.",
        )
        Game.BLOCKS -> listOf(
            "Zie de route als een vorm: een L, een zigzag, een driehoek.",
            "Benoem de stappen: 'omhoog, rechts, schuin terug'.",
            "Kijk naar het hele veld, niet alleen naar het vakje dat oplicht.",
        )
        Game.PATTERN -> listOf(
            "Zie de vakjes als één figuur, bijvoorbeeld een letter of een sterrenbeeld.",
            "Tel per rij: 'boven twee, midden één, onder links'.",
            "Herhaal het figuur af en toe in je hoofd terwijl je wacht.",
        )
        Game.COLOURS -> listOf(
            "Zeg de beginletters: rood, groen, blauw wordt R-G-B.",
            "Maak er een ding van: rood, geel, groen is een stoplicht.",
            "Groepeer per twee of drie kleuren.",
        )
        Game.LETTERS -> listOf(
            "Maak er een woordje van: K L P wordt 'kalp'.",
            "Groepeer per drie, en zeg ze in een ritme.",
            "Bedenk bij elke letter een naam of woord, en maak er een zinnetje van.",
        )
        Game.SORT -> listOf(
            "Houd twee bakjes bij: een voor de cijfers en een voor de letters.",
            "Sorteer al tijdens het kijken: schuif elk nieuw teken meteen op zijn plek.",
            "Zeg eerst de cijfers op volgorde in je hoofd, dan de letters.",
        )
        Game.CHANGE -> listOf(
            "Kijk naar het geheel, niet vorm voor vorm.",
            "Onthoud de kleuren als een patroon, bijvoorbeeld 'warm links, koel rechts'.",
            "Zoek na het wisselen naar wat 'anders voelt' en vertrouw op je eerste indruk.",
        )
        Game.PLACES -> listOf(
            "Koppel letter en plek: de K in de hoek is 'de koning op zijn troon'.",
            "Loop het rooster in een vaste volgorde door, zoals je leest.",
            "Onthoud ze als een woord dat over het rooster staat.",
        )
        Game.BIND -> listOf(
            "Maak van kleur en vorm één ding: een rode driehoek is een puntmuts.",
            "Hoe gekker het beeld, hoe beter het blijft hangen.",
            "Zeg de paren in je hoofd: 'ster geel, ring blauw'.",
        )
        Game.DISTRACT -> listOf(
            "Doe de som snel, en ga dan meteen terug naar je letters.",
            "Herhaal het rijtje letters kort tussen de sommen door.",
            "Twijfel je over een som? Kies snel: de letters zijn belangrijker.",
        )
    }

    /** The tip for the [turn]-th time a game starts (they take turns). */
    fun tip(game: Game, turn: Int): String = tips(game).let { it[Math.floorMod(turn, it.size)] }

    /** On Tep, the wait is the hard part. */
    val tepTips = listOf(
        "Herhaal het af en toe in je hoofd terwijl je wacht.",
        "Maak er een verhaaltje of een beeld van: dat blijft langer hangen.",
        "Groepeer het meteen, dan hoef je minder vast te houden.",
    )

    val LESSONS = listOf(
        Lesson(
            "werkgeheugen", "Je werkgeheugen", "Een klein vak dat snel leegloopt",
            listOf(
                "Je korte termijn geheugen, of werkgeheugen, houdt maar een paar dingen tegelijk vast: ongeveer vier 'brokken', of zeven losse cijfers, plus of min twee.",
                "Wat je niet herhaalt, is binnen 20 à 30 seconden weg. En als er iets nieuws binnenkomt, duwt dat het oude eruit.",
                "Het vak zelf wordt nauwelijks groter. Wat wel kan: slimmer gebruiken wat erin past. Daar gaan de volgende lessen over.",
            ),
            "Kijk bij het volgende spel hoeveel je 'zomaar' onthoudt, zonder truc. Dat is je startpunt.",
            "Miller (1956); Peterson & Peterson (1959); Cowan (2001).",
        ),
        Lesson(
            "groeperen", "Groeperen", "Van zeven losse cijfers naar twee brokken",
            listOf(
                "4 8 2 9 1 7 zijn zes dingen. 482 · 917 zijn er twee. Dat heet chunking: losse stukjes samenvoegen tot grotere brokken.",
                "Een hardloper uit een bekend onderzoek ging zo van 7 naar 79 cijfers: hij zag groepjes cijfers als looptijden.",
                "Betekenis helpt extra: een jaartal (1492), een tijd (8:15) of een huisnummer.",
            ),
            "Groepeer bij Cijfers per drie. Merk je verschil?",
            "Ericsson & Chase (1980); Miller (1956).",
        ),
        Lesson(
            "herhalen", "Herhalen in je hoofd", "Je innerlijke stem houdt het vast",
            listOf(
                "Woorden en cijfers houd je vast met een soort lus: je zegt ze in je hoofd, steeds opnieuw. Zolang je dat doet, blijven ze.",
                "Korte, snel uit te spreken dingen passen er beter in. Zeg het in een vast ritme.",
                "Bij Vasthouden op Tep is dit de truc: herhaal het af en toe tussendoor.",
            ),
            "Zeg bij Letters of Cijfers het rijtje in een ritme, zoals een telefoonnummer.",
            "Baddeley & Hitch (1974); Baddeley (2000).",
        ),
        Lesson(
            "plaatjes", "Zien in plaatjes", "Vormen en routes onthoud je met je ogen",
            listOf(
                "Naast de innerlijke stem heb je een innerlijk schetsblok voor beelden en plekken.",
                "Een rij oplichtende vakjes is lastig; een L, een zigzag of een sterrenbeeld veel minder.",
                "Kleuren worden makkelijker als ze een ding vormen: een vlag, een stoplicht, een fruitschaal.",
            ),
            "Zie bij Blokjes de route als een letter of een vorm.",
            "Baddeley & Hitch (1974); Logie (1995).",
        ),
        Lesson(
            "verbinden", "Verbinden", "Twee kenmerken worden één ding",
            listOf(
                "Kleur en vorm, of letter en plek, apart onthouden kost twee plekken. Verbonden tot één beeld kost er maar een.",
                "Een rode driehoek wordt een puntmuts. De K linksboven wordt de koning op zijn troon.",
                "Hoe gekker of grappiger het beeld, hoe beter het blijft hangen.",
            ),
            "Maak bij Kleur bij vorm van elk paar een ding.",
            "Luck & Vogel (1997); Bower (1970).",
        ),
        Lesson(
            "afleiding", "Afleiding de baas", "Snel terug naar je rijtje",
            listOf(
                "Tijdens afleiding glipt wat je vasthoudt weg. Maar elke korte pauze kun je gebruiken om het even op te frissen.",
                "Doe de tussentaak zo snel als je kunt. Elke seconde die overblijft, gebruik je om je rijtje te herhalen.",
                "Dit is precies wat er bij Vasthouden op Tep gebeurt: andere schermen ertussen, en jij houdt het vast.",
            ),
            "Probeer Met afleiding: som snel, en meteen terug naar je letters.",
            "Barrouillet & Camos (2004); Unsworth e.a. (2005).",
        ),
        Lesson(
            "wat-het-doet", "Wat training wel en niet doet", "Eerlijk over het effect",
            listOf(
                "Je wordt duidelijk beter in deze spellen, en in taken die erop lijken. Dat zie je op je dashboard.",
                "Dat je daardoor in het algemeen slimmer wordt of je dagelijks leven veel beter onthoudt, is niet goed bewezen.",
                "Wat je wel meeneemt: de strategieën. Een telefoonnummer groeperen, een boodschappenlijst als plaatje, herhalen tot je het opgeschreven hebt.",
                "Wat helpt: kort en vaak oefenen, op je grens (het niveau past zich aan), en goed slapen.",
            ),
            "Gebruik deze week een strategie buiten de app: groepeer een telefoonnummer of code.",
            "Melby-Lervåg & Hulme (2013); Simons e.a. (2016); Au e.a. (2015).",
        ),
    )

    /** At most one new lesson every few days: the next unread one, when the last was read at least [everyDays] ago. */
    fun lessonDue(read: Map<String, Long>, nowMs: Long, everyDays: Int = 3): Lesson? {
        val next = LESSONS.firstOrNull { it.id !in read } ?: return null
        val lastRead = read.values.maxOrNull() ?: return next
        return if (nowMs - lastRead >= everyDays * 86_400_000L) next else null
    }
}
