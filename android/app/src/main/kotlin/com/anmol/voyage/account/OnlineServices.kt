package com.anmol.voyage.account

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import androidx.core.content.edit
import com.anmol.voyage.BuildConfig
import com.anmol.voyage.daily.DailyGamesStore
import com.anmol.voyage.daily.DailyHub
import com.anmol.voyage.daily.DailyPuzzles
import com.anmol.voyage.daily.ResultOutbox
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * The app's online pieces, made once at start-up — iOS's `OnlineServices`: the
 * account, what the daily games need from the server, and the Daily tab.
 */
class OnlineServices(context: Context) {

    private val backend: OnlineBackend = if (BuildConfig.SUPABASE_URL.isNotBlank() && BuildConfig.SUPABASE_PUBLISHABLE_KEY.isNotBlank()) {
        SupabaseBackend(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_PUBLISHABLE_KEY)
    } else {
        UnconfiguredBackend
    }

    val account = UserAccount(
        store = FallbackCredentialStore(
            preferred = BlockStoreCredentialStore(context),
            fallback = KeystoreFileCredentialStore(File(context.noBackupFilesDir, "device_credential.bin")),
        ),
        backend = backend,
        nameCache = SharedPreferencesNameCache(context),
    )
    val puzzles = DailyPuzzles(backend, File(context.cacheDir, "daily_puzzles.json"))
    val outbox = ResultOutbox(account, backend, File(context.noBackupFilesDir, "daily_outbox.json"))

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val daily = DailyHub(
        account = account,
        source = puzzles,
        outbox = outbox,
        backend = backend,
        store = DailyGamesStore(File(context.filesDir, "daily_games.json")),
        scope = scope,
    )

    init {
        account.addLocalDataClearer {
            outbox.clear()
            daily.store.clear()
        }
        context.getSystemService(ConnectivityManager::class.java)?.registerDefaultNetworkCallback(
            object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    scope.launch { outbox.flush() }
                }
            },
        )
    }

    /** On every foreground: the credential may have synced in or out, and results may be waiting. */
    fun appBecameActive() {
        scope.launch {
            account.refresh()
            outbox.flush()
            daily.refresh()
        }
    }

    companion object {
        lateinit var instance: OnlineServices
            private set

        fun install(context: Context) {
            instance = OnlineServices(context.applicationContext)
        }
    }
}

private class SharedPreferencesNameCache(context: Context) : NameCache {
    private val preferences = context.getSharedPreferences("account", Context.MODE_PRIVATE)

    override var name: String?
        get() = preferences.getString(KEY, null)
        set(value) = preferences.edit { putString(KEY, value) }

    private companion object {
        const val KEY = "displayName"
    }
}
