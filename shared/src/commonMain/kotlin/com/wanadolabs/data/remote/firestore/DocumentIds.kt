package com.wanadolabs.data.remote.firestore

import com.wanadolabs.data.secureRandomBytes

/**
 * Identifiers the app makes itself, from the platform's secure random generator, written in the 64
 * URL-safe characters so they fit in a document path and a link unchanged.
 */
object DocumentIds {
    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
    private const val CHAR_MASK = 0x3f
    /** 20 characters, 120 bits: Firestore's own automatic ids are as long. */
    const val DOCUMENT_ID_LENGTH = 20
    /** 22 characters, 132 bits: at least the 128 bits an unguessable link needs. */
    const val TOKEN_LENGTH = 22

    /** A new id for a document whose id carries no meaning (a lab, a challenge, a league). */
    fun newDocumentId(): String = random(DOCUMENT_ID_LENGTH)

    /**
     * A new invitation token. Knowing it is what lets someone accept the invitation, so it is never
     * derived from anything and never shown beside a guessable id.
     */
    fun newToken(): String = random(TOKEN_LENGTH)

    /** Whether [text] could be a token [newToken] made; cheap to check before any network call. */
    fun isToken(text: String): Boolean = text.length == TOKEN_LENGTH && text.all { it in ALPHABET }

    /** [length] characters, each from one secure random byte's low 6 bits (no bias: 256 = 4·64). */
    private fun random(length: Int): String =
        secureRandomBytes(length).map { ALPHABET[it.toInt() and CHAR_MASK] }.joinToString("")
}
