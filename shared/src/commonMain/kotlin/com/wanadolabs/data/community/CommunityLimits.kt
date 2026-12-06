package com.wanadolabs.data.community

import com.wanadolabs.data.model.LAB_DESCRIPTION_MAX
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/**
 * Every limit on a community lab. The security rules refuse anything outside them (functions such
 * as `communityTitleMax()` in firebase/firestore.rules); RulesMirrorTest fails when a rules
 * constant differs from its twin here, so change both at once. The app checks first
 * ([LabListing.invalidPart]) so a person reads why rather than a bare refusal.
 */
object CommunityLimits {
    const val TITLE_MIN = 3
    const val TITLE_MAX = 80

    /** The one or two sentences a library card shows. */
    const val SUMMARY_MAX = 160

    /** The full description on the detail page: long, with paragraphs, never cut to fit a card. */
    const val DESCRIPTION_MAX = LAB_DESCRIPTION_MAX

    const val OBJECTIVES_MAX = 6

    /** Each objective's length. Checked by the app only: the rules can't loop over a list. */
    const val OBJECTIVE_MAX = 160

    /** Difficulty runs from 1 to this, matching the official chapters 1 to 4. */
    const val DIFFICULTY_MAX = 4

    /** The longest estimated duration an author may give. */
    val ESTIMATE_MAX: Duration = 120.minutes

    /** Steps in one lab file; the checker accepts labs well within this. */
    const val STEPS_MAX = 60

    /** Search keywords stored per lab (see [Keywords]). */
    const val KEYWORDS_MAX = 40

    /**
     * The lab-file format this app writes and can run. A version written by a newer app (a higher
     * number) is refused at start rather than run wrongly. Raise it, here and in the rules, when
     * the lab file changes in a way older apps can't read.
     */
    const val ENGINE_VERSION = 1

    /** New lab versions (including first ones) a learner may write per rate window. */
    const val VERSIONS_PER_DAY = 20

    /** The public labs a creator summary adds up, newest first. */
    const val CREATOR_LABS_COUNTED = 50

    /** The rate-limit action new versions count under (limits/{uid}/actions/{action}). */
    internal const val VERSION_ACTION = "labVersion"
}
