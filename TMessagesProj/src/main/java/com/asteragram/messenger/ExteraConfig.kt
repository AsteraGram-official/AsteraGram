/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later.

*/

@file:JvmName("ExteraConfig")

package com.asteragram.messenger

import android.app.Activity
import android.content.SharedPreferences
import android.util.Pair
import androidx.core.content.edit
import com.asteragram.messenger.backup.PreferencesUtils
import com.asteragram.messenger.backup.PreferencesUtils.BackupItem
import com.asteragram.messenger.config.BooleanPref
import com.asteragram.messenger.config.EnumPref
import com.asteragram.messenger.config.FloatPref
import com.asteragram.messenger.config.IntegerPref
import com.asteragram.messenger.config.LongPref
import com.asteragram.messenger.config.NullableStringPref
import com.asteragram.messenger.config.PrefEnum
import com.asteragram.messenger.config.SHOW
import com.asteragram.messenger.config.SanitizedIntegerPref
import com.asteragram.messenger.config.StringPref
import com.asteragram.messenger.config.StringSetPref
import com.asteragram.messenger.config.allDelegates
import com.asteragram.messenger.config.registeredKeys
import com.asteragram.messenger.config.setMode
import com.asteragram.messenger.drawer.loadMainMenuLayout
import com.asteragram.messenger.export.ExportSettings
import com.asteragram.messenger.icons.loadIconPacksLayout
import com.asteragram.messenger.plugins.PluginsController
import com.asteragram.messenger.translator.TranslatorUtils
import com.asteragram.messenger.utils.chats.DoubleTapUtils
import com.asteragram.messenger.utils.network.RemoteUtils
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import org.telegram.messenger.AndroidUtilities.dp
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.BuildVars
import org.telegram.messenger.FileLog
import org.telegram.messenger.SharedConfig
import org.telegram.ui.web.SearchEngine
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.sqrt

val GSON: Gson = Gson()

const val PLACEHOLDERS = "exteraGramPlaceholders"

private const val DEFAULT_BOT_ID = 8083294286L
private const val DEFAULT_BOT_NAME = "exteraAuthBot"
private const val DEFAULT_SECTION_RADIUS_DP = 16
const val SECTION_RADIUS_MAX_DP = 28

enum class CameraType(override val prefId: Int) : PrefEnum {
    CAMERA_1(0),
    CAMERA_2(1),
    CAMERA_X(2)
}

enum class IconPackType(override val prefId: Int) : PrefEnum {
    DEFAULT(0),
    SOLAR(1),
    REMIX(2)
}

enum class TabIconsMode(override val prefId: Int) : PrefEnum {
    ICONS_AND_TITLES(0),
    TITLES_ONLY(1),
    ICONS_ONLY(2)
}

enum class TabCounterMode(override val prefId: Int) : PrefEnum {
    ALL(0),
    UNMUTED(1),
    HIDDEN(2)
}

enum class DividerStyle(override val prefId: Int) : PrefEnum {
    HIDDEN(0),
    LINE(1),
    SEGMENTS(2)
}

enum class AvatarCornerType {
    DEFAULT,
    FORUM,
    COMMUNITY
}

enum class GlassOutlineStyle(override val prefId: Int) : PrefEnum {
    GLARE(0),
    SOLID(1),
    HIDDEN(2)
}

enum class HeaderBlurStyle(override val prefId: Int) : PrefEnum {
    DEFAULT(0),
    PROGRESSIVE(1),
    FADE(2)
}

enum class TransitionAnimation(override val prefId: Int) : PrefEnum {
    DEFAULT(0),
    AOSP(1),
    SPRING(2)
}

enum class StickerTimeMode(override val prefId: Int) : PrefEnum {
    DEFAULT(0),
    SIDE(1),
    HIDDEN(2)
}

enum class VideoMessagesCamera(override val prefId: Int) : PrefEnum {
    FRONT(0),
    REAR(1),
    ASK(2)
}

