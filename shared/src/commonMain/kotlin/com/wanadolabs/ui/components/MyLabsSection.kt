package com.wanadolabs.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import com.wanadolabs.data.model.LabProgress
import com.wanadolabs.data.model.USER_LAB_PREFIX
import com.wanadolabs.data.model.UserLab
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.tile_my_labs
import wanadolabs.shared.generated.resources.tile_my_labs_empty
import wanadolabs.shared.generated.resources.tile_my_labs_loading

/**
 * "My labs": the labs a person made in Lab Studio, as the same tiles wherever they appear (Home and
 * Profile). Made labs are labs too, so each opens like one. [instead] replaces the list, e.g. with
 * an invitation to sign in; [footer] follows it.
 */
@Composable
fun MyLabsSection(
    labs: List<UserLab>,
    progress: LabProgress,
    onOpenLab: (String) -> Unit,
    modifier: Modifier = Modifier,
    titleStyle: TextStyle = Type.title,
    syncing: Boolean = false,
    instead: (@Composable () -> Unit)? = null,
    footer: @Composable ColumnScope.() -> Unit = {},
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.md)) {
        Txt(
            stringResource(Res.string.tile_my_labs),
            titleStyle,
            modifier = Modifier.semantics { heading() },
        )
        when {
            instead != null -> instead()
            labs.isEmpty() ->
                PaddedCard {
                    Txt(
                        stringResource(
                            if (syncing) Res.string.tile_my_labs_loading
                            else Res.string.tile_my_labs_empty
                        ),
                        Type.body,
                        Ink.ink2,
                    )
                }
            else ->
                labs.forEach { lab ->
                    SavedLabTile(lab, progress.stars(USER_LAB_PREFIX + lab.id), onOpenLab)
                }
        }
        footer()
    }
}
