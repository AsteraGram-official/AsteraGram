/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later.

*/

package com.asteragram.messenger.api

import android.content.SharedPreferences
import android.os.SystemClock
import androidx.core.content.edit
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.asteragram.messenger.preferences
import com.asteragram.messenger.api.db.DatabaseHelper
import com.asteragram.messenger.api.db.ExteraDatabase
import com.asteragram.messenger.api.dto.ProfileDTO
import com.asteragram.messenger.api.network.UserRegistrationDTO
import com.asteragram.messenger.api.model.ProfileStatus
import com.asteragram.messenger.api.model.ProfileType
import com.asteragram.messenger.api.network.ApiClient
import com.asteragram.messenger.api.worker.SyncWorker
import com.asteragram.messenger.badges.BadgesController
import com.asteragram.messenger.utils.backgroundScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.FileLog
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.UserConfig
import org.telegram.ui.Components.ForegroundDetector
import retrofit2.Response
import java.time.Duration
import java.time.Instant
import java.time.format.DateTimeParseException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.random.Random

object ApiController {
    private val scope = backgroundScope()
    private val started = AtomicBoolean(false)
    private val syncMutex = Mutex()
    private val registrationLock = Any()
    private val registrationsInFlight = mutableSetOf<Long>()
    private val recentRegistrations = mutableMapOf<Int, Pair<Long, Long>>()
    private const val REGISTRATION_COOLDOWN_MS = 60_000L

    private const val SYNC_TIMESTAMP_HEADER = "X-Sync-Timestamp"

    private const val PROFILES_SYNC_TIME_KEY = "lastProfilesSyncTime"
    private const val SYNC_FAILURE_TIME_KEY = "lastSyncFailureTime"
    private const val SYNC_RETRY_DELAY_KEY = "profilesSyncRetryDelay"
    private const val PROFILES_SCHEMA_KEY = "profilesSchema"
    // Reload once so profiles skipped by an older sync cursor are recovered.
    private const val PROFILES_SCHEMA = 4
    private const val UPDATES_LOOKBACK_SECONDS = 5L

    private const val PROFILES_SYNC_INTERVAL = 25_000L
    private const val FOREGROUND_SYNC_JITTER = 5_000L
    private const val VISIBLE_PROFILE_SYNC_INTERVAL = 5_000L
    private const val FIRST_RETRY_DELAY = 15_000L
    private val FAILURE_BACKOFF = Duration.ofMinutes(5).toMillis()
    private val DONATION_WATCH_INTERVAL = Duration.ofSeconds(10).toMillis()
    private val DONATION_WATCH_DURATION = Duration.ofMinutes(15).toMillis()

    // The foreground job is owned by the UI thread, like ForegroundDetector.
    private var foregroundSyncJob: Job? = null
    private var donationWatch: Job? = null

    @JvmStatic
    fun init() {
        if (!started.compareAndSet(false, true)) return
        registerCurrentUser()
        sync()
        scheduleWorker()
        AndroidUtilities.runOnUIThread {
            NotificationCenter.getGlobalInstance().addObserver(
                { _, _, args -> (args.firstOrNull() as? Int)?.let(::registerAccount) },
                NotificationCenter.activeAccountChanged
            )
            val foregroundDetector = ForegroundDetector.getInstance()
            foregroundDetector.addListener(object : ForegroundDetector.Listener {
                override fun onBecameForeground() {
                    registerCurrentUser()
                    sync()
                    startForegroundSync()
                }

                override fun onBecameBackground() {
                    foregroundSyncJob?.cancel()
                    foregroundSyncJob = null
                }
            })
            if (foregroundDetector.isForeground()) {
                startForegroundSync()
            }
        }
    }

    private fun startForegroundSync() {
        if (foregroundSyncJob?.isActive == true) return
        foregroundSyncJob = scope.launch {
            while (isActive) {
                // Spread requests across active clients and reuse the normal sync/backoff.
                delay(PROFILES_SYNC_INTERVAL + Random.nextLong(FOREGROUND_SYNC_JITTER + 1))
                performSync()
            }
        }
    }

