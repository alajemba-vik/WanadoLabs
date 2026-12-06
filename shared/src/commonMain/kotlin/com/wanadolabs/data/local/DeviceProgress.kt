package com.wanadolabs.data.local

/**
 * Whose stars and streak the device shows. Progress made signed out belongs to nobody yet, and the
 * first account that signs in takes it, as its first sync takes the device's stars. When a
 * different account signs in later, the progress on the device is put aside under the account it
 * belongs to, and the new account gets back what was put aside for it (nothing, the first time on
 * this device), so one learner's Profile never shows another's stars.
 */
object DeviceProgress {
    /** The account the device's progress belongs to; missing until the first sign-in. */
    private const val OWNER = "progress.owner"

    /**
     * [uid] signed in (or was restored at launch): the device's progress becomes theirs, along with
     * what was put aside for them. Progress made signed out since stays, as it goes to this account
     * (with the guest's results still to send); where both have a lab, the newer stays.
     */
    fun claim(prefs: PreferencesManager, uid: String) {
        val owner = prefs.getString(OWNER)
        if (owner == uid) return
        if (owner != null) putAside(prefs, owner)
        bringBack(prefs, uid)
        prefs.putString(OWNER, uid)
    }

    /**
     * The account signed out: its progress is put aside for it, so a guest on this device starts
     * afresh and whoever signs in next takes only the guest's progress.
     */
    fun release(prefs: PreferencesManager) {
        val owner = prefs.getString(OWNER) ?: return
        putAside(prefs, owner)
        prefs.removeAll { it == OWNER }
    }

    private fun putAside(prefs: PreferencesManager, uid: String) {
        prefs.removeAll { LearnerKeys.isPutAsideFor(uid, it) }
        for (key in prefs.keys().filter(LearnerKeys::isAccountProgress)) {
            prefs.getString(key)?.let { prefs.putString(LearnerKeys.putAside(uid, key), it) }
        }
        prefs.removeAll(LearnerKeys::isAccountProgress)
    }

    private fun bringBack(prefs: PreferencesManager, uid: String) {
        val prefix = LearnerKeys.putAside(uid, "")
        for (stored in prefs.keys().filter { LearnerKeys.isPutAsideFor(uid, it) }) {
            val key = stored.removePrefix(prefix)
            if (prefs.getString(key) == null)
                prefs.getString(stored)?.let { prefs.putString(key, it) }
        }
        prefs.removeAll { LearnerKeys.isPutAsideFor(uid, it) }
    }
}
