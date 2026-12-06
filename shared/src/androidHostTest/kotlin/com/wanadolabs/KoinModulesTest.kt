package com.wanadolabs

import com.wanadolabs.di.dataModule
import com.wanadolabs.di.platformModule
import com.wanadolabs.di.socialModule
import com.wanadolabs.di.studioModule
import com.wanadolabs.di.viewModelModule
import com.wanadolabs.ui.screens.lab.LabRequest
import com.wanadolabs.ui.screens.lab.LabViewModel
import com.wanadolabs.ui.screens.pathway.PathwayViewModel
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngine
import kotlin.test.Test
import kotlinx.coroutines.CoroutineScope
import org.koin.core.annotation.KoinExperimentalAPI
import org.koin.dsl.module
import org.koin.test.verify.definition
import org.koin.test.verify.injectedParameters
import org.koin.test.verify.verify

/** Every class the app asks Koin for can be built from what the modules declare. */
@OptIn(KoinExperimentalAPI::class)
class KoinModulesTest {
    @Test
    fun everyDefinitionHasItsDependencies() {
        module {
                includes(platformModule, dataModule, socialModule, studioModule, viewModelModule)
            }
            .verify(
                // The client is built by createHttpClient(), not its constructor, so what its
                // constructor takes needn't be declared. Background syncs get their own scope
                // where they are declared.
                extraTypes =
                    listOf(HttpClientEngine::class, HttpClientConfig::class, CoroutineScope::class),
                injections =
                    injectedParameters(
                        definition<PathwayViewModel>(String::class),
                        definition<LabViewModel>(LabRequest::class),
                    ),
            )
    }
}
