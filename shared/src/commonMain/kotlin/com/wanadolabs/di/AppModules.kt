package com.wanadolabs.di

import com.wanadolabs.BuildKonfig
import com.wanadolabs.core.field.FieldRegistry
import com.wanadolabs.data.activity.ActivityRepository
import com.wanadolabs.data.activity.ActivityRepositoryImpl
import com.wanadolabs.data.challenge.ChallengeInvitationRepository
import com.wanadolabs.data.challenge.ChallengeInvitationRepositoryImpl
import com.wanadolabs.data.challenge.ChallengeRepository
import com.wanadolabs.data.challenge.ChallengeRepositoryImpl
import com.wanadolabs.data.challenge.ChallengeResultSync
import com.wanadolabs.data.community.CommunityRepository
import com.wanadolabs.data.community.CommunityRepositoryImpl
import com.wanadolabs.data.community.ModerationRepository
import com.wanadolabs.data.community.ModerationRepositoryImpl
import com.wanadolabs.data.community.ModeratorRole
import com.wanadolabs.data.community.PublishingRepository
import com.wanadolabs.data.community.PublishingRepositoryImpl
import com.wanadolabs.data.identity.ProfileRepository
import com.wanadolabs.data.identity.ProfileRepositoryImpl
import com.wanadolabs.data.league.LeagueInvitationRepository
import com.wanadolabs.data.league.LeagueInvitationRepositoryImpl
import com.wanadolabs.data.league.LeagueRepository
import com.wanadolabs.data.league.LeagueRepositoryImpl
import com.wanadolabs.data.league.LeagueRoundRepository
import com.wanadolabs.data.league.LeagueRoundRepositoryImpl
import com.wanadolabs.data.link.PendingLinkStore
import com.wanadolabs.data.local.PreferencesManager
import com.wanadolabs.data.progression.ProgressionRepository
import com.wanadolabs.data.progression.ProgressionRepositoryImpl
import com.wanadolabs.data.remote.BundledPackSource
import com.wanadolabs.data.remote.RemotePackSource
import com.wanadolabs.data.remote.createHttpClient
import com.wanadolabs.data.remote.firestore.FirestoreClient
import com.wanadolabs.data.repository.AuthRepository
import com.wanadolabs.data.repository.AuthRepositoryImpl
import com.wanadolabs.data.repository.ContentRepository
import com.wanadolabs.data.repository.ContentRepositoryImpl
import com.wanadolabs.data.repository.ProgressRepository
import com.wanadolabs.data.repository.ProgressRepositoryImpl
import com.wanadolabs.data.repository.UserLabsRepository
import com.wanadolabs.data.repository.UserLabsRepositoryImpl
import com.wanadolabs.data.safety.AccountDeletion
import com.wanadolabs.data.safety.SafetyRepository
import com.wanadolabs.data.safety.SafetyRepositoryImpl
import com.wanadolabs.data.social.FollowUps
import com.wanadolabs.data.social.SocialFollowUps
import com.wanadolabs.fields.electronics.ElectronicsField
import com.wanadolabs.fields.electronics.render.ElectronicsRenderer
import com.wanadolabs.fields.hardware.HardwareField
import com.wanadolabs.fields.hardware.render.HardwareRenderer
import com.wanadolabs.navigation.LinkViewModel
import com.wanadolabs.studio.AiClient
import com.wanadolabs.studio.LabAuthor
import com.wanadolabs.ui.bench.RendererRegistry
import com.wanadolabs.ui.components.LearnerSafetyViewModel
import com.wanadolabs.ui.screens.account.AccountViewModel
import com.wanadolabs.ui.screens.account.DeletionViewModel
import com.wanadolabs.ui.screens.account.IdentityViewModel
import com.wanadolabs.ui.screens.activity.ActivityViewModel
import com.wanadolabs.ui.screens.activity.InvitationViewModel
import com.wanadolabs.ui.screens.activity.UnreadActivity
import com.wanadolabs.ui.screens.challenges.ChallengesViewModel
import com.wanadolabs.ui.screens.community.CommunityViewModel
import com.wanadolabs.ui.screens.home.HomeViewModel
import com.wanadolabs.ui.screens.lab.LabViewModel
import com.wanadolabs.ui.screens.leagues.LeagueViewModel
import com.wanadolabs.ui.screens.library.LibraryViewModel
import com.wanadolabs.ui.screens.moderation.ModerationViewModel
import com.wanadolabs.ui.screens.pathway.PathwayViewModel
import com.wanadolabs.ui.screens.settings.SettingsViewModel
import com.wanadolabs.ui.screens.settings.SocialSettingsViewModel
import com.wanadolabs.ui.screens.splash.SplashViewModel
import com.wanadolabs.ui.screens.studio.StudioPublishing
import com.wanadolabs.ui.screens.studio.StudioSession
import com.wanadolabs.ui.screens.studio.StudioViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.core.context.startKoin
import org.koin.core.module.dsl.singleOf
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.bind
import org.koin.dsl.module
import org.koin.mp.KoinPlatformTools

val dataModule = module {
    singleOf(::PreferencesManager)
    singleOf(::createHttpClient)
    single<ContentRepository> {
        // Packs come from the server when one is configured; the copy bundled with the app is the
        // fallback.
        val remote =
            if (BuildKonfig.PACKS_BASE_URL.isBlank()) BundledPackSource()
            else RemotePackSource(BuildKonfig.PACKS_BASE_URL, get())
        ContentRepositoryImpl(remote, BundledPackSource(), get())
    }
    // Its last parameter, the day, has a default the app uses; tests pass their own. Finished
    // labs also go to the learner's server progression (socialModule, area A).
    single<ProgressRepository> {
        ProgressRepositoryImpl(get(), get<ProgressionRepository>()::submitOfficialCompletion)
    }
    singleOf(::AuthRepositoryImpl) bind AuthRepository::class
    // Its third parameter, the project, has a default the app uses; tests pass their own.
    single { FirestoreClient(get(), get()) }
    singleOf(::UserLabsRepositoryImpl) bind UserLabsRepository::class
}

