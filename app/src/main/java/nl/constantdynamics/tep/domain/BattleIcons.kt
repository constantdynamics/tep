package nl.constantdynamics.tep.domain

/**
 * Copied from Habit Battle v4.3 (core/HabitIcons.kt), so Tep picks the same icon for a habit as the app does.
 *
 * Iconen voor gewoontes (v4.3): gevulde, eenkleurige Material Symbols Rounded (gewicht 500).
 * Vervangt de emoji. Een icoon wordt opgeslagen als zijn [HabitIcon.key] (de Material-naam, bv.
 * "water_drop"); de tekening heet `R.drawable.hb_ic_<key>` (zie `icons/HbIcons`).
 *
 * Puur Kotlin (geen Android): catalogus per categorie voor de kiezer, en [suggest] voor de
 * voorstellen na de update en in de editor.
 */
data class HabitIcon(val key: String, val label: String)

data class HabitIconCategory(val title: String, val icons: List<HabitIcon>)

object BattleIcons {
    private fun cat(title: String, vararg icons: Pair<String, String>) =
        HabitIconCategory(title, icons.map { HabitIcon(it.first, it.second) })

    val CATEGORIES: List<HabitIconCategory> = listOf(
        cat(
            "Lichaam",
            "accessibility_new" to "Houding", "straighten" to "Recht", "air" to "Adem", "water_drop" to "Water",
            "local_drink" to "Drinken", "restaurant" to "Eten", "nutrition" to "Fruit", "bedtime" to "Slaap",
            "self_improvement" to "Meditatie", "spa" to "Ontspannen", "directions_walk" to "Wandelen",
            "directions_run" to "Hardlopen", "fitness_center" to "Sporten", "pill" to "Medicijn", "visibility" to "Ogen",
        ),
        cat(
            "Focus",
            "adjust" to "Doel", "psychology" to "Mindset", "lightbulb" to "Idee", "menu_book" to "Lezen",
            "edit_note" to "Schrijven", "timer" to "Timer", "task_alt" to "Afronden", "laptop_mac" to "Laptop",
            "work" to "Werk", "school" to "Leren", "hourglass_top" to "Geduld",
        ),
        cat(
            "Schermtijd",
            "mobile" to "Telefoon", "mobile_off" to "Telefoon weg", "notifications_off" to "Stil",
            "do_not_disturb_on" to "Niet storen", "wifi_off" to "Offline", "tv_off" to "Tv uit",
            "sports_esports" to "Gamen", "videogame_asset_off" to "Niet gamen",
        ),
        cat(
            "Sociaal",
            "favorite" to "Liefde", "mood" to "Blij", "volunteer_activism" to "Aardig", "handshake" to "Samen",
            "groups" to "Vrienden", "forum" to "Praten", "hearing" to "Luisteren", "call" to "Bellen",
            "celebration" to "Vieren",
        ),
        cat(
            "Stoppen",
            "smoke_free" to "Niet roken", "no_drinks" to "Geen alcohol", "no_food" to "Niet snoepen", "block" to "Stop",
            "front_hand" to "Afblijven", "money_off" to "Niet kopen", "do_not_touch" to "Niet aanraken",
            "cancel" to "Nee zeggen",
        ),
        cat(
            "Thuis",
            "bed" to "Bed", "wb_sunny" to "Ochtend", "nightlight" to "Avond", "cleaning_services" to "Opruimen",
            "shower" to "Douchen", "checkroom" to "Kleding", "local_laundry_service" to "Was", "eco" to "Natuur",
            "park" to "Buiten", "pets" to "Huisdier",
        ),
        cat(
            "Hobby",
            "music_note" to "Muziek", "brush" to "Tekenen", "palette" to "Creatief", "language" to "Taal",
            "savings" to "Sparen", "photo_camera" to "Foto",
        ),
    )

    val ALL: List<HabitIcon> = CATEGORIES.flatMap { it.icons }
    private val BY_KEY: Map<String, HabitIcon> = ALL.associateBy { it.key }