enum class AngleUnit(override val prefId: Int) : PrefEnum {
    DEGREES(0),
    RADIANS(1)
}

enum class MeasureSystem(override val prefId: Int) : PrefEnum {
    AUTO(0),
    METRIC(1),
    IMPERIAL(2)
}

enum class DefaultProfileTab(override val prefId: Int) : PrefEnum {
    DEFAULT(0),
    MEDIA(1),
    COMMON_GROUPS(2)
}

enum class ProxyDisableCondition(val flag: Int) {
    VPN(1 shl 0),
    MOBILE_DATA(1 shl 1),
    WIFI(1 shl 2)
}

@Volatile
private var currentApiBot: Pair<Long, String>? = null
private var apiBotListener: SharedPreferences.OnSharedPreferenceChangeListener? = null

private fun ensureApiBotListener() {
    if (apiBotListener != null) return
    try {
        RemoteUtils.initCached()
        val prefs = RemoteUtils.sharedPreferences ?: return
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (RemoteUtils.EXTERA_API_BOT == key)
                currentApiBot = null
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        apiBotListener = listener
    } catch (e: Exception) {
        FileLog.e(e)
    }
}

fun getApiBotInfo(): Pair<Long, String> {
    currentApiBot?.let { return it }
    synchronized(sync) {
        currentApiBot?.let { return it }
        ensureApiBotListener()
        val botInfo = RemoteUtils.getStringConfigValue(
            RemoteUtils.EXTERA_API_BOT,
            "$DEFAULT_BOT_ID:$DEFAULT_BOT_NAME"
        )
        try {
            if (botInfo != null) {
                val parts = botInfo.split(":", limit = 2)
                if (parts.size == 2) {
                    return Pair(parts[0].toLong(), parts[1]).also { currentApiBot = it }
                }
            }
        } catch (e: Exception) {
            FileLog.e(e)
        }
        return Pair(DEFAULT_BOT_ID, DEFAULT_BOT_NAME).also { currentApiBot = it }
    }
}

const val CONFIG_NAME = "exteraconfig"
val preferences: SharedPreferences = PreferencesUtils.getPreferences(CONFIG_NAME)
val editor: SharedPreferences.Editor = preferences.edit()

private val sync = Any()
private var configLoaded = false

val backupKeys: Array<BackupItem> get() = registeredKeys.toTypedArray()

// Keep accessors for shared Telegram/plugin code, without reading old overrides.
private class FixedModSetting<T>(private val value: T) {
    operator fun getValue(receiver: Any?, property: kotlin.reflect.KProperty<*>): T = value

    @Suppress("UNUSED_PARAMETER")
    operator fun setValue(receiver: Any?, property: kotlin.reflect.KProperty<*>, newValue: T) = Unit
}

// General
var translationProvider by IntegerPref(0)
var disableNumberRounding by FixedModSetting(false)
var formatTimeWithSeconds by FixedModSetting(false)
var relativeLastSeen by BooleanPref(false)
// AsteraGram "now playing": share the track your phone is playing, shown on your profile (opt-in)
var nowPlayingEnabled by BooleanPref(false)
// AsteraGram design mode: 0 = Glassmorphism (default), 1 = Material 3 Expressive
var asteraDesignMode by IntegerPref(0)
// AsteraGram "Стиль": custom accent colour (0 = off/theme default)
var asteraCustomAccent by IntegerPref(0)
// AsteraGram local pins: pin as many chats as you like, kept only on this device
var localPinsEnabled by BooleanPref(true)
private var localPinnedRaw by StringPref("")
private var localPinCache: LinkedHashMap<Long, Int>? = null

private fun localPinMap(): LinkedHashMap<Long, Int> {
    localPinCache?.let { return it }
    val map = LinkedHashMap<Long, Int>()
    var i = 0
    for (part in localPinnedRaw.split(',')) {
        val id = part.trim().toLongOrNull() ?: continue
        if (!map.containsKey(id)) map[id] = i++
    }
    localPinCache = map
    return map
}

