package com.wanadolabs.core.lab

/**
 * The top-level keys of a lab file. The parser ([parseLab]) reads them, and Lab Studio writes some
 * of them (the id, field, chapter and order of an authored lab, and its title), so both use these
 * names. Keys inside a step or a goal are read in one place only and stay with their reader; a
 * part's are in [com.wanadolabs.core.field.PartSpecKey].
 */
object LabFileKey {
    const val ID = "id"
    const val FIELD = "field"
    /** The chapter the lab belongs to; the key keeps its first name. */
    const val PROJECT = "project"
    const val ORDER = "order"
    const val TITLE = "title"
    const val ACTIVITY = "activity"
    const val LEARNED = "learned"
    const val WORKSPACE = "workspace"
    const val INSTRUMENT = "instrument"
    const val PREPLACED = "preplaced"
    const val TRAY = "tray"
    const val STEPS = "steps"
    const val GOAL = "goal"
    const val OVERVIEW = "overview"
    const val REACTIONS = "reactions"
    const val RECOVER = "recover"
    /** Also the key of a solution recorded once per variant: [{"variants": [[…], […]]}]. */
    const val VARIANTS = "variants"
    const val HINTS = "hints"
    /**
     * Beside the lab's [HINTS]: for each hint, a condition that means its advice is already
     * followed (or null), so a free build's hints skip what is built.
     */
    const val HINTS_DONE = "hintsDone"
    const val WHAT_IF = "whatIf"
    const val CARD = "card"
    const val HIDE_VALUES = "hideValues"
    const val SOLUTION = "solution"
    const val SHOW_NETS_ON_DONE = "showNetsOnDone"
}
