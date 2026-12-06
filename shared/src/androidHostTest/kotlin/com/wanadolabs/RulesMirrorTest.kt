package com.wanadolabs

import com.wanadolabs.core.lab.LabRunner
import com.wanadolabs.data.challenge.ChallengePolicy
import com.wanadolabs.data.challenge.ChallengeSequence
import com.wanadolabs.data.community.CommunityLimits
import com.wanadolabs.data.identity.DisplayNamePolicy
import com.wanadolabs.data.identity.UsernamePolicy
import com.wanadolabs.data.league.LeaguePolicy
import com.wanadolabs.data.model.SavedLabPart
import com.wanadolabs.data.progression.LeaguePointsPolicy
import com.wanadolabs.data.progression.LearnerDay
import com.wanadolabs.data.progression.RewardPolicy
import com.wanadolabs.data.remote.firestore.RateLimits
import com.wanadolabs.data.safety.SafetyPolicy
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The security rules repeat numbers the app decides (rewards, limits), because they check every
 * write without server code. Each rules constant, a function such as `function xpPerStar() { return
 * 10; }`, must equal its Kotlin twin, and every such constant must be listed here.
 */
class RulesMirrorTest {
    /** Each rules constant and the Kotlin value it mirrors. Areas add theirs in their section. */
    private val mirrored: Map<String, Long> =
        mapOf(
                "xpPerStar" to RewardPolicy.XP_PER_STAR,
                "challengeXpPerLab" to RewardPolicy.CHALLENGE_XP_PER_LAB,
                "challengeRewardsPerDay" to RewardPolicy.CHALLENGE_REWARDS_PER_DAY,
                "communityLabXp" to RewardPolicy.COMMUNITY_LAB_XP,
                "communityRewardsPerDay" to RewardPolicy.COMMUNITY_REWARDS_PER_DAY,
                "contributionXp" to RewardPolicy.CONTRIBUTION_XP,
                "leagueFinishPoints" to LeaguePointsPolicy.FINISH_POINTS,
                "leaguePointsPerStar" to LeaguePointsPolicy.POINTS_PER_STAR,
                "rateWindowHours" to RateLimits.WINDOW.inWholeHours.toInt(),
                "labTitleMax" to SavedLabPart.TITLE.maxLength,
                "labBlurbMax" to SavedLabPart.BLURB.maxLength,
                "labPictureMax" to SavedLabPart.PICTURE.maxLength,
                "labFileMax" to SavedLabPart.LAB_FILE.maxLength,
                // area A (identity, progression): begin
                "usernameMinLength" to UsernamePolicy.MIN_LENGTH,
                "usernameMaxLength" to UsernamePolicy.MAX_LENGTH,
                "usernameChangeDays" to UsernamePolicy.CHANGE_INTERVAL.inWholeDays.toInt(),
                "displayNameMinLength" to DisplayNamePolicy.MIN_LENGTH,
                "displayNameMaxLength" to DisplayNamePolicy.MAX_LENGTH,
                "displayNameMaxDigitRun" to DisplayNamePolicy.MAX_DIGIT_RUN,
                "progressOffsetMinMinutes" to LearnerDay.MIN_OFFSET.inWholeMinutes.toInt(),
                "progressOffsetMaxMinutes" to LearnerDay.MAX_OFFSET.inWholeMinutes.toInt(),
                "progressOffsetStepMinutes" to LearnerDay.OFFSET_STEP.inWholeMinutes.toInt(),
                "progressOffsetChangeDays" to LearnerDay.OFFSET_CHANGE_INTERVAL.inWholeDays.toInt(),
                "progressMaxStars" to LabRunner.MAX_STARS,
                // area A: end
                // area B (challenges, invitations): begin
                "challengeDays" to ChallengePolicy.LIFETIME.inWholeDays.toInt(),
                "challengeInvitationDays" to
                    ChallengePolicy.INVITATION_LIFETIME.inWholeDays.toInt(),
                "challengeMinParticipants" to ChallengePolicy.MIN_PARTICIPANTS,
                "challengeMaxParticipants" to ChallengePolicy.MAX_PARTICIPANTS,
                "challengeShortLength" to ChallengeSequence.LENGTHS.first(),
                "challengeLongLength" to ChallengeSequence.LENGTHS.last(),
                "challengeMaxDifficulty" to ChallengeSequence.MAX_DIFFICULTY,
                "challengesPerDay" to ChallengePolicy.CHALLENGES_PER_DAY,
                "challengeLinksPerDay" to ChallengePolicy.LINKS_PER_DAY,
                // area B: end
                // area C (leagues): begin
                "leagueNameMin" to LeaguePolicy.NAME_LENGTH.first,
                "leagueNameMax" to LeaguePolicy.NAME_LENGTH.last,
                "leagueDescriptionMax" to LeaguePolicy.DESCRIPTION_MAX,
                "leagueMemberLimitMin" to LeaguePolicy.MEMBER_LIMIT.first,
                "leagueMemberLimitMax" to LeaguePolicy.MEMBER_LIMIT.last,
                "leagueRoundDays" to LeaguePolicy.ROUND_TIME.inWholeDays.toInt(),
                "leagueInvitationDays" to LeaguePolicy.INVITATION_TIME.inWholeDays.toInt(),
                "leagueCreatesPerDay" to LeaguePolicy.CREATES_PER_WINDOW,
                "leagueInvitesPerDay" to LeaguePolicy.INVITES_PER_WINDOW,
                "leagueMaxDifficulty" to ChallengeSequence.MAX_DIFFICULTY,
                "leagueShortRound" to ChallengeSequence.LENGTHS.first(),
                "leagueLongRound" to ChallengeSequence.LENGTHS.last(),
                // area C: end
                // area D (community library): begin
                "communityTitleMin" to CommunityLimits.TITLE_MIN,
                "communityTitleMax" to CommunityLimits.TITLE_MAX,
                "communitySummaryMax" to CommunityLimits.SUMMARY_MAX,
                "communityDescriptionMax" to CommunityLimits.DESCRIPTION_MAX,
                "communityObjectivesMax" to CommunityLimits.OBJECTIVES_MAX,
                "communityDifficultyMax" to CommunityLimits.DIFFICULTY_MAX,
                "communityMinutesMax" to CommunityLimits.ESTIMATE_MAX.inWholeMinutes.toInt(),
                "communityStepsMax" to CommunityLimits.STEPS_MAX,
                "communityKeywordsMax" to CommunityLimits.KEYWORDS_MAX,
                "communityEngineVersion" to CommunityLimits.ENGINE_VERSION,
                "communityVersionsPerDay" to CommunityLimits.VERSIONS_PER_DAY,
                // area D: end
                // area E (activity, safety, links): begin
                "reportsPerDay" to SafetyPolicy.REPORTS_PER_DAY,
                "reportNoteMax" to SafetyPolicy.REPORT_NOTE_MAX,
                // area E: end
            )
            .mapValues { (_, value) -> value.toLong() }

    @Test
    fun rulesConstantsEqualTheAppsPolicy() {
        assertEquals(mirrored, rulesConstants())
    }

    @Test
    fun rewardWindowIsTheRateWindow() {
        // The daily reward caps are rate limits, so they count in the same window.
        assertEquals(RateLimits.WINDOW, RewardPolicy.REWARD_WINDOW)
    }

    /** Every `function name() { return <integer>; }` in firebase/firestore.rules. */
    private fun rulesConstants(): Map<String, Long> =
        CONSTANT.findAll(rulesFile().readText()).associate { match ->
            match.groupValues[1] to match.groupValues[2].toLong()
        }

    private fun rulesFile(): File =
        listOf("firebase", "../firebase", "../../firebase")
            .map { File(it, "firestore.rules") }
            .firstOrNull { it.isFile } ?: error("firebase/firestore.rules not found")

    private companion object {
        val CONSTANT = Regex("""function (\w+)\(\)\s*\{\s*return (-?\d+);\s*\}""")
    }
}