/** Position of a locally-pinned chat (0 = top), or -1 when it is not pinned here. */
fun localPinOrder(id: Long): Int = if (localPinsEnabled) localPinMap()[id] ?: -1 else -1

fun isLocallyPinned(id: Long): Boolean = localPinMap().containsKey(id)

fun setLocallyPinned(id: Long, pinned: Boolean) {
    val ids = localPinMap().keys.toMutableList()
    ids.remove(id)
    if (pinned) ids.add(0, id)
    localPinnedRaw = ids.joinToString(",")
    localPinCache = null
}

// AsteraGram deleted/edited message archive (local, received messages only)
var deletedArchiveEnabled by BooleanPref(true)

// AsteraGram private per-chat notes (local, visible only to the user)
private var chatNotesRaw by StringPref("")
private var chatNotesCache: HashMap<Long, String>? = null

private fun chatNotes(): HashMap<Long, String> {
    chatNotesCache?.let { return it }
    val map = HashMap<Long, String>()
    try {
        if (chatNotesRaw.isNotEmpty()) {
            val obj = org.json.JSONObject(chatNotesRaw)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val id = k.toLongOrNull() ?: continue
                map[id] = obj.optString(k, "")
            }
        }
    } catch (_: Exception) {
    }
    chatNotesCache = map
    return map
}

fun getChatNote(id: Long): String = chatNotes()[id] ?: ""

fun setChatNote(id: Long, note: String) {
    val map = chatNotes()
    val trimmed = note.trim()
    if (trimmed.isEmpty()) map.remove(id) else map[id] = trimmed
    val obj = org.json.JSONObject()
    for ((k, v) in map) obj.put(k.toString(), v)
    chatNotesRaw = obj.toString()
    chatNotesCache = null
}

var inAppVibration by BooleanPref(true)
var disableNotificationDelay by BooleanPref(false)
var downloadSpeedBoost by IntegerPref(0)
var uploadSpeedBoost by BooleanPref(false)
var hidePhoneNumber by FixedModSetting(false)
var showIdAndDc by FixedModSetting(0)
var defaultProfileTab by FixedModSetting(DefaultProfileTab.DEFAULT)
var hideArchiveFolder by FixedModSetting(false)
var archiveOnPull by FixedModSetting(false)
var disableUnarchiveSwipe by FixedModSetting(false)
var doNotUseProxy by IntegerPref(0)

fun isProxyDisabledOn(condition: ProxyDisableCondition) = (doNotUseProxy and condition.flag) != 0

fun setProxyDisabledOn(condition: ProxyDisableCondition, disable: Boolean) {
    doNotUseProxy = if (disable) doNotUseProxy or condition.flag else doNotUseProxy and condition.flag.inv()
}

private const val DEFAULT_SAVE_FOLDER = "AsteraGram"
var customSavePath by StringPref(DEFAULT_SAVE_FOLDER)

var doNotMarkAsNew = ArrayList<String>()
var newFeaturesShowedAt = HashMap<String, Long>()

// Icon Packs
var iconPack by FixedModSetting(IconPackType.DEFAULT)
var editingIconPackId by NullableStringPref(null)

