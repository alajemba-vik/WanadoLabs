package com.wanadolabs.identity

import com.wanadolabs.data.identity.Avatar
import com.wanadolabs.data.identity.DisplayNamePolicy
import com.wanadolabs.data.identity.ProfileProblem
import com.wanadolabs.data.identity.UsernamePolicy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** What usernames, display names and avatars may be. */
class IdentityPolicyTest {
    @Test
    fun usernamesAreTrimmedAndLowerCasedNeverTransliterated() {
        assertEquals("ada_l", UsernamePolicy.normalise("  Ada_L "))
        assertNull(UsernamePolicy.problemWith("ada_l"))
        assertEquals(ProfileProblem.USERNAME_CHARACTERS, UsernamePolicy.problemWith("adé"))
        assertEquals(ProfileProblem.USERNAME_CHARACTERS, UsernamePolicy.problemWith("ada l"))
    }

    @Test
    fun usernamesHaveBoundsAndReservedNames() {
        assertEquals(ProfileProblem.USERNAME_TOO_SHORT, UsernamePolicy.problemWith("ad"))
        assertNull(UsernamePolicy.problemWith("a".repeat(UsernamePolicy.MAX_LENGTH)))
        assertEquals(
            ProfileProblem.USERNAME_TOO_LONG,
            UsernamePolicy.problemWith("a".repeat(UsernamePolicy.MAX_LENGTH + 1)),
        )
        for (name in listOf("admin", "puff_puff", "wanadolabs", "moderator")) {
            assertEquals(ProfileProblem.USERNAME_RESERVED, UsernamePolicy.problemWith(name))
        }
    }

    @Test
    fun displayNamesAreAliasesWithoutContactDetails() {
        assertEquals("Ada L.", DisplayNamePolicy.normalise("  Ada   L. "))
        assertNull(DisplayNamePolicy.problemWith("Ada L."))
        assertNull(DisplayNamePolicy.problemWith("R2-D2 fan 1984"))
        assertEquals(ProfileProblem.DISPLAY_NAME_LENGTH, DisplayNamePolicy.problemWith("A"))
        assertEquals(ProfileProblem.DISPLAY_NAME_CHARACTERS, DisplayNamePolicy.problemWith(".Ada"))
        assertEquals(ProfileProblem.DISPLAY_NAME_CHARACTERS, DisplayNamePolicy.problemWith("a@b"))
        for (contact in listOf("call 07123", "www ada", "httpada", "ada.com", "ada.io now")) {
            assertEquals(
                ProfileProblem.DISPLAY_NAME_CONTACT,
                DisplayNamePolicy.problemWith(contact),
            )
        }
    }

    @Test
    fun blockedWordsAreCaughtThroughDisguisesButInnocentWordsPass() {
        for (rude in listOf("Sh1t happens", "f.u.c.k", "the d1ck")) {
            assertEquals(ProfileProblem.DISPLAY_NAME_WORDS, DisplayNamePolicy.problemWith(rude))
        }
        for (fine in listOf("Grape juice", "Hancock", "Dickens fan", "Scunthorpe Sam")) {
            assertNull(DisplayNamePolicy.problemWith(fine), fine)
        }
    }

    @Test
    fun avatarsAreReadByTheirIds() {
        assertEquals(Avatar.PUFF_PUFF, Avatar.withId("puff-puff"))
        assertNull(Avatar.withId("upload-1"))
        assertEquals(Avatar.entries.size, Avatar.entries.map { it.id }.toSet().size)
    }
}
