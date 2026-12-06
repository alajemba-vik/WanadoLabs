package com.wanadolabs.community

import com.wanadolabs.data.community.CommunityWorkshop
import com.wanadolabs.data.community.LabArtwork
import com.wanadolabs.data.community.LabVisibility
import com.wanadolabs.data.community.ModerationReason
import com.wanadolabs.data.community.PublicationStatus
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.serialization.KSerializer

/**
 * The community rules name the same choices the app stores: approved artwork, workshops, moderation
 * reasons, statuses and visibilities. RulesMirrorTest covers the numbers; this covers the words, so
 * a value the app adds can't be refused by rules that never heard of it.
 */
class CommunityRulesTest {
    private val rules = areaD()

    @Test
    fun theRulesAcceptEveryChoiceTheAppStores() {
        assertEquals(names(LabArtwork.serializer()), listAfter("listing.artworkId in"))
        assertEquals(names(CommunityWorkshop.serializer()), listAfter("listing.workshop in"))
        assertEquals(
            names(ModerationReason.serializer()),
            listAfter("request.resource.data.reason in"),
        )
    }

    @Test
    fun everyStateTheRulesNameIsOneTheAppKnows() {
        val stored = names(PublicationStatus.serializer()) + names(LabVisibility.serializer())
        val quoted =
            Regex("""(?:status|visibility) (?:==|in) (\[[^\]]*]|'[a-z_]+')""")
                .findAll(rules)
                .flatMap { QUOTED.findAll(it.groupValues[1]).map { word -> word.groupValues[1] } }
                .toSet()
        assertTrue(quoted.isNotEmpty())
        assertTrue(stored.containsAll(quoted), "Unknown in the rules: ${quoted - stored.toSet()}")
        // Waiting for validation is never stored: the rules accept a version with its report.
        assertTrue("pending_validation" !in quoted)
    }

    private fun <E : Enum<E>> names(serializer: KSerializer<E>): List<String> =
        (0 until serializer.descriptor.elementsCount).map(serializer.descriptor::getElementName)

    /** The quoted words of the list literal that follows [prefix] in the rules. */
    private fun listAfter(prefix: String): List<String> {
        val start = rules.indexOf(prefix)
        assertTrue(start >= 0, "'$prefix' is not in the rules")
        val list = rules.substring(rules.indexOf('[', start), rules.indexOf(']', start) + 1)
        return QUOTED.findAll(list).map { it.groupValues[1] }.toList()
    }

    /** Area D's section of firebase/firestore.rules. */
    private fun areaD(): String {
        val text =
            listOf("firebase", "../firebase", "../../firebase")
                .map { File(it, "firestore.rules") }
                .first { it.isFile }
                .readText()
        return text.substring(
            text.indexOf("// area D (community library): begin"),
            text.indexOf("// area D: end"),
        )
    }

    private companion object {
        val QUOTED = Regex("'([a-z_]+)'")
    }
}