    /** Icoon dat getoond wordt als een gewoonte (nog) geen icoon heeft. */
    const val FALLBACK = "adjust"

    /** Aantal voorstellen in het icoon-setupscherm. */
    const val SUGGESTION_COUNT = 6

    fun get(key: String?): HabitIcon? = key?.let { BY_KEY[it] }
    fun isKnown(key: String?): Boolean = key != null && key in BY_KEY
    fun label(key: String?): String = get(key)?.label ?: "Icoon"
    fun categoryOf(key: String?): HabitIconCategory? = CATEGORIES.firstOrNull { c -> c.icons.any { it.key == key } }

    /** Onbekend of leeg → null (bv. uit een back-up van een nieuwere versie). */
    fun normalize(key: String?): String? = key?.trim()?.takeIf { it in BY_KEY }

    /** Icoon om te tekenen: het eigen icoon, anders het eerste voorstel op naam en vraag (zoals de app). */
    fun displayKey(icon: String?, name: String, question: String, emoji: String? = null): String =
        normalize(icon) ?: suggest(name, question, emoji).first()

    /**
     * Voorstellen voor een gewoonte, het beste eerst, altijd precies [count] verschillende iconen uit
     * de catalogus. Volgorde van de signalen: de oude emoji (de eigen keuze van de gebruiker), dan
     * woorden in de naam, dan in de vraag, dan vaste aanvullers.
     */
    fun suggest(name: String, question: String = "", emoji: String? = null, count: Int = SUGGESTION_COUNT): List<String> {
        val out = LinkedHashSet<String>()
        fun addAll(keys: List<String>) = keys.forEach { if (it in BY_KEY) out += it }

        emoji?.let { e -> EMOJI.forEach { (glyphs, keys) -> if (glyphs.any { e.contains(it) }) addAll(keys) } }
        for (text in listOf(name, question)) {
            val lower = text.lowercase()
            val words = lower.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
            for ((keywords, keys) in WORDS) {
                val hit = keywords.any { k -> if (' ' in k) lower.contains(k) else words.any { w -> w.startsWith(k) } }
                if (hit) addAll(keys)
            }
        }
        // Buren uit de categorie van het beste voorstel, daarna vaste aanvullers.
        out.firstOrNull()?.let { first -> categoryOf(first)?.icons?.forEach { if (out.size < count) out += it.key } }
        DEFAULTS.forEach { if (out.size < count) out += it }
        ALL.forEach { if (out.size < count) out += it.key }
        return out.take(count)
    }

    private val DEFAULTS = listOf(
        "accessibility_new", "psychology", "favorite", "adjust", "self_improvement", "task_alt", "water_drop", "mood",
    )