// Appearance
var avatarCorners by FloatPref(28.0f)
var singleCornerRadius by FixedModSetting(false)
var dividerStyle by FixedModSetting(DividerStyle.LINE)
var forceSnow by FixedModSetting(false)
var hideActionBarStatus by BooleanPref(false)
var centerTitle by BooleanPref(false)
var hideStories by FixedModSetting(false)
var hideFloatingButton by FixedModSetting(false)
var hideDialogsSearchBar by FixedModSetting(false)
var senderMiniAvatars by BooleanPref(true)
// Keep the stored value for "Chats" so existing selections and backups still work.
const val TITLE_TEXT_APP_NAME = 0
const val TITLE_TEXT_CHATS = 3
var titleText by SanitizedIntegerPref(TITLE_TEXT_APP_NAME) { value ->
    if (value == TITLE_TEXT_CHATS) TITLE_TEXT_CHATS else TITLE_TEXT_APP_NAME
}
var tabIcons by FixedModSetting(TabIconsMode.TITLES_ONLY)
var tabCounterMode by FixedModSetting(TabCounterMode.ALL)
var hideAllChats by FixedModSetting(false)

var squareFab by FixedModSetting(false)
var sectionRadius by FixedModSetting(DEFAULT_SECTION_RADIUS_DP.toFloat())
var sectionsSeparatedHeaders by FixedModSetting(false)
// AsteraGram: the "Design" picker (Настройки мода → Дизайн). 0 = Glassmorphism (default,
// the glass look), 1 = Material 3 Expressive. The Material component helpers below all derive
// from it, so one choice re-skins switches, sliders, the FAB, the header/ActionBar, the bottom
// bar, loaders, profile actions and the player across every screen at once.
val isMaterial3Design get() = asteraDesignMode == 1
val newLoadingStyle get() = isMaterial3Design
val newSliderStyle get() = isMaterial3Design
val newSwitchStyle get() = isMaterial3Design
val newChatHeaderStyle get() = isMaterial3Design
val newNavigationBarStyle get() = isMaterial3Design
val newFabStyle get() = isMaterial3Design
val newProfileActionsStyle get() = isMaterial3Design
val newPlayerStyle get() = isMaterial3Design
var playerCoverColors by BooleanPref(false)
var playerMiniCoverColors by BooleanPref(false)
var lyricsOnline by BooleanPref(false)
var lyricsProviders by StringSetPref(setOf("lrclib", "lrcmux"))
var lyricsProgress by IntegerPref(1)
var lyricsSubtitle by IntegerPref(1)
var playerMotionCovers by BooleanPref(false)
var playerSpotifyCanvas by BooleanPref(false)
var playerYandexCanvas by BooleanPref(false)
var playerRhythmBackground by BooleanPref(true)
var playerParticles by BooleanPref(false)
var playerSpeedPitch by BooleanPref(false)
var playerMode by IntegerPref(0)

var tabletMode by FixedModSetting(0)
var tabletLeftFraction by FixedModSetting(0.35f)
var useSystemFonts by BooleanPref(true)
var showFallingCapsuleSnow by BooleanPref(true)
var fallingCapsuleSnowStyle by SanitizedIntegerPref(0) { it.coerceIn(0, 2) }
var showChatHeaderGarland by BooleanPref(true)
var gooeyAvatarAnimation by FixedModSetting(false)
var customThemes by FixedModSetting(false)
var predictiveBackIntensity by FixedModSetting(1.0f)
var transitionAnimation by EnumPref(TransitionAnimation.DEFAULT)
val springAnimations get() = transitionAnimation == TransitionAnimation.SPRING
val aospTransitions get() = transitionAnimation == TransitionAnimation.AOSP
val springSwipeback get() = transitionAnimation != TransitionAnimation.DEFAULT

// Blur Preferences
var glassOutlineStyle by FixedModSetting(GlassOutlineStyle.GLARE)
var glassMessageMenu by FixedModSetting(true)
var headerBlurStyle by FixedModSetting(HeaderBlurStyle.DEFAULT)

// Event icon style
var eventType by IntegerPref(0)
var navigationDrawer by FixedModSetting(false)
var immersiveDrawerAnimation by FixedModSetting(false)
var hideNavigationBarLabels by FixedModSetting(false)

var showFeedTab by BooleanPref(true)
var showFeedUnreadCounter by BooleanPref(true)

