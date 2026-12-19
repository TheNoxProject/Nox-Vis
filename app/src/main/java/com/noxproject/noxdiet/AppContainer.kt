package com.noxproject.noxdiet

import android.content.Context
import com.noxproject.noxdiet.ai.FallbackManager
import com.noxproject.noxdiet.ai.EditPlanner
import com.noxproject.noxdiet.ai.FoodResolver
import com.noxproject.noxdiet.ai.PendingProcessor
import com.noxproject.noxdiet.ai.PendingScheduler
import com.noxproject.noxdiet.ai.PhotoMealParser
import com.noxproject.noxdiet.ai.RepositoryPendingStore
import com.noxproject.noxdiet.ai.WeeklyInsight
import com.noxproject.noxdiet.ai.HttpTransport
import com.noxproject.noxdiet.ai.ProviderFactory
import com.noxproject.noxdiet.data.backup.BackupManager
import com.noxproject.noxdiet.data.db.DietDatabase
import com.noxproject.noxdiet.data.prefs.PreferencesManager
import com.noxproject.noxdiet.data.prefs.SecureKeyStore
import com.noxproject.noxdiet.data.repo.DietRepository
import com.noxproject.noxdiet.data.repo.FoodLibrary
import com.noxproject.noxdiet.data.seed.SeedLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * A small hand-written dependency container shared by every screen, the widget and the
 * background workers. Everything heavy is created lazily, on first use.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    /** For work that must outlive any single screen. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val preferences: PreferencesManager = PreferencesManager(appContext)
    val keyStore: SecureKeyStore by lazy { SecureKeyStore(appContext) }
    val database: DietDatabase by lazy { DietDatabase.create(appContext) }

    val dietRepository: DietRepository by lazy { DietRepository(database, preferences) }
    val foodLibrary: FoodLibrary by lazy { FoodLibrary(database.foodCacheDao(), database.foodSeedDao()) }
    val backupManager: BackupManager by lazy { BackupManager(database, preferences, keyStore) }
    val seedLoader: SeedLoader by lazy { SeedLoader(appContext, database, preferences) }

    val httpClient by lazy { HttpTransport.defaultClient() }
    val providerFactory: ProviderFactory by lazy { ProviderFactory(keyStore, preferences, httpClient) }
    val fallbackManager: FallbackManager by lazy {
        FallbackManager(providers = { needsImage -> providerFactory.build(needsImage) }, onInvalidKey = { keyStore.markInvalid(it) },
            onResult = { type, kind -> keyStore.recordUse(type, kind?.name ?: "OK") })
    }
    val foodResolver: FoodResolver by lazy {
        FoodResolver(
            library = foodLibrary,
            fallback = fallbackManager,
            cookingStyle = { preferences.current().profile.cookingStyle },
            enqueue = {
                dietRepository.enqueuePending(it)
                PendingScheduler.schedule(appContext)
            }
        )
    }
    val pendingProcessor: PendingProcessor by lazy {
        PendingProcessor(RepositoryPendingStore(dietRepository), foodResolver)
    }
    val editPlanner: EditPlanner by lazy { EditPlanner(fallbackManager) }
    val weeklyInsight: WeeklyInsight by lazy { WeeklyInsight(fallbackManager) }
    val photoParser: PhotoMealParser by lazy {
        PhotoMealParser(fallbackManager) { preferences.current().profile.cookingStyle }
    }
}

/** Convenience for screens, workers and the widget: `context.noxContainer()`. */
fun Context.noxContainer(): AppContainer = (applicationContext as NoxDietApp).container