    // Positive IDs work with all server versions; chat IDs can fall back to the global feed.
    @JvmStatic
    fun watchVisibleProfileBadges(profileId: Long): Job = scope.launch {
        var retryDelay = VISIBLE_PROFILE_SYNC_INTERVAL
        var directLookup = profileId != 0L
        while (isActive && ApiClient.requestsEnabled) {
            val isForeground = withContext(Dispatchers.Main.immediate) {
                ForegroundDetector.getInstance()?.isForeground() == true
            }
            if (isForeground) {
                if (directLookup) {
                    val refreshed = syncMutex.withLock { refreshVisibleUserBadge(profileId) }
                    if (refreshed == null) directLookup = false
                    retryDelay = if (refreshed != false) VISIBLE_PROFILE_SYNC_INTERVAL
                        else (retryDelay * 2).coerceIn(FIRST_RETRY_DELAY, FAILURE_BACKOFF)
                }
                if (!directLookup) {
                    performSync(minInterval = VISIBLE_PROFILE_SYNC_INTERVAL)
                }
            }
            delay(retryDelay)
        }
    }

    private suspend fun refreshVisibleUserBadge(userId: Long): Boolean? {
        if (!ApiClient.requestsEnabled) return false
        return try {
            val response = ApiClient.apiService.getProfile(userId)
            if (!response.isSuccessful && response.code() != 404) {
                return false
            }
            if (userId < 0 && response.headers()["X-AsteraGram-Profile-Lookup"] != "1") {
                return null // Older Workers return 404 for all negative IDs.
            }
            val profile = if (response.code() == 404) {
                // A Worker without this lookup must not clear a cached badge.
                if (response.headers()["X-AsteraGram-Profile-Lookup"] != "1") {
                    return null
                }
                ProfileDTO(userId, if (userId > 0) ProfileType.USER else ProfileType.CHAT,
                    ProfileStatus.DEFAULT, null, null, true, false)
            } else {
                response.body()?.takeIf { it.id == userId } ?: return false
            }
            val saved = try {
                Result.success(ExteraDatabase.getInstance().profileDao().getById(userId))
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                FileLog.e(t)
                Result.failure(t)
            }
            val previous = saved.getOrNull()
            if (saved.isSuccess && (previous == profile || (profile.deleted == true && previous == null))) {
                // The database and the in-memory cache can have different state.
                BadgesController.onProfilesSynced(listOf(profile))
                true
            } else {
                storeProfiles(listOf(profile))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            FileLog.e(t)
            false
        }
    }

    private fun registerCurrentUser() = registerAccount(UserConfig.selectedAccount)

    @JvmStatic
    fun registerAccount(accountIndex: Int) {
        if (!ApiClient.requestsEnabled || !UserConfig.isValidAccount(accountIndex)) return
        val user = UserConfig.getInstance(accountIndex).currentUser ?: return
        val userId = user.id
        if (userId <= 0L) return

        synchronized(registrationLock) {
            val recent = recentRegistrations[accountIndex]
            if (recent != null && recent.first == userId &&
                SystemClock.elapsedRealtime() - recent.second < REGISTRATION_COOLDOWN_MS
            ) return
            if (!registrationsInFlight.add(userId)) return
        }

        val registration = UserRegistrationDTO(
            telegramId = userId.toString(),
            username = user.username,
            firstName = user.first_name
        )

        val job = scope.launch {
            try {
                if (!ApiClient.requestsEnabled ||
                    UserConfig.getInstance(accountIndex).currentUser?.id != userId
                ) return@launch
                val response = ApiClient.apiService.registerUser(registration)
                if (response.isSuccessful) {
                    synchronized(registrationLock) {
                        recentRegistrations[accountIndex] = userId to SystemClock.elapsedRealtime()
                    }
                } else {
                    FileLog.d("AsteraGram user registration failed: HTTP ${response.code()}")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                FileLog.e(t)
            }
        }
        job.invokeOnCompletion {
            synchronized(registrationLock) { registrationsInFlight.remove(userId) }
        }
    }

    @JvmStatic
    @JvmOverloads
    fun sync(prefs: SharedPreferences = preferences, force: Boolean = false) {
        if (!ApiClient.requestsEnabled) return

        if (!force) {
            val now = System.currentTimeMillis()
            if (isRetryDelayed(prefs, now)) return
            val profilesDue = isProfilesSchemaStale(prefs) || elapsedSince(now, prefs.getLong(PROFILES_SYNC_TIME_KEY, 0L)) >= PROFILES_SYNC_INTERVAL
            if (!profilesDue) return
        }

        scope.launch {
            performSync(prefs, force)
        }
    }

    @JvmStatic
    fun isProfilesSchemaStale(prefs: SharedPreferences = preferences): Boolean {
        return prefs.getInt(PROFILES_SCHEMA_KEY, 0) != PROFILES_SCHEMA
    }

    suspend fun performSync(
        prefs: SharedPreferences = preferences,
        force: Boolean = false,
        minInterval: Long = PROFILES_SYNC_INTERVAL
    ): Boolean = syncMutex.withLock {
        if (!ApiClient.requestsEnabled) return@withLock true

        val now = System.currentTimeMillis()
        if (!force && isRetryDelayed(prefs, now)) {
            return@withLock false
        }

        val fullProfilesSync = isProfilesSchemaStale(prefs)
        val profilesDue = force || fullProfilesSync || elapsedSince(now, prefs.getLong(PROFILES_SYNC_TIME_KEY, 0L)) >= minInterval
        if (!profilesDue) {
            return@withLock true
        }

        var success = true
        var attempted = false
        var rateLimited = false

        // sync profiles
        if (profilesDue) {
            attempted = true
            try {
                val lastSyncTimestamp = if (fullProfilesSync) null else prefs.getString("lastSyncTimestamp", null)
                val updatesSince = lastSyncTimestamp?.let {
                    try {
                        Instant.parse(it).minusSeconds(UPDATES_LOOKBACK_SECONDS).toString()
                    } catch (e: DateTimeParseException) {
                        FileLog.e(e)
                        null
                    }
                }
                val apiService = ApiClient.apiService

                val response = if (updatesSince == null) {
                    apiService.getAllProfiles()
                } else {
                    // Re-read the boundary around the server's second-resolution timestamp.
                    // A count/timestamp ETag can miss a change within that same second.
                    apiService.getUpdates(updatesSince)
                }

                rateLimited = response.code() == 429
                if (response.code() == 304) {
                    prefs.edit {
                        putString("lastSyncTimestamp", syncWatermark(response, updatesSince))
                        putLong(PROFILES_SYNC_TIME_KEY, System.currentTimeMillis())
                    }
                } else if (response.isSuccessful && response.body() != null) {
                    val profiles = response.body()!!
                    val stored = profiles.isEmpty() || storeProfiles(profiles)
                    if (stored) {
                        prefs.edit {
                            putString("lastSyncTimestamp", syncWatermark(response, updatesSince))
                            remove("profilesEtag")
                            putLong(PROFILES_SYNC_TIME_KEY, System.currentTimeMillis())
                            putInt(PROFILES_SCHEMA_KEY, PROFILES_SCHEMA)
                        }
                    } else {
                        success = false
                    }
                } else {
                    success = false
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                FileLog.e(t)
                success = false
            }
        }

        if (!ApiClient.requestsEnabled) return@withLock true

        if (attempted) {
            val lastDelay = prefs.getLong(SYNC_RETRY_DELAY_KEY, 0L).coerceIn(0L, FAILURE_BACKOFF)
            val retryDelay = if (rateLimited) FAILURE_BACKOFF else {
                (lastDelay * 2).coerceIn(FIRST_RETRY_DELAY, FAILURE_BACKOFF)
            }
            prefs.edit {
                if (success) {
                    remove(SYNC_FAILURE_TIME_KEY)
                    remove(SYNC_RETRY_DELAY_KEY)
                } else {
                    putLong(SYNC_FAILURE_TIME_KEY, System.currentTimeMillis())
                    putLong(SYNC_RETRY_DELAY_KEY, retryDelay)
                }
            }
        }
        success
    }

    private suspend fun storeProfiles(profiles: List<ProfileDTO>): Boolean {
        val (profilesToDelete, profilesToInsert) = profiles.partition { it.deleted == true }
        var stored = true
        if (profilesToDelete.isNotEmpty()) {
            stored = DatabaseHelper.deleteProfiles(profilesToDelete.map { it.id }) && stored
        }
        if (profilesToInsert.isNotEmpty()) {
            stored = DatabaseHelper.insertProfiles(profilesToInsert) && stored
        }
        // Refresh the visible cache even if the local write fails. The caller
        // still retries and does not advance the global cursor until persistence succeeds.
        BadgesController.onProfilesSynced(profiles)
        return stored
    }

    @JvmStatic
    fun applyTransfer(fromId: Long, toId: Long) {
        scope.launch {
            syncMutex.withLock {
                try {
                    val origin = ExteraDatabase.getInstance().profileDao().getById(fromId)
                    if (origin != null) {
                        storeProfiles(listOf(origin.copy(deleted = true), origin.copy(id = toId, deleted = false)))
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    FileLog.e(t)
                }
                fetchProfiles(fromId, toId)
            }
        }
    }

    @JvmStatic
    fun isWatchingDonation(): Boolean = donationWatch?.isActive == true

    @JvmStatic
    fun watchDonation(userId: Long) {
        donationWatch?.cancel()
        val wasSupporter = BadgesController.isSupporter(userId)
        val couldChangeBadge = BadgesController.canChangeBadge(userId)
        donationWatch = scope.launch {
            val deadline = System.currentTimeMillis() + DONATION_WATCH_DURATION
            while (System.currentTimeMillis() < deadline) {
                delay(DONATION_WATCH_INTERVAL)
                syncMutex.withLock { fetchProfiles(userId) }
                if (BadgesController.isSupporter(userId) != wasSupporter || BadgesController.canChangeBadge(userId) != couldChangeBadge) {
                    break
                }
            }
        }
    }

    private suspend fun fetchProfiles(vararg ids: Long) {
        if (!ApiClient.requestsEnabled) return
        val profiles = ArrayList<ProfileDTO>()
        for (id in ids) {
            try {
                val response = ApiClient.apiService.getProfile(id)
                if (response.isSuccessful) {
                    response.body()?.let(profiles::add)
                } else if (response.code() == 404) {
                    profiles.add(ProfileDTO(id, ProfileType.USER, ProfileStatus.DEFAULT, null, null, true, false))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                FileLog.e(t)
            }
        }
        if (profiles.isNotEmpty()) {
            storeProfiles(profiles)
        }
    }

    private fun syncWatermark(response: Response<*>, previousSince: String?): String? {
        response.headers()[SYNC_TIMESTAMP_HEADER]?.let {
            try {
                return Instant.parse(it).toString()
            } catch (e: DateTimeParseException) {
                FileLog.e(e)
            }
        }
        return previousSince?.let { Instant.parse(it).plusSeconds(UPDATES_LOOKBACK_SECONDS).toString() }
    }

    private fun isRetryDelayed(prefs: SharedPreferences, now: Long): Boolean {
        val retryDelay = prefs.getLong(SYNC_RETRY_DELAY_KEY, FIRST_RETRY_DELAY)
        return elapsedSince(now, prefs.getLong(SYNC_FAILURE_TIME_KEY, 0L)) < retryDelay
    }

    private fun elapsedSince(now: Long, timestamp: Long): Long {
        return if (timestamp <= 0L || timestamp > now) Long.MAX_VALUE else now - timestamp
    }

    @JvmStatic
    @JvmOverloads
    fun resetSyncState(prefs: SharedPreferences = preferences) {
        prefs.edit {
            remove("lastSyncTimestamp")
            remove("profilesEtag")
            remove(PROFILES_SYNC_TIME_KEY)
            remove(SYNC_FAILURE_TIME_KEY)
            remove(SYNC_RETRY_DELAY_KEY)
        }
    }

    @JvmStatic
    fun scheduleWorker() {
        try {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(true)
                .build()

            val workRequest = PeriodicWorkRequestBuilder<SyncWorker>(6, TimeUnit.HOURS)
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.LINEAR, FAILURE_BACKOFF, TimeUnit.MILLISECONDS)
                .build()

            WorkManager.getInstance(ApplicationLoader.applicationContext).enqueueUniquePeriodicWork(
                "api_sync_work",
                ExistingPeriodicWorkPolicy.UPDATE,
                workRequest
            )
        } catch (t: Throwable) {
            FileLog.e(t)
        }
    }
}
