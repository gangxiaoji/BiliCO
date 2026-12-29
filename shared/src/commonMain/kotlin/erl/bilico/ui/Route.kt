package erl.bilico.ui

sealed interface Route {
    data object Main : Route
    data class Video(
        val bvid: String,
        val startSec: Long = 0L,
        val cid: Long = 0L,
        val commentRootId: Long = 0L,
        val commentTargetId: Long = 0L,
        val commentMatchAuthor: String = "",
        val commentMatchText: String = "",
        val commentMatchMid: Long = 0L,
        val offline: Boolean = false,
        /** 推荐流下发的商业推广（小火箭）内容，只在详情页标题前标注。 */
        val promoted: Boolean = false,
        val cover: String = "",
        val initialAspect: Float = 0f,
    ) : Route
    data class LiveRoom(val roomId: Long) : Route
    data class Space(val mid: Long) : Route
    data class SpaceCollection(val mid: Long, val collectionId: Long, val isSeason: Boolean, val title: String, val total: Int = 0) : Route
    data object History : Route
    data object Favorites : Route
    data class FavoriteFolder(val mediaId: Long, val title: String) : Route
    data object WatchLater : Route
    data object Downloads : Route
    data object Following : Route
    data object ToyLibrary : Route
    data object Settings : Route
    data class SettingsCategory(val categoryKey: String) : Route
    data object StatsOverlaySettings : Route
    data object WideScreenSettings : Route
    data object LandscapeSplitLayoutSettings : Route
    data object BlockManager : Route
    data object About : Route
    data class Pgc(
        val seasonId: Long,
        val epId: Long = 0L,
        val startSec: Long = 0L,
        val offline: Boolean = false,
    ) : Route
    data object Messages : Route
    data object BangumiFollow : Route
    data object Login : Route
    data object WebQrAuthorization : Route
    /** 专门为需要 access_key 的 App 推荐重新建立 APP 登录态。 */
    data object AppLogin : Route
    /** 仅为网页登录二维码授权保存独立 App 凭证，不改动 BiliCO 当前登录态。 */
    data object AppCredentialLogin : Route
    /** 登录一个独立 App 授权账号，凭证按 UID 保存，不替换 BiliCO Cookie 会话。 */
    data object AppCredentialAccountLogin : Route
    data object WebLogin : Route
    data object WebProfileEdit : Route
    data class EmoteManager(val url: String) : Route
    data class WebPage(
        val url: String,
        val title: String = "网页",
        val impersonateBiliApp: Boolean = false,
    ) : Route
    data object Update : Route
    data class Article(
        val cvId: Long,
        val title: String = "",
        val commentRootId: Long = 0L,
        val commentTargetId: Long = 0L,
        val commentMatchAuthor: String = "",
        val commentMatchText: String = "",
        val commentMatchMid: Long = 0L,
    ) : Route
    data class Opus(
        val dynamicId: String,
        val title: String = "",
        val commentRootId: Long = 0L,
        val commentTargetId: Long = 0L,
        val commentMatchAuthor: String = "",
        val commentMatchText: String = "",
        val commentMatchMid: Long = 0L,
    ) : Route
    data class Chat(val talkerId: Long, val talkerName: String = "", val talkerFace: String = "") : Route
    data class Search(val query: String = "") : Route
}

fun Route.isPlayback(): Boolean = this is Route.Video || this is Route.Pgc || this is Route.LiveRoom

/** 该页面上允许展示或退回右下角播放融合球（排除其他播放页及登录/聊天等独立模态页）。 */
fun Route.supportsOrbOverlay(): Boolean = this == Route.Main || (
    !isPlayback() && this !is Route.Chat && this !is Route.Login && this !is Route.WebQrAuthorization && this !is Route.AppLogin && this !is Route.AppCredentialLogin && this !is Route.AppCredentialAccountLogin &&
        this !is Route.WebLogin && this !is Route.WebProfileEdit &&
        this !is Route.EmoteManager && this !is Route.WebPage
    )
