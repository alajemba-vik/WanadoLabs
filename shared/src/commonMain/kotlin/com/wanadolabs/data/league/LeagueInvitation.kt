package com.wanadolabs.data.league

import kotlin.time.Instant
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Where an invitation is in its life. A link is [ACTIVE] until revoked; a direct invitation is
 * [PENDING] until its recipient accepts or declines, or the owner revokes it. Expiry is not a
 * state: it follows from [LeagueInvitation.expiresAt].
 */
@Serializable
enum class LeagueInvitationState {
    @SerialName("active") ACTIVE,
    @SerialName("pending") PENDING,
    @SerialName("accepted") ACCEPTED,
    @SerialName("declined") DECLINED,
    @SerialName("revoked") REVOKED,
}

/**
 * An invitation into a league, made by its owner. A link invitation's [id] is its token, the secret
 * that lets anyone holding it join (the link is `/l/{token}`); a direct invitation is for
 * [recipientId] only. [leagueName] and [emblem] are what the league showed when the invitation was
 * made, so someone not yet a member can see where it leads.
 *
 * Invitations speak for the owner who made them: once ownership passes to someone else, they no
 * longer let anyone in.
 */
data class LeagueInvitation(
    val id: String,
    val leagueId: String,
    val inviterId: String,
    val recipientId: String?,
    val state: LeagueInvitationState,
    val maxUses: Int,
    val uses: Int,
    val leagueName: String,
    val emblem: LeagueEmblem,
    /** The league's description when the invitation was made; empty when it had none. */
    val description: String = "",
    /** Its members when the invitation was made; null on invitations made before this was kept. */
    val memberCount: Int? = null,
    val createdAt: Instant,
) {
    val isLink: Boolean
        get() = recipientId == null

    val expiresAt: Instant
        get() = createdAt + LeaguePolicy.INVITATION_TIME
}
