package com.wanadolabs.activity

import com.wanadolabs.data.activity.ActivityCategory
import com.wanadolabs.data.activity.ActivityWriter
import com.wanadolabs.data.activity.ResourceKind
import com.wanadolabs.data.activity.storedCode
import com.wanadolabs.data.safety.ReportKind
import com.wanadolabs.data.safety.ReportReason
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The rules list the activity categories, by who may write them, and the report reasons, as code
 * lists (`function activityPeerCategories() { return [...]; }`). Each must equal its Kotlin enum,
 * or the rules would refuse what the app sends.
 */
class ActivityRulesListsTest {
    private val rules = rulesFile().readText()

    @Test
    fun categoriesByWriterMatchTheRules() {
        for ((function, writer) in WRITERS) assertEquals(
            ActivityCategory.entries.filter { it.writer == writer }.map { it.code },
            listIn(function),
            function,
        )
    }

    @Test
    fun eachCategoryOpensTheKindItsPrefixNames() {
        // activityResourceKind() in the rules decides the kind from the code's prefix.
        val byPrefix =
            mapOf(
                "challenge_" to ResourceKind.CHALLENGE,
                "league_" to ResourceKind.LEAGUE,
                "publication_" to ResourceKind.COMMUNITY_LAB,
            )
        for (category in ActivityCategory.entries) {
            val expected =
                byPrefix.entries.firstOrNull { category.code.startsWith(it.key) }?.value
                    ?: ResourceKind.PROFILE
            assertEquals(expected, category.resource, category.code)
        }
    }

    @Test
    fun reportReasonsMatchTheRules() {
        assertEquals(ReportReason.entries.map { it.storedCode() }, listIn("reportReasons"))
        // The rules refuse the lab-only reasons for a learner.
        assertEquals(
            listOf("misleading_science", "broken"),
            ReportReason.entries.filter { ReportKind.LEARNER !in it.kinds }.map { it.storedCode() },
        )
    }

    /** The strings in the list `function [name]() { return [...]; }` returns. */
    private fun listIn(name: String): List<String> {
        val body =
            Regex("""function $name\(\)\s*\{\s*return \[([^\]]*)\];""").find(rules)?.groupValues[1]
                ?: error("No list function $name in the rules")
        return Regex("'([^']*)'").findAll(body).map { it.groupValues[1] }.toList()
    }

    private fun rulesFile(): File =
        listOf("firebase", "../firebase", "../../firebase")
            .map { File(it, "firestore.rules") }
            .firstOrNull { it.isFile } ?: error("firebase/firestore.rules not found")

    private companion object {
        val WRITERS =
            listOf(
                "activityPeerCategories" to ActivityWriter.PEER,
                "activityModeratorCategories" to ActivityWriter.MODERATOR,
                "activitySelfCategories" to ActivityWriter.SELF,
            )
    }
}
