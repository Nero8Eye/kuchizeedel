package io.github.nero8eye.kuchizeedel

import android.app.Application
import io.github.nero8eye.kuchizeedel.data.PhotoStore
import io.github.nero8eye.kuchizeedel.data.Repository
import io.github.nero8eye.kuchizeedel.data.db.AppDatabase
import io.github.nero8eye.kuchizeedel.data.settings.SettingsRepository
import io.github.nero8eye.kuchizeedel.data.transfer.Transfer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Holds the app-wide singletons. Writes run in [appScope] so leaving a screen never cancels them. */
class KuchizeedelApp : Application() {

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database: AppDatabase by lazy { AppDatabase.build(this) }
    val settings: SettingsRepository by lazy { SettingsRepository(this) }
    val photos: PhotoStore by lazy { PhotoStore(this) }
    val repository: Repository by lazy { Repository(database, settings, photos) }
    val transfer: Transfer by lazy { Transfer(database, repository, photos) }
}