// Chats
var stickerSize by FloatPref(12.0f)
var stickerTimeMode by EnumPref(StickerTimeMode.DEFAULT)
var replyColors by BooleanPref(true)
var replyEmoji by BooleanPref(true)
var replyBackground by BooleanPref(true)
var stickerShape by IntegerPref(1)
var unlimitedRecentStickers by BooleanPref(false)
var hideReactionsInPrivateChats by BooleanPref(
    false
)
var hideReactionsInChannels by BooleanPref(false)
var hideReactionsInGroups by BooleanPref(false)
var doubleTapAction by FixedModSetting(1)
var doubleTapActionOutOwner by FixedModSetting(1)
var swipeActions by FixedModSetting(DoubleTapUtils.ACTION_REPLY.toString())
var swipeActionsLoop by FixedModSetting(false)
var swipeActionsReversed by FixedModSetting(false)
var bottomButton by IntegerPref(2)
var widePostsInFeed by BooleanPref(true)
var widePostsInChannels by BooleanPref(false)
var telegramAiEditor by BooleanPref(true)
var telegramAiSummaries by BooleanPref(true)
var telegramAiInstantViewSummaries by BooleanPref(true)
var quickAdminShortcuts by BooleanPref(true)
var quickTransitionForChannels by BooleanPref(
    true
)
var quickTransitionForTopics by BooleanPref(true)
var disableGreetingSticker by BooleanPref(false)
var autoRunWidgets by BooleanPref(false)
var hideKeyboardOnScroll by BooleanPref(true)
var addCommaAfterMention by BooleanPref(true)
var inlineResults by FixedModSetting(false)
var inlineMathResult by FixedModSetting(false)
var inlineCurrencyRates by FixedModSetting(false)
var inlineUnitConversion by FixedModSetting(false)
var inlineTimeZones by FixedModSetting(false)
var inlineTargetCurrency by StringPref("")
var inlineAngleUnit by EnumPref(AngleUnit.DEGREES)
var inlineMeasureSystem by EnumPref(MeasureSystem.AUTO)
var inlineDigitGrouping by BooleanPref(true)
var disableMarkdown by BooleanPref(false)
var hideSendAsPeer by BooleanPref(false)
var removeMessageTail by BooleanPref(true)
var replaceEditedWithIcon by BooleanPref(true)
var showOnlineStatus by BooleanPref(false)
var showForwardsCount by FixedModSetting(true)
var hideShareButton by BooleanPref(true)
var showResultsBeforeVoting by BooleanPref(false)
var showCopyPhotoButton by BooleanPref(true)
var showSaveMessageButton by BooleanPref(false)
var showRepeatMessageButton by BooleanPref(false)
var showClearButton by BooleanPref(true)
var showHistoryButton by BooleanPref(false)
var showReportButton by BooleanPref(true)
var showGenerateButton by FixedModSetting(false)
var showDetailsButton by BooleanPref(false)
var groupMessageMenu by FixedModSetting(false)
var recognitionLanguage by FixedModSetting("none")
var postprocessingWithAi by FixedModSetting(false)

var cameraType by FixedModSetting(CameraType.CAMERA_1)
var extendedFramesPerSecond by FixedModSetting(false)
var cameraStabilization by FixedModSetting(false)
var cameraMirrorMode by FixedModSetting(true)
var videoMessagesCamera by FixedModSetting(VideoMessagesCamera.FRONT)
var rememberLastUsedCamera by FixedModSetting(false)
var startWithWideAngleCamera by FixedModSetting(false)
var zoomSlider by FixedModSetting(false)
var staticZoom by FixedModSetting(false)
var alwaysSendInHD by FixedModSetting(false)
var hideCameraTile by FixedModSetting(false)

var doubleTapSeekDuration by FixedModSetting(1)
var preferOriginalQuality by FixedModSetting(false)
var swipeToPip by FixedModSetting(false)
var unmuteWithVolumeButtons by FixedModSetting(false)
var pauseOnMinimizeVideo by FixedModSetting(false)
var pauseOnMinimizeVoice by FixedModSetting(false)
var pauseOnMinimizeRound by FixedModSetting(false)

