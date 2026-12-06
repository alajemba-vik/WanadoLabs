package com.wanadolabs.identity

import com.wanadolabs.data.identity.Avatar
import com.wanadolabs.data.identity.DisplayNamePolicy
import com.wanadolabs.data.identity.UsernamePolicy
import com.wanadolabs.data.progression.LabKind
import com.wanadolabs.data.progression.ProgressPaths
import com.wanadolabs.data.progression.RewardLedger
import com.wanadolabs.data.progression.RewardSource
import com.wanadolabs.data.progression.RewardTerms
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Area A's rules repeat lists, patterns and names the app decides; RulesMirrorTest covers the
 * numbers, this the rest. Each must match its Kotlin twin, or the rules refuse what the app sends.
 */
class IdentityRulesMirrorTest {
    private val rules = rulesFile().readText()

    @Test
    fun reservedUsernamesAndAvatarsAreTheApps() {
        assertEquals(UsernamePolicy.RESERVED, listFunction("usernameReserved"))
        assertEquals(Avatar.entries.map { it.id }, listFunction("avatarIds"))
    }

    @Test
    fun patternsAreTheApps() {
        assertEquals(
            ProgressPaths.OFFICIAL_LAB_KEY_PATTERN,
            stringFunction("progressOfficialLabKey"),
        )
        assertTrue("name.matches('${UsernamePolicy.CHARACTERS_PATTERN}')" in rules)
        assertTrue("name.matches(\"${DisplayNamePolicy.CHARACTERS_PATTERN}\")" in rules)
    }

    @Test
    fun officialLabIdsAndKeysAgree() {
        val key = Regex(ProgressPaths.OFFICIAL_LAB_KEY_PATTERN)
        for (id in listOf("electronics/p1/01", "hardware/p4/16")) {
            assertTrue(ProgressPaths.OFFICIAL_LAB_ID.matches(id))
            assertTrue(key.matches(ProgressPaths.labKey(LabKind.OFFICIAL, id)))
        }
        assertFalse(ProgressPaths.OFFICIAL_LAB_ID.matches("user:abc"))
        assertFalse(ProgressPaths.OFFICIAL_LAB_ID.matches("electronics/p0/00"))
        assertFalse(key.matches("electronics~p0~00"))
    }

    @Test
    fun rewardIdsAndLimitsAreNamedAsTheRulesNameThem() {
        for (source in RewardSource.entries) {
            assertTrue("reward.source == '${source.id}'" in rules, source.id)
        }
        assertTrue("withinRateLimit('${RewardTerms.CHALLENGE_XP_ACTION}'" in rules)
        assertTrue("withinRateLimit('${RewardTerms.COMMUNITY_XP_ACTION}'" in rules)
        assertEquals("lab~electronics~p1~01~3", RewardLedger.labRewardId("electronics~p1~01", 3))
        assertTrue("'lab~' + labKey + '~' + string(lab.stars)" in rules)
        assertEquals("challenge~c1", RewardLedger.rewardId(RewardSource.CHALLENGE, "c1"))
        assertTrue("rewardId == 'challenge~' + reward.entityId" in rules)
    }

    /** The quoted items of `function name() { return [...]; }`. */
    private fun listFunction(name: String): List<String> {
        val body = Regex("""function $name\(\)\s*\{\s*return \[([^\]]*)\];""").find(rules)
        val items = requireNotNull(body) { "No list function $name() in the rules" }.groupValues[1]
        return Regex("'([^']*)'").findAll(items).map { it.groupValues[1] }.toList()
    }

    /** The string `function name() { return '...'; }` returns. */
    private fun stringFunction(name: String): String {
        val body = Regex("""function $name\(\)\s*\{\s*return '([^']*)';""").find(rules)
        return requireNotNull(body) { "No string function $name() in the rules" }.groupValues[1]
    }

    private fun rulesFile(): File =
        listOf("firebase", "../firebase", "../../firebase")
            .map { File(it, "firestore.rules") }
            .firstOrNull { it.isFile } ?: error("firebase/firestore.rules not found")
}
