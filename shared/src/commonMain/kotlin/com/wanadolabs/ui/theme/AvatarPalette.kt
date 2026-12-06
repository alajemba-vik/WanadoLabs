package com.wanadolabs.ui.theme

import androidx.compose.ui.graphics.Color
import com.wanadolabs.data.identity.Avatar

/** Only the identity card and avatar change colour; all scientific progress stays lavender. */
data class AvatarPalette(val surface: Color, val accent: Color) {
    companion object {
        /** Approved low-saturation tints, tested against the dark plum text. */
        fun forAvatar(avatar: Avatar): AvatarPalette =
            when (avatar) {
                Avatar.PUFF_PUFF -> AvatarPalette(Color(0xFFE0E9F6), Color(0xFF47698F))
                Avatar.PUFF_ORANGE -> AvatarPalette(Color(0xFFF7E8D5), Color(0xFF82572F))
                Avatar.PUFF_GREEN -> AvatarPalette(Color(0xFFDDEDE3), Color(0xFF376A53))
                Avatar.PUFF_YELLOW -> AvatarPalette(Color(0xFFF6EDCE), Color(0xFF78602A))
                Avatar.PUFF_PURPLE -> AvatarPalette(Color(0xFFEAE0F4), Ink.brandDark)
                Avatar.PUFF_PINK -> AvatarPalette(Color(0xFFF4E0E5), Color(0xFF86516A))
                Avatar.PUFF_RED -> AvatarPalette(Color(0xFFF5DFDA), Color(0xFF89483E))
            }
    }
}