var messageExportWatermark by BooleanPref(true)
var messageExportSource by BooleanPref(true)
var messageExportAuthors by BooleanPref(false)
var messageExportTime by BooleanPref(true)

// Other
var enableAdBlock by BooleanPref(true)

// Data export
var exportTypes by IntegerPref(ExportSettings.DefaultTypes)
var exportFullChats by IntegerPref(ExportSettings.DefaultFullChats)
var exportMediaTypes by IntegerPref(ExportSettings.MediaSettings.Photo)
var exportSizeLimit by LongPref(8L * 1024 * 1024)
var exportFormat by EnumPref(ExportSettings.Format.Html)
var exportFolder by StringPref("")

// Updates
var updateScheduleTimestamp by LongPref(0L)
var sdkUpdateScheduleTimestamp by LongPref(0L)

// Misc
var targetLang by StringPref(TranslatorUtils.TARGET_LANG_FOLLOW_APP)
var flashWarmth by FloatPref(0.5f)
var flashIntensity by FloatPref(1f)

val yandexSearchEngine = SearchEngine(
    "Yandex",
    "https://mini.ya.ru/",
    "https://ya.ru/search/?text=",
    "https://suggestqueries.google.com/complete/search?client=chrome&q=", // Yandex suggestions are paid, so Google
    "https://yandex.ru/legal/confidential"
)

var pluginsEngine = false
var pluginsDevMode by BooleanPref(false)
var pluginsSafeMode by BooleanPref(false)
var pluginsCompactView by BooleanPref(false)
var pluginsPySdkAutoUpdate by BooleanPref(false)
var pluginsPySdkBetaVersions by BooleanPref(false)
var pluginsDisableArtOpts by BooleanPref(false)
var pluginsUnknownSources by BooleanPref(false)
var pluginsStaticAnalysis by BooleanPref(true)
var pinnedPlugins by StringSetPref(emptySet())
var useSystemIconShape by BooleanPref(true)

fun init() {
    loadConfig()
    startServices()
}

// todo: remove after 2-3 updates
private fun migrateProxyConditions() {
    if (!preferences.contains("doNotUseProxyWithVpn")) return
    if (preferences.getBoolean("doNotUseProxyWithVpn", false)) {
        setProxyDisabledOn(ProxyDisableCondition.VPN, true)
    }
    editor.remove("doNotUseProxyWithVpn").apply()
}

private fun migrateTelegramAiInstantViewSummaries() {
    if (preferences.contains("telegramAiInstantViewSummaries")) return
    telegramAiInstantViewSummaries = telegramAiSummaries
}

private fun migrateStickerTimeMode() {
    if (!preferences.contains("hideStickerTime")) return
    if (preferences.getBoolean("hideStickerTime", false))
        stickerTimeMode = StickerTimeMode.HIDDEN
    editor.remove("hideStickerTime").apply()
}

fun loadConfig() {
    synchronized(sync) {
        if (configLoaded) return

        // Rename only the previous default. Keep other folder choices and existing files.
        if (customSavePath == "exteraGram") customSavePath = DEFAULT_SAVE_FOLDER

        setMode(SHOW)

        loadIconPacksLayout()

        doNotMarkAsNew = preferences.getString("doNotMarkAsNew", null)
            ?.let { GSON.fromJson(it, object : TypeToken<ArrayList<String>>() {}.type) }
            ?: ArrayList()

        newFeaturesShowedAt = preferences.getString("newFeaturesShowedAt", null)
            ?.let { GSON.fromJson(it, object : TypeToken<HashMap<String, Long>>() {}.type) }
            ?: HashMap()

        loadMainMenuLayout()

        if (!PluginsController.isPluginEngineSupported()) {
            pluginsEngine = false
            if (preferences.getBoolean("pluginsEngine", false))
                editor.putBoolean("pluginsEngine", false).apply()
        } else {
            pluginsEngine = preferences.getBoolean("pluginsEngine", false)
        }

        migrateProxyConditions()
        migrateTelegramAiInstantViewSummaries()
        migrateStickerTimeMode()

        TranslatorUtils.ensureTargetLanguageCompatibleWithProvider()

        configLoaded = true
    }
}

