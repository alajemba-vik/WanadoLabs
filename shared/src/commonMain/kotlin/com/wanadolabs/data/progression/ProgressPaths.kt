package com.wanadolabs.data.progression

/** Where progression lives in Firestore (docs/SOCIAL_BACKEND.md, section 4). */
internal object ProgressPaths {
    /** Joins the parts of a deterministic id, such as `lab~electronics~p1~01~3`. */
    const val SEPARATOR = "~"
    private const val COMMUNITY_KEY_PREFIX = "c$SEPARATOR"

    /** The collection of a learner's stars per lab, under [progress]. */
    const val LABS = "labs"

    /**
     * An official lab id (`electronics/p1/01`). The rules check the key form,
     * [OFFICIAL_LAB_KEY_PATTERN]; IdentityRulesMirrorTest checks the two agree.
     */
    val OFFICIAL_LAB_ID = Regex("^(electronics|hardware)/p[1-9][0-9]*/[0-9]+$")

    /** Mirrored by `progressOfficialLabKey()` in firebase/firestore.rules. */
    const val OFFICIAL_LAB_KEY_PATTERN = "^(electronics|hardware)~p[1-9][0-9]*~[0-9]+$"

    fun progress(uid: String) = "progress/$uid"

    fun lab(uid: String, labKey: String) = "${progress(uid)}/$LABS/$labKey"

    fun reward(uid: String, rewardId: String) = "${progress(uid)}/rewards/$rewardId"

    fun day(uid: String, day: Long) = "${progress(uid)}/days/$day"

    /** A lab's document id: an official id with `/` made `~`, or `c~` and a community lab's id. */
    fun labKey(kind: LabKind, labId: String): String =
        when (kind) {
            LabKind.OFFICIAL -> labId.replace("/", SEPARATOR)
            LabKind.COMMUNITY -> COMMUNITY_KEY_PREFIX + labId
        }
}
