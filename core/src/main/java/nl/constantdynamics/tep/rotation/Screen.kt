package nl.constantdynamics.tep.rotation

import nl.constantdynamics.tep.sync.SourceId

/**
 * Every screen Tep can show. Orbit has six, each showing one thing; the other apps one each. Screens with the same
 * [weightKey] share one "how often" slider; Words of Wisdom, the photo frame and the Tijdlijn each have their own.
 * The Tijdlijn needs no app and no phone: its events come with Tep (module :geschiedenis).
 */
enum class Screen(val source: SourceId, val label: String, val weightKey: String = source.id) {
    ORBIT_NOW(SourceId.ORBIT, "Orbit · nu"),
    ORBIT_TASKS(SourceId.ORBIT, "Orbit · taken"),
    ORBIT_AGENDA(SourceId.ORBIT, "Orbit · week"),
    ORBIT_PLAN(SourceId.ORBIT, "Orbit · je dag"),
    ORBIT_GOALS(SourceId.ORBIT, "Orbit · weekdoelen"),
    ORBIT_COUNTDOWN(SourceId.ORBIT, "Orbit · aftellen"),
    RACER(SourceId.HABITRACER, "HabitRacer · circuit"),
    RACER_STOPWATCH(SourceId.HABITRACER, "HabitRacer · stopwatch"),
    BATTLE(SourceId.HABITBATTLE, "Habit Battle"),
    DHD(SourceId.DHD, "Daily Happy Drawing"),
    WISDOM(SourceId.TEP, "Words of Wisdom", "wisdom"),
    PHOTOS(SourceId.TEP, "Fotolijst", "photos"),
    POWERBOOSTER(SourceId.POWERBOOSTER, "Power Booster"),
    TIJDLIJN(SourceId.TEP, "HistoRoads", "tijdlijn"),

    /** Ffeerder: each time another life lesson from your categories, the first one of the day the tip of the day. */
    FFEERDER(SourceId.FFEERDER, "Ffeerder"),

    /**
     * Memorytrimmert's two screens. They are not in the rotation: they come up as important moments only, "Onthoud dit"
     * when a challenge starts and "Wat was het?" a few minutes later (see geheugen/logic/TepPlan.kt).
     */
    MEMORY_REMEMBER(SourceId.MEMORYTRIMMERT, "Memorytrimmert · onthoud dit"),
    MEMORY_ASK(SourceId.MEMORYTRIMMERT, "Memorytrimmert · wat was het?"),
    ;

    /** Shown only as an important moment, never drawn in the rotation or offered as a dot. */
    val momentOnly: Boolean get() = source == SourceId.MEMORYTRIMMERT
}