fun reloadConfig() {
    synchronized(sync) {
        configLoaded = false
        allDelegates.forEach { it.invalidate() }
        loadConfig()
    }
}

@JvmOverloads
fun getAvatarCorners(size: Float, px: Boolean = false, forum: Boolean = false): Int =
    getAvatarCorners(size, px, if (forum) AvatarCornerType.FORUM else AvatarCornerType.DEFAULT)

@JvmOverloads
fun getAvatarCorners(size: Float, px: Boolean, type: AvatarCornerType, allowSingleRadius: Boolean = true): Int {
    if (avatarCorners == 0f) return 0
    var radius = avatarCorners * size / 56.0f
    if (!px) radius = dp(radius).toFloat()
    if (!singleCornerRadius || !allowSingleRadius) {
        radius = when (type) {
            AvatarCornerType.DEFAULT -> radius
            AvatarCornerType.FORUM -> ((radius.toInt() * 42) shr 6).toFloat()
            AvatarCornerType.COMMUNITY -> radius * 40.0f / 72.0f
        }
    }
    return ceil(radius.toDouble()).toInt().coerceAtLeast(0)
}

fun getAvatarSquareness(): Float = (1.0f - avatarCorners / 28.0f).coerceIn(0.0f, 1.0f)

fun getOnlineDotOuterRadius(): Int = dp(7.0f + 2.0f * getAvatarSquareness())

fun getOnlineDotInnerRadius(): Int = dp(5.0f + getAvatarSquareness())

fun getOnlineDotOffset(baseOffset: Float, outerRadius: Float): Float {
    val target = (outerRadius / sqrt(2.0)).toFloat()
    return baseOffset + (target - baseOffset) * getAvatarSquareness()
}

// AsteraGram: Material 3 Expressive favours larger, softer corners, so cards get a
// rounder radius in that design; Glassmorphism keeps the user's own section radius.
fun getSectionRadiusDp(): Int =
    if (isMaterial3Design) 24 else sanitizeSectionRadius(sectionRadius).roundToInt()

private fun sanitizeSectionRadius(value: Float): Float
    = if (value.isFinite()) value.coerceIn(0f, SECTION_RADIUS_MAX_DP.toFloat()) else DEFAULT_SECTION_RADIUS_DP.toFloat()

private fun systemConfigPrefs(): SharedPreferences =
    ApplicationLoader.applicationContext.getSharedPreferences("systemConfig", Activity.MODE_PRIVATE)

fun toggleLogging() {
    BuildVars.LOGS_ENABLED = !BuildVars.LOGS_ENABLED
    systemConfigPrefs().edit { putBoolean("logsEnabled", BuildVars.LOGS_ENABLED) }
    if (!BuildVars.LOGS_ENABLED) FileLog.cleanupLogs()
}

fun getLogging(): Boolean = systemConfigPrefs().getBoolean("logsEnabled", false)

fun setLogging(enabled: Boolean) {
    BuildVars.LOGS_ENABLED = enabled
    systemConfigPrefs().edit { putBoolean("logsEnabled", enabled) }
    if (!enabled) FileLog.cleanupLogs()
}

fun getCurrentLangName(): String = TranslatorUtils.getTargetLanguageTitle()

fun getDoubleTapSeekDurationMillis(): Int = when (doubleTapSeekDuration) {
    0, 1, 2 -> (doubleTapSeekDuration + 1) * 5000
    else -> 30000
}