/**
 * The social and community repositories (docs/SOCIAL_BACKEND.md). Each area declares its own
 * definitions between its markers, so areas built in parallel never edit the same lines.
 */
val socialModule = module {
    // area A (identity, progression): begin
    // Their clock and day offset have defaults the app uses; tests pass their own.
    single<ProfileRepository> { ProfileRepositoryImpl(get(), get()) }
    single<ProgressionRepository> {
        // Sends run on the main thread, where the outbox is changed (see PendingCompletions).
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        ProgressionRepositoryImpl(get(), get(), get(), get(), scope).apply { syncOnSignIn() }
    }
    // area A: end
    // What one area's confirmed event sets off in the others (streak, XP, rank, activity). Made at
    // start, so ranks reached through official labs are announced too.
    single(createdAtStart = true) {
        SocialFollowUps(get(), get()).apply {
            announceRanksAfterSyncs(CoroutineScope(SupervisorJob() + Dispatchers.Main))
        }
    } bind FollowUps::class
    // area B (challenges, invitations): begin
    // Their clock parameter has a default the app uses; tests pass their own.
    single<ChallengeRepository> { ChallengeRepositoryImpl(get(), get(), get(), get(), get()) }
    single(createdAtStart = true) {
        ChallengeResultSync(get(), get(), CoroutineScope(SupervisorJob() + Dispatchers.Main))
    }
    single<ChallengeInvitationRepository> {
        ChallengeInvitationRepositoryImpl(get(), get(), get())
    }
    // area B: end
    // area C (leagues): begin
    // Their last parameter, the clock, has a default the app uses; tests pass their own.
    single<LeagueRepository> { LeagueRepositoryImpl(get(), get(), get()) }
    single<LeagueInvitationRepository> { LeagueInvitationRepositoryImpl(get(), get(), get()) }
    single<LeagueRoundRepository> { LeagueRoundRepositoryImpl(get(), get(), get(), get()) }
    // area C: end
    // area D (community library): begin
    singleOf(::CommunityRepositoryImpl) bind CommunityRepository::class
    // Its fourth parameter, the clock, has a default the app uses; tests pass their own.
    single<PublishingRepository> { PublishingRepositoryImpl(get(), get(), get()) }
    singleOf(::ModerationRepositoryImpl) bind ModerationRepository::class
    single { ModeratorRole(get(), get(), CoroutineScope(SupervisorJob() + Dispatchers.Main)) }
    // Sharing the lab open in Lab Studio outlives the screen, like the session it works on.
    singleOf(::StudioPublishing)
    // area D: end
    // area E (activity, safety, links): begin
    singleOf(::ActivityRepositoryImpl) bind ActivityRepository::class
    // The unread count every bell shows.
    singleOf(::UnreadActivity)
    // Its third parameter, the clock, has a default the app uses; tests pass their own.
    single<SafetyRepository> { SafetyRepositoryImpl(get(), get()) }
    singleOf(::AccountDeletion)
    singleOf(::PendingLinkStore)
    // area E: end
}

val studioModule = module {
    singleOf(::AiClient)
    singleOf(::LabAuthor)
    // Lab Studio's conversation outlives its screen, so a draft can be tried on the bench and
    // resumed.
    singleOf(::StudioSession)
}

val viewModelModule = module {
    viewModelOf(::SplashViewModel)
    viewModelOf(::HomeViewModel)
    // Screens that show one workshop or one lab pass its id: koinViewModel { parametersOf(id) }.
    // Koin fills that String constructor parameter from the parameters.
    viewModelOf(::PathwayViewModel)
    viewModelOf(::LabViewModel)
    viewModelOf(::SettingsViewModel)
    viewModelOf(::AccountViewModel)
    viewModelOf(::StudioViewModel)
    viewModelOf(::CommunityViewModel)
    viewModelOf(::IdentityViewModel)
    viewModelOf(::LibraryViewModel)
    single { com.wanadolabs.ui.screens.PageMemory() }
    viewModelOf(::ChallengesViewModel)
    viewModelOf(::LeagueViewModel)
    viewModelOf(::ActivityViewModel)
    viewModelOf(::InvitationViewModel)
    viewModelOf(::SocialSettingsViewModel)
    viewModelOf(::LearnerSafetyViewModel)
    viewModelOf(::DeletionViewModel)
    viewModelOf(::LinkViewModel)
    viewModelOf(::ModerationViewModel)
}

/** The subjects the bench can teach. To add a workshop, register its field and renderer here. */
fun registerFields() {
    FieldRegistry.register(ElectronicsField)
    RendererRegistry.register(ElectronicsField.id, ElectronicsRenderer)
    FieldRegistry.register(HardwareField)
    RendererRegistry.register(HardwareField.id, HardwareRenderer)
}

/**
 * Starts dependency injection. Each platform's entry point calls this once, before showing
 * [com.wanadolabs.App].
 */
fun initKoin() {
    // An Android activity is created again on rotation; Koin is started only the first time.
    if (KoinPlatformTools.defaultContext().getOrNull() != null) return
    registerFields()
    startKoin {
        modules(platformModule, dataModule, socialModule, studioModule, viewModelModule)
    }
}
