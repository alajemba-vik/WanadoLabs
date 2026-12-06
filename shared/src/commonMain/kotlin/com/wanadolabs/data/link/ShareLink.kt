package com.wanadolabs.data.link

import com.wanadolabs.data.remote.firestore.DocumentIds

/**
 * Where a shared link leads: a challenge invitation, a league invitation, a community lab or one of
 * the app's own labs. The same HTTPS address opens the app where it is installed (App Links,
 * Universal Links) and the web app everywhere else (firebase.json rewrites the routes to it). A
 * link carries only the invitation's token or the lab's random id: never an email, a uid or
 * anything guessable.
 */
sealed interface ShareLink {
    /** The id or token the link carries. */
    val key: String

    /** Which route the link takes. */
    val route: Route

    /** The address to share. */
    val url: String
        get() = "$SITE/${route.segment}/$key"

    /** A challenge invitation link, `/c/{token}`. */
    data class Challenge(val token: String) : ShareLink {
        override val key = token
        override val route = Route.CHALLENGE
    }

    /** A league invitation link, `/l/{token}`. */
    data class League(val token: String) : ShareLink {
        override val key = token
        override val route = Route.LEAGUE
    }

    /** A public or unlisted community lab, `/lab/{labId}`. */
    data class Lab(val labId: String) : ShareLink {
        override val key = labId
        override val route = Route.LAB
    }

    /**
     * One of the app's own labs, `/lab/{address}`, with the address as the web shows it:
     * electronics/p1/01 reads electronics-p1-01. It shares the route with [Lab]: a community lab's
     * id is a random 20 characters, an official address is a field, a chapter and a number.
     */
    data class OfficialLab(val address: String) : ShareLink {
        override val key = address
        override val route = Route.LAB
    }

    /** The first path segment of each route, as firebase.json and the app manifests list it. */
    enum class Route(val segment: String) {
        CHALLENGE("c"),
        LEAGUE("l"),
        LAB("lab"),
    }

    companion object {
        /** Where links point: the hosting site, which also serves the web app. */
        const val SITE = "https://wanadolabs.web.app"

        /** The privacy policy, on the same site. */
        const val PRIVACY_POLICY = "$SITE/privacy.html"

        /**
         * The destination of [link], or null when it is not one of the routes or its id can't be
         * one the app made. Any host is accepted: the platform only hands the app links for its own
         * domain, and the web app passes its own address, which may be a test host.
         */
        fun parse(link: String): ShareLink? {
            val path =
                link.trim().substringAfter("://", "").substringAfter('/', "").substringBefore('?')
            val segments = path.substringBefore('#').trimEnd('/').split('/')
            if (segments.size != 2) return null
            val (segment, key) = segments
            return when (Route.entries.firstOrNull { it.segment == segment }) {
                Route.CHALLENGE -> Challenge(key).takeIf { DocumentIds.isToken(key) }
                Route.LEAGUE -> League(key).takeIf { DocumentIds.isToken(key) }
                Route.LAB ->
                    when {
                        isDocumentId(key) -> Lab(key)
                        OFFICIAL_ADDRESS.matches(key) -> OfficialLab(key)
                        else -> null
                    }
                null -> null
            }
        }

        /**
         * An official lab's address: a field, its chapter and the lab's number, electronics-p1-01.
         */
        private val OFFICIAL_ADDRESS = Regex("[a-z]+-p[0-9]+-[0-9]+")

        /** Whether [text] could be an id [DocumentIds.newDocumentId] made. */
        private fun isDocumentId(text: String): Boolean =
            text.length == DocumentIds.DOCUMENT_ID_LENGTH && text.all(::isIdCharacter)

        private fun isIdCharacter(char: Char): Boolean =
            char in 'A'..'Z' || char in 'a'..'z' || char in '0'..'9' || char == '-' || char == '_'
    }
}
