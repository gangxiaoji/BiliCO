package erl.bilico.data.backup

import erl.bilico.data.settings.SettingsKeys
import erl.bilico.platform.KeyValueStore
import erl.bilico.platform.PlatformContext
import erl.bilico.platform.currentAppVersionName
import erl.bilico.platform.currentTimeMillis
import erl.bilico.platform.ioDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

enum class BackupKind {
    Preferences,
    Full,
}

internal data class RestoreResult(
    val kind: String,
    val restoredKeys: Int,
)

internal class LocalBackupRepository(private val context: PlatformContext) {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    fun build(kind: BackupKind): String {
        val storeNames = when (kind) {
            BackupKind.Preferences -> PREFERENCE_STORES
            BackupKind.Full -> FULL_STORES
        }
        val stores = storeNames.associateWith { name ->
            val store = KeyValueStore(context, name)
            store.keys()
                .asSequence()
                .filter { shouldInclude(kind, it) }
                .sorted()
                .mapNotNull { key -> readEntry(store, key)?.let { key to it } }
                .toMap()
        }.filterValues { it.isNotEmpty() }

        val document = BackupDocument(
            kind = kind.name.lowercase(),
            createdAt = currentTimeMillis(),
            appVersion = currentAppVersionName(context),
            stores = stores,
        )
        return json.encodeToString(BackupDocument.serializer(), document)
    }

    suspend fun restore(text: String, kind: BackupKind): Result<RestoreResult> = withContext(ioDispatcher) {
        runCatching {
            val document = json.decodeFromString(BackupDocument.serializer(), text)
            require(document.format == FORMAT) { "不是 BiliCO 备份文件" }
            require(document.version in 1..FORMAT_VERSION) { "备份文件版本不受支持" }
            require(document.kind == kind.name.lowercase()) { "备份类型不匹配" }
            require(document.stores.isNotEmpty()) { "备份文件不包含任何数据" }

            var restored = 0
            document.stores.forEach { (storeName, entries) ->
                if (storeName !in storesFor(kind)) return@forEach
                val store = KeyValueStore(context, storeName)
                entries.forEach { (key, entry) ->
                    if (!shouldRestore(kind, key) || entry.type !in SUPPORTED_TYPES) return@forEach
                    writeEntry(store, key, entry)
                    restored++
                }
            }
            require(restored > 0) { "备份文件不包含可恢复的数据" }
            RestoreResult(kind = document.kind, restoredKeys = restored)
        }
    }

    private fun storesFor(kind: BackupKind): List<String> = when (kind) {
        BackupKind.Preferences -> PREFERENCE_STORES
        BackupKind.Full -> FULL_STORES
    }

    private fun shouldRestore(kind: BackupKind, key: String): Boolean {
        if (key.isBlank() || key in ALWAYS_EXCLUDED_KEYS) return false
        if (kind == BackupKind.Preferences && key == SettingsKeys.KEY_BACKUP_UNLOCKED.name) return false
        return kind == BackupKind.Full || key in PREFERENCE_KEYS
    }

    private fun shouldInclude(kind: BackupKind, key: String): Boolean {
        if (key in ALWAYS_EXCLUDED_KEYS) return false
        if (kind == BackupKind.Preferences) {
            if (key in CREDENTIAL_KEYS) return false
            if (key == SettingsKeys.KEY_BACKUP_UNLOCKED.name) return false
            if (key !in PREFERENCE_KEYS) return false
        }
        return true
    }

    private fun readEntry(store: KeyValueStore, key: String): BackupValue? =
        when (store.valueType(key)) {
            "string" -> BackupValue("string", store.getString(key).orEmpty())
            "int" -> BackupValue("int", store.getInt(key, 0).toString())
            "long" -> BackupValue("long", store.getLong(key, 0L).toString())
            "float" -> BackupValue("float", store.getFloat(key, 0f).toString())
            "boolean" -> BackupValue("boolean", store.getBoolean(key, false).toString())
            else -> null
        }

