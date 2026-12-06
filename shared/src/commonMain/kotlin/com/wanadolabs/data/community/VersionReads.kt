package com.wanadolabs.data.community

import com.wanadolabs.data.remote.firestore.FirestoreClient
import com.wanadolabs.utils.Sha256

/**
 * Version [number] of lab [labId], read and checked before anything runs it: its lab file must
 * match the checksum written with it, and its format must be one this app can run. The rules let
 * only those allowed read it (docs/SOCIAL_BACKEND.md, section 7), so a locked lab fails here with
 * [CommunityProblem.UNAVAILABLE].
 */
internal suspend fun readVersion(
    firestore: FirestoreClient,
    labId: String,
    number: Int,
): CommunityLabVersion {
    val version =
        firestore.get<VersionDocument>(CommunityPaths.version(labId, number))?.data
            ?: throw CommunityException(CommunityProblem.UNAVAILABLE)
    if (version.listing.engineVersion > CommunityLimits.ENGINE_VERSION)
        throw CommunityException(CommunityProblem.NEEDS_NEWER_APP)
    if (Sha256.hex(version.spec.encodeToByteArray()) != version.checksum)
        throw CommunityException(CommunityProblem.DAMAGED)
    return CommunityLabVersion(
        labId = labId,
        number = number,
        spec = version.spec,
        checksum = version.checksum,
        title = version.listing.title,
        engineVersion = version.listing.engineVersion,
    )
}