    /** Oude emoji van v4.2 en eerder → iconen. */
    private val EMOJI: List<Pair<List<String>, List<String>>> = listOf(
        listOf("🧍", "🧍‍♀️", "🧍‍♂️") to listOf("accessibility_new", "straighten"),
        listOf("💆") to listOf("spa", "self_improvement"),
        listOf("😌") to listOf("mood", "spa"),
        listOf("📏") to listOf("straighten", "accessibility_new"),
        listOf("🌬", "🎈", "💨") to listOf("air", "self_improvement"),
        listOf("🧘") to listOf("self_improvement", "spa"),
        listOf("🌿", "🌱", "🍃", "🌳") to listOf("eco", "park"),
        listOf("🎯") to listOf("adjust", "task_alt"),
        listOf("📵") to listOf("mobile_off", "notifications_off"),
        listOf("📱") to listOf("mobile", "mobile_off"),
        listOf("☝") to listOf("task_alt", "adjust"),
        listOf("⏱", "⏰", "⌛", "⏳") to listOf("timer", "hourglass_top"),
        listOf("☀", "🌞", "🌅") to listOf("wb_sunny"),
        listOf("🌙", "🌛") to listOf("nightlight", "bedtime"),
        listOf("🧠") to listOf("psychology", "lightbulb"),
        listOf("💜", "❤", "💖", "💗", "💕", "🧡", "💛", "💚", "💙", "🤍") to listOf("favorite", "volunteer_activism"),
        listOf("💧", "🚰") to listOf("water_drop", "local_drink"),
        listOf("🥤", "🍵", "☕") to listOf("local_drink"),
        listOf("🏃") to listOf("directions_run", "directions_walk"),
        listOf("🚶") to listOf("directions_walk", "park"),
        listOf("💪", "🏋") to listOf("fitness_center"),
        listOf("👀", "👁") to listOf("visibility"),
        listOf("👂") to listOf("hearing", "forum"),
        listOf("🕊") to listOf("hourglass_top", "spa"),
        listOf("📚", "📖") to listOf("menu_book", "school"),
        listOf("✍", "📝", "✏") to listOf("edit_note"),
        listOf("💡") to listOf("lightbulb"),
        listOf("💻") to listOf("laptop_mac", "work"),
        listOf("🚭") to listOf("smoke_free"),
        listOf("🍷", "🍺", "🍸") to listOf("no_drinks"),
        listOf("🍬", "🍫", "🍭", "🍩") to listOf("no_food"),
        listOf("🍎", "🍏", "🥦", "🥗", "🍌") to listOf("nutrition", "restaurant"),
        listOf("🍽", "🍴") to listOf("restaurant"),
        listOf("😴", "🛌", "💤") to listOf("bedtime", "bed"),
        listOf("💊") to listOf("pill"),
        listOf("🎮", "🕹") to listOf("sports_esports", "videogame_asset_off"),
        listOf("📺") to listOf("tv_off"),
        listOf("🎵", "🎶", "🎸", "🎹") to listOf("music_note"),
        listOf("🎨", "🖌") to listOf("palette", "brush"),
        listOf("💰", "🐷", "💶") to listOf("savings", "money_off"),
        listOf("🙂", "😊", "😀", "😄") to listOf("mood"),
        listOf("🎉", "🥳") to listOf("celebration"),
        listOf("🤝") to listOf("handshake"),
        listOf("👥", "👫") to listOf("groups"),
        listOf("📞", "☎") to listOf("call"),
        listOf("🧹", "🧽") to listOf("cleaning_services"),
        listOf("🚿") to listOf("shower"),
        listOf("🐶", "🐱", "🐕", "🐈") to listOf("pets"),
        listOf("📷", "📸") to listOf("photo_camera"),
        listOf("🌍", "🌎", "🌏") to listOf("language", "eco"),
        listOf("✋", "🖐") to listOf("front_hand"),
        listOf("🚫", "⛔") to listOf("block", "cancel"),
    )

