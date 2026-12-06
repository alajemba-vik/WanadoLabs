package com.wanadolabs.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.wanadolabs.ui.components.FORM_PAGE_WIDTH
import com.wanadolabs.ui.components.HairlineDivider
import com.wanadolabs.ui.components.ListGroup
import com.wanadolabs.ui.components.ListRow
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopHeader
import com.wanadolabs.ui.components.WorkshopPage
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.licences_apache
import wanadolabs.shared.generated.resources.licences_compose
import wanadolabs.shared.generated.resources.licences_fonts
import wanadolabs.shared.generated.resources.licences_intro
import wanadolabs.shared.generated.resources.licences_koin
import wanadolabs.shared.generated.resources.licences_kotlin
import wanadolabs.shared.generated.resources.licences_ktor
import wanadolabs.shared.generated.resources.licences_made_with
import wanadolabs.shared.generated.resources.licences_ofl
import wanadolabs.shared.generated.resources.licences_settings
import wanadolabs.shared.generated.resources.settings_licences

/** The open-source projects WanadoLabs is built on, each with its licence. */
@Composable
fun LicencesScreen(onBack: () -> Unit) {
    WorkshopPage(
        maxWidth = FORM_PAGE_WIDTH,
        header = { WorkshopHeader(stringResource(Res.string.settings_licences), onBack) },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            Txt(stringResource(Res.string.licences_made_with), Type.bodyStrong)
            Txt(stringResource(Res.string.licences_intro), Type.body, Ink.ink2)
        }
        ListGroup(stringResource(Res.string.settings_licences)) {
            PROJECTS.forEachIndexed { index, (project, licence) ->
                if (index > 0) HairlineDivider()
                ListRow {
                    Column(
                        Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(Space.xxs),
                    ) {
                        Txt(stringResource(project), Type.bodyStrong)
                        Txt(stringResource(licence), Type.caption, Ink.muted)
                    }
                }
            }
        }
    }
}

/** Each project the app ships, and the licence it is used under. */
private val PROJECTS: List<Pair<StringResource, StringResource>> =
    listOf(
        Res.string.licences_kotlin to Res.string.licences_apache,
        Res.string.licences_compose to Res.string.licences_apache,
        Res.string.licences_koin to Res.string.licences_apache,
        Res.string.licences_ktor to Res.string.licences_apache,
        Res.string.licences_settings to Res.string.licences_apache,
        Res.string.licences_fonts to Res.string.licences_ofl,
    )
