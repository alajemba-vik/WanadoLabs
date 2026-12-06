package com.wanadolabs.ui.components

import com.wanadolabs.data.league.LeagueException
import com.wanadolabs.data.league.LeaguePolicy
import com.wanadolabs.data.league.LeagueProblem
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.problem_league_already_member
import wanadolabs.shared.generated.resources.problem_league_cannot_invite
import wanadolabs.shared.generated.resources.problem_league_create_limit
import wanadolabs.shared.generated.resources.problem_league_description_invalid
import wanadolabs.shared.generated.resources.problem_league_full
import wanadolabs.shared.generated.resources.problem_league_invite_limit
import wanadolabs.shared.generated.resources.problem_league_name_invalid
import wanadolabs.shared.generated.resources.problem_league_no_labs
import wanadolabs.shared.generated.resources.problem_league_not_a_member
import wanadolabs.shared.generated.resources.problem_league_not_eligible
import wanadolabs.shared.generated.resources.problem_league_not_owner
import wanadolabs.shared.generated.resources.problem_league_out_of_order
import wanadolabs.shared.generated.resources.problem_league_round_active
import wanadolabs.shared.generated.resources.problem_league_round_closed
import wanadolabs.shared.generated.resources.problem_league_sign_in

/** The words for a league failure (strings_social.xml, area C), for [dataProblemWords]. */
internal fun LeagueException.words(): UiText =
    when (problem) {
        LeagueProblem.SIGN_IN_FIRST -> UiText.Resource(Res.string.problem_league_sign_in)
        LeagueProblem.NAME_INVALID ->
            UiText.Resource(
                Res.string.problem_league_name_invalid,
                LeaguePolicy.NAME_LENGTH.first,
                LeaguePolicy.NAME_LENGTH.last,
            )
        LeagueProblem.DESCRIPTION_INVALID ->
            UiText.Resource(
                Res.string.problem_league_description_invalid,
                LeaguePolicy.DESCRIPTION_MAX,
            )
        LeagueProblem.CREATE_LIMIT ->
            UiText.Resource(Res.string.problem_league_create_limit, LeaguePolicy.CREATES_PER_WINDOW)
        LeagueProblem.INVITE_LIMIT ->
            UiText.Resource(Res.string.problem_league_invite_limit, LeaguePolicy.INVITES_PER_WINDOW)
        LeagueProblem.NOT_A_MEMBER -> UiText.Resource(Res.string.problem_league_not_a_member)
        LeagueProblem.NOT_OWNER -> UiText.Resource(Res.string.problem_league_not_owner)
        LeagueProblem.FULL -> UiText.Resource(Res.string.problem_league_full)
        LeagueProblem.ALREADY_MEMBER -> UiText.Resource(Res.string.problem_league_already_member)
        LeagueProblem.CANNOT_INVITE -> UiText.Resource(Res.string.problem_league_cannot_invite)
        LeagueProblem.ROUND_ACTIVE -> UiText.Resource(Res.string.problem_league_round_active)
        LeagueProblem.ROUND_CLOSED -> UiText.Resource(Res.string.problem_league_round_closed)
        LeagueProblem.NOT_ELIGIBLE -> UiText.Resource(Res.string.problem_league_not_eligible)
        LeagueProblem.OUT_OF_ORDER -> UiText.Resource(Res.string.problem_league_out_of_order)
        LeagueProblem.NO_LABS -> UiText.Resource(Res.string.problem_league_no_labs)
    }
