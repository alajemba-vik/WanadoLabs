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

    /** [uid] signed in (or was restored at launch): the device's progress becomes theirs. */
    fun claim(prefs: PreferencesManager, uid: String) {
        val owner = prefs.getString(OWNER)
        if (owner == uid) return
        if (owner != null) {
            putAside(prefs, owner)
            bringBack(prefs, uid)
        }
        prefs.putString(OWNER, uid)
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
            prefs.getString(stored)?.let { prefs.putString(stored.removePrefix(prefix), it) }
        }
        prefs.removeAll { LearnerKeys.isPutAsideFor(uid, it) }
    }
}