    /**
     * Woorden → iconen. Een woord zonder spatie telt als het begin van een woord in de tekst
     * ("ontspan" vindt "ontspannen"); met spatie als letterlijke woordgroep.
     */
    private val WORDS: List<Pair<List<String>, List<String>>> = listOf(
        listOf("houding", "rechtop", "rug", "zit", "staan") to listOf("accessibility_new", "straighten", "self_improvement"),
        listOf("recht") to listOf("straighten", "accessibility_new"),
        listOf("schouder", "ontspan", "kaak", "spier", "rust") to listOf("spa", "self_improvement", "mood"),
        listOf("adem", "lucht") to listOf("air", "self_improvement", "spa"),
        listOf("water", "drink", "dorst") to listOf("water_drop", "local_drink"),
        listOf("alcohol", "bier", "wijn") to listOf("no_drinks"),
        listOf("rook", "roken", "sigaret", "vape") to listOf("smoke_free"),
        listOf("snoep", "suiker", "snack", "chips") to listOf("no_food"),
        listOf("eten", "maaltijd", "lunch", "ontbijt", "diner") to listOf("restaurant", "nutrition"),
        listOf("fruit", "groente", "gezond") to listOf("nutrition", "restaurant"),
        listOf("slaap", "slapen", "nacht") to listOf("bedtime", "bed", "nightlight"),
        listOf("medit", "mindful", "aandacht", "in het nu") to listOf("self_improvement", "eco", "psychology"),
        listOf("wandel", "lopen", "stappen") to listOf("directions_walk", "park"),
        listOf("hardlop", "rennen", "beweg", "bewogen") to listOf("directions_run", "directions_walk", "fitness_center"),
        listOf("sport", "gym", "trainen", "fitness", "kracht") to listOf("fitness_center", "directions_run"),
        listOf("medicijn", "pil", "vitamine", "tablet") to listOf("pill"),
        listOf("ogen", "oog", "scherm", "kijk", "gekeken", "weggekeken") to listOf("visibility", "laptop_mac"),
        listOf("focus", "gefocust", "taak", "doel", "concentr") to listOf("adjust", "task_alt", "psychology"),
        listOf("single", "tegelijk", "één ding") to listOf("task_alt", "adjust"),
        listOf("uitstel", "belangrijk", "deadline") to listOf("timer", "task_alt", "hourglass_top"),
        listOf("denk", "gedacht", "piek", "gepieker", "mindset", "positief") to listOf("psychology", "wb_sunny", "mood"),
        listOf("idee", "creatief") to listOf("lightbulb", "palette"),
        listOf("lees", "lezen", "boek") to listOf("menu_book"),
        listOf("schrijf", "schrijven", "dagboek", "journal") to listOf("edit_note"),
        listOf("werk", "kantoor") to listOf("work", "laptop_mac"),
        listOf("leer", "studie", "studeren", "school") to listOf("school", "menu_book"),
        listOf("geduld", "wacht") to listOf("hourglass_top"),
        listOf("telefoon", "mobiel", "gsm", "smartphone") to listOf("mobile_off", "mobile", "notifications_off", "do_not_disturb_on"),
        listOf("scroll", "instagram", "tiktok", "internet", "social media") to listOf("wifi_off", "mobile_off"),
        listOf("melding", "notific") to listOf("notifications_off"),
        listOf("tv", "netflix", "serie") to listOf("tv_off"),
        listOf("game", "gamen", "gaming") to listOf("videogame_asset_off", "sports_esports"),
        listOf("liefde", "aardig", "lief", "zelfcompassie", "jezelf") to listOf("favorite", "volunteer_activism", "mood"),
        listOf("blij", "glimlach", "lach", "dankbaar") to listOf("mood", "celebration"),
        listOf("samen", "help", "vriendelijk") to listOf("handshake", "volunteer_activism"),
        listOf("vriend", "sociaal", "familie") to listOf("groups", "forum"),
        listOf("praat", "gesprek", "contact") to listOf("forum", "call"),
        listOf("luister") to listOf("hearing", "forum"),
        listOf("bellen", "telefoneren") to listOf("call"),
        listOf("nagel", "bijt", "aanraken", "friemel", "krab") to listOf("do_not_touch", "front_hand"),
        listOf("geld", "kopen", "uitgeven", "shop") to listOf("money_off", "savings"),
        listOf("spaar", "sparen") to listOf("savings"),
        listOf("ochtend", "opstaan", "wakker") to listOf("wb_sunny"),
        listOf("avond") to listOf("nightlight"),
        listOf("bed") to listOf("bed", "bedtime"),
        listOf("opruim", "schoon", "poets") to listOf("cleaning_services"),
        listOf("douche") to listOf("shower"),
        listOf("kleding", "kleren") to listOf("checkroom"),
        listOf("wassen", "wasgoed") to listOf("local_laundry_service"),
        listOf("natuur", "duurzaam", "plant", "groen") to listOf("eco", "park"),
        listOf("buiten", "park", "frisse lucht") to listOf("park", "eco"),
        listOf("hond", "kat", "huisdier") to listOf("pets"),
        listOf("muziek", "instrument", "gitaar", "piano") to listOf("music_note"),
        listOf("teken", "schilder") to listOf("brush", "palette"),
        listOf("taal", "engels", "frans", "spaans", "duits") to listOf("language"),
        listOf("foto") to listOf("photo_camera"),
        listOf("vier", "feest") to listOf("celebration"),
        listOf("stop", "niet", "geen") to listOf("block", "cancel"),
    )
}
