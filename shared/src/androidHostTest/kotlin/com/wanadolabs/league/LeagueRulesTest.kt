package com.wanadolabs.league

import com.wanadolabs.data.league.LeagueEmblem
import com.wanadolabs.data.league.LeaguePolicy
import com.wanadolabs.data.league.storedName
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * What the league rules repeat that isn't a number (RulesMirrorTest checks the numbers): the emblem
 * catalogue and the contact-details pattern.
 */
class LeagueRulesTest {
    private val rules =
        listOf("firebase", "../firebase", "../../firebase")
            .map { File(it, "firestore.rules") }
            .first { it.isFile }
            .readText()

    @Test
    fun theRulesListEveryEmblemAndNothingElse() {
        val listed =
            Regex("""function leagueEmblems\(\) \{\s*return \[([^\]]*)\];""")
                .find(rules)!!
                .groupValues[1]
                .split(',')
                .map { it.trim().removeSurrounding("'") }
        assertEquals(LeagueEmblem.entries.map { it.storedName() }, listed)
    }

    @Test
    fun theRulesRefuseTheSameContactDetails() {
        assertTrue(rules.contains("(${LeaguePolicy.CONTACT_DETAILS})"))
    }
}