    private fun writeEntry(store: KeyValueStore, key: String, entry: BackupValue) {
        when (entry.type) {
            "string" -> store.putString(key, entry.value)
            "int" -> store.putInt(key, entry.value.toInt())
            "long" -> store.putLong(key, entry.value.toLong())
            "float" -> store.putFloat(key, entry.value.toFloat())
            "boolean" -> store.putBoolean(key, entry.value.toBooleanStrict())
        }
    }

    private companion object {
        const val FORMAT = "bilico-backup"
        const val FORMAT_VERSION = 1

        val PREFERENCE_STORES = listOf("bilico")
        val FULL_STORES = listOf("bilico", "live_stream_prefs")

        val CREDENTIAL_KEYS = setOf(
            "cookies",
            "accounts",
            "account",
            "tv_access_token",
            "tv_refresh_token",
            "tv_access_token_mid",
        )

        val PREFERENCE_KEYS = setOf(
            SettingsKeys.KEY_DARK_MODE.name,
            SettingsKeys.KEY_PURE_BLACK_MODE.name,
            SettingsKeys.KEY_BLUR_EFFECTS_ENABLED.name,
            SettingsKeys.KEY_ALLOW_LANDSCAPE.name,
            SettingsKeys.KEY_LANDSCAPE_AUTO_FULLSCREEN.name,
            SettingsKeys.KEY_LANDSCAPE_SPLIT_LAYOUT.name,
            SettingsKeys.KEY_PORTRAIT_VIDEO_SPLIT_LAYOUT.name,
            SettingsKeys.KEY_FOLDABLE_MODE.name,
            SettingsKeys.KEY_STATUS_BAR_PILL_WIDTH.name,
            SettingsKeys.KEY_STATUS_BAR_PILL_HEIGHT.name,
            SettingsKeys.KEY_STATUS_BAR_PILL_CORNER_RADIUS.name,
            SettingsKeys.KEY_STATUS_BAR_PILL_END_INSET.name,
            SettingsKeys.KEY_STATUS_BAR_PILL_TOP_OFFSET.name,
            SettingsKeys.KEY_ACCENT_COLOR.name,
            SettingsKeys.KEY_ACCENT_HYPERLINK.name,
            SettingsKeys.KEY_ME_ICON_COLOR_MODE.name,
            SettingsKeys.KEY_ME_LANDSCAPE_SECTIONS.name,
            SettingsKeys.KEY_QUALITY.name,
            SettingsKeys.KEY_SUPER_RESOLUTION_ENABLED.name,
            SettingsKeys.KEY_SUPER_RESOLUTION_MODE.name,
            SettingsKeys.KEY_CDN.name,
            SettingsKeys.KEY_LINE_SWITCH_HINT.name,
            SettingsKeys.KEY_FEED_SOURCE.name,
            SettingsKeys.KEY_SEARCH_HISTORY.name,
            SettingsKeys.KEY_SEARCH_HOT_GRID.name,
            SettingsKeys.KEY_SEARCH_RESULT_GRID.name,
            SettingsKeys.KEY_SEARCH_HIDE_HOT.name,
            SettingsKeys.KEY_SEARCH_HIDE_SUGGEST.name,
            SettingsKeys.KEY_DANMAKU_ENABLED.name,
            SettingsKeys.KEY_ADVANCED_PLUS_ONE.name,
            SettingsKeys.KEY_DANMAKU_OPACITY.name,
            SettingsKeys.KEY_DANMAKU_FONT.name,
            SettingsKeys.KEY_DANMAKU_FONT_FS.name,
            SettingsKeys.KEY_DANMAKU_AREA.name,
            SettingsKeys.KEY_DM_ALLOW_SCROLL.name,
            SettingsKeys.KEY_DM_ALLOW_TOP.name,
            SettingsKeys.KEY_DM_ALLOW_BOTTOM.name,
            SettingsKeys.KEY_DM_ALLOW_COLORFUL.name,
            SettingsKeys.KEY_DM_ALLOW_SPECIAL.name,
            SettingsKeys.KEY_DM_MERGE_DUP.name,
            SettingsKeys.KEY_DM_MASSIVE.name,
            SettingsKeys.KEY_DM_SPEED.name,
            SettingsKeys.KEY_DM_STROKE.name,
            SettingsKeys.KEY_DM_WEIGHT.name,
            SettingsKeys.KEY_DM_LINE_HEIGHT.name,
            SettingsKeys.KEY_IN_APP_BACKGROUND_PLAY.name,
            SettingsKeys.KEY_BACKGROUND_PLAY.name,
            SettingsKeys.KEY_AUTO_PIP.name,
            SettingsKeys.KEY_DETAIL_AUTO_PLAY.name,
            SettingsKeys.KEY_AUTO_PLAY_NEXT.name,
            SettingsKeys.KEY_PLAYBACK_END_MODE.name,
            SettingsKeys.KEY_GESTURE_HAPTIC.name,
            SettingsKeys.KEY_RETURN_BOUNCE.name,
            SettingsKeys.KEY_PREDICTIVE_BACK_FOLLOW.name,
            SettingsKeys.KEY_PREDICTIVE_BACK_BACKDROP_STYLE.name,
            SettingsKeys.KEY_AUTO_ROTATE_MODE.name,
            SettingsKeys.KEY_AUTO_ROTATE_ANGLE_DEGREES.name,
            SettingsKeys.KEY_AUTO_ROTATE_DELAY_MS.name,
            SettingsKeys.KEY_AUTO_ROTATE_IGNORE_SYSTEM_LOCK.name,
            SettingsKeys.KEY_IOS_IN_PLACE_FULLSCREEN.name,
            SettingsKeys.KEY_IOS_FULLSCREEN_MODE.name,
            SettingsKeys.KEY_ANDROID_FULLSCREEN_MODE.name,
            SettingsKeys.KEY_LONG_PRESS_SPEED.name,
            SettingsKeys.KEY_ADJUSTABLE_LONG_PRESS_SPEED.name,
            SettingsKeys.KEY_SWIPE_DOWN_LOCK_LONG_PRESS_SPEED.name,
            SettingsKeys.KEY_SPEED_LOCKED.name,
            SettingsKeys.KEY_LOCKED_SPEED.name,
            SettingsKeys.KEY_GESTURE_VOL_BRIGHT.name,
            SettingsKeys.KEY_GESTURE_SEEK_MODE.name,
            SettingsKeys.KEY_GESTURE_STEP_CUSTOM.name,
            SettingsKeys.KEY_GESTURE_SEEK_SECONDS.name,
            SettingsKeys.KEY_GESTURE_SEEK_PERCENT.name,
            SettingsKeys.KEY_DOUBLE_TAP_SEEK.name,
            SettingsKeys.KEY_DOUBLE_TAP_SEEK_SECONDS.name,
            SettingsKeys.KEY_GESTURE_VOLUME_PERCENT.name,
            SettingsKeys.KEY_GESTURE_BRIGHTNESS_PERCENT.name,
            SettingsKeys.KEY_FS_GESTURE_HINT.name,
            SettingsKeys.KEY_PLAYER_CONIC_LIGHT.name,
            SettingsKeys.KEY_PLAYER_LOADING_STYLE.name,
            SettingsKeys.KEY_SPONSOR_BLOCK_ENABLED.name,
            SettingsKeys.KEY_SPONSOR_BADGE_ENABLED.name,
            SettingsKeys.KEY_PROMOTION_BADGE_ENABLED.name,
            SettingsKeys.KEY_SPONSOR_SKIP_MODE.name,
            SettingsKeys.KEY_SPONSOR_CATEGORIES.name,
            SettingsKeys.KEY_SPONSOR_USER_ID.name,
            SettingsKeys.KEY_SPONSOR_SERVER_URL.name,
            SettingsKeys.KEY_AUTO_CHECK_UPDATE.name,
            SettingsKeys.KEY_ACCEPT_PRERELEASE.name,
            SettingsKeys.KEY_IN_APP_UPDATE.name,
            SettingsKeys.KEY_UPDATE_CHECKED_AT.name,
            SettingsKeys.KEY_SKIPPED_UPDATE.name,
            SettingsKeys.KEY_SHOW_VIDEO_DISLIKE.name,
            SettingsKeys.KEY_MESSAGE_BADGE_MODE.name,
            SettingsKeys.KEY_MESSAGE_UNREAD_TYPES.name,
            SettingsKeys.KEY_TRIPLE_LIKE_STYLE.name,
            SettingsKeys.KEY_PORTRAIT_FULLSCREEN.name,
            SettingsKeys.KEY_PORTRAIT_VIDEO_AUTO_EXPAND.name,
            SettingsKeys.KEY_RELATED_VIDEO_CARD_FRAME.name,
            SettingsKeys.KEY_DETAIL_SHOW_CHAPTERS.name,
            SettingsKeys.KEY_DETAIL_CHAPTER_THUMBNAILS.name,
            SettingsKeys.KEY_DETAIL_PARTS_LAYOUT.name,
            SettingsKeys.KEY_DETAIL_PARTS_DEFAULT_EXPANDED.name,
            SettingsKeys.KEY_SPACE_LAST_PLAYED_LOCATE_ENABLED.name,
            SettingsKeys.KEY_SPACE_LAST_PLAYED_CAPSULE_STYLE.name,
            SettingsKeys.KEY_BACKUP_UNLOCKED.name,
            "feed_cover_aspect",
            "feed_columns",
            "feed_text_scale",
            "dynamic_columns",
            "foldable_feed_columns",
            "foldable_dynamic_columns",
            "feed_refresh_count",
            "feed_refresh_on_launch",
            "feed_home_tabs_order",
            "feed_home_tabs_hidden",
            "feed_ranking_section_style",
            "feed_ranking_section_arrow",
            "feed_ranking_section_rid",
            "feed_single_row_top_bar",
            "feed_home_top_bar_left",
            "feed_home_top_bar_right",
            "pinch_zoom_enabled",
            "pinch_card_reflow_enabled",
            "pinch_step_mode",
            "pinch_zoom_sensitivity",
            "pinch_reflow_style_v2",
            "player_top_bar_fullscreen_order",
            "player_top_bar_portrait_order",
            "player_top_bar_fullscreen_hidden",
            "player_top_bar_portrait_hidden",
            "stats_overlay_enabled",
            "stats_overlay_x_fraction",
            "stats_overlay_y_fraction",
            "stats_overlay_fields",
            "auto_next_recommend_popup",
            "auto_next_popup_includes_selections",
            "auto_next_recommend_countdown_seconds",
            "dynamic_cards_enabled",
            "dynamic_cards_reserve",
            "dynamic_cards_activity",
            "dynamic_cards_game",
            "dynamic_cards_pgc",
            "dynamic_cards_video",
            "dynamic_cards_other",
            "dynamic_auto_play",
            "duo_video_rail_fullscreen",
            "duo_video_rail_share",
            "duo_video_rail_queue",
            "duo_video_rail_download",
        )

        val ALWAYS_EXCLUDED_KEYS = setOf(
            "__migrated_from_datastore_pb__",
            "export_tree_uri",
            "export_tree_name",
            "export_dir_bookmark",
            "export_dir_name",
        )

        val SUPPORTED_TYPES = setOf("string", "int", "long", "float", "boolean")
    }
}

@Serializable
private data class BackupDocument(
    val format: String = "bilico-backup",
    val version: Int = 1,
    val kind: String,
    val createdAt: Long,
    val appVersion: String = "",
    val stores: Map<String, Map<String, BackupValue>>,
)

@Serializable
private data class BackupValue(
    val type: String,
    val value: String,
)
