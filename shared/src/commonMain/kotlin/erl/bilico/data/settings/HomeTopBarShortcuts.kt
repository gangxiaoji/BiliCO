package erl.bilico.data.settings

/** 首页顶栏可配置的快捷入口项。 */
enum class HomeTopBarShortcut(
    val id: String,
    val label: String,
    val summary: String,
) {
    AVATAR("avatar", "个人头像", "点击切换到「我的」页面"),
    SEARCH("search", "搜索", "展开首页搜索框"),
    MESSAGES("messages", "消息", "打开消息通知并显示未读角标"),
    HISTORY("history", "历史记录", "快速查看观看历史"),
    FAVORITES("favorites", "收藏夹", "快速打开我的收藏夹"),
    WATCH_LATER("watch_later", "稍后再看", "快速查看稍后再看列表"),
    DOWNLOADS("downloads", "离线缓存", "查看已缓存和下载中的视频"),
    BANGUMI_FOLLOW("bangumi_follow", "我的追番", "查看已追番剧与影视"),
    FOLLOWING("following", "关注列表", "查看已关注的 UP 主"),
    SPACE("space", "个人空间", "打开当前账号的个人主页"),
    BLOCK_MANAGER("block_manager", "屏蔽管理", "管理关键词与 UP 主屏蔽"),
    SETTINGS("settings", "设置", "直接进入应用设置"),
    REFRESH("refresh", "刷新首页", "回到顶部并刷新当前首页标签"),
    ;

    companion object {
        fun fromId(id: String): HomeTopBarShortcut? = entries.firstOrNull { it.id == id }
    }
}

/** 首页顶栏快捷入口槽位位置。 */
sealed interface HomeTopBarSlotTarget {
    data object Left : HomeTopBarSlotTarget
    data class Right(val index: Int) : HomeTopBarSlotTarget
}

/**
 * 首页顶栏快捷入口布局：左侧最多 1 个图标，右侧最多 3 个图标，同一入口不重复放置。
 */
data class HomeTopBarShortcutsLayout(
    val left: HomeTopBarShortcut? = DEFAULT_LEFT,
    val right: List<HomeTopBarShortcut> = DEFAULT_RIGHT,
) {
    fun normalized(): HomeTopBarShortcutsLayout {
        val cleanedRight = right
            .asSequence()
            .filter { it != left }
            .distinct()
            .take(MAX_RIGHT)
            .toList()
        return copy(right = cleanedRight)
    }

    fun shortcutAt(target: HomeTopBarSlotTarget): HomeTopBarShortcut? = when (target) {
        HomeTopBarSlotTarget.Left -> left
        is HomeTopBarSlotTarget.Right -> right.getOrNull(target.index)
    }

    fun withLeft(shortcut: HomeTopBarShortcut?): HomeTopBarShortcutsLayout {
        if (shortcut == left) return this
        val nextRight = if (shortcut == null) right else right.filterNot { it == shortcut }
        return HomeTopBarShortcutsLayout(left = shortcut, right = nextRight).normalized()
    }

    fun addRight(shortcut: HomeTopBarShortcut): HomeTopBarShortcutsLayout {
        if (shortcut in right || right.size >= MAX_RIGHT) return this
        val nextLeft = if (left == shortcut) null else left
        return HomeTopBarShortcutsLayout(left = nextLeft, right = right + shortcut).normalized()
    }

    fun removeRight(shortcut: HomeTopBarShortcut): HomeTopBarShortcutsLayout {
        if (shortcut !in right) return this
        return copy(right = right.filterNot { it == shortcut })
    }

    fun moveRight(from: Int, to: Int): HomeTopBarShortcutsLayout {
        if (from !in right.indices || to !in right.indices || from == to) return this
        val reordered = right.toMutableList().apply {
            add(to, removeAt(from))
        }
        return copy(right = reordered)
    }

    fun removeSlot(target: HomeTopBarSlotTarget): HomeTopBarShortcutsLayout = when (target) {
        HomeTopBarSlotTarget.Left -> withLeft(null)
        is HomeTopBarSlotTarget.Right -> right.getOrNull(target.index)?.let(::removeRight) ?: this
    }

    fun swapSlots(from: HomeTopBarSlotTarget, to: HomeTopBarSlotTarget): HomeTopBarShortcutsLayout {
        if (from == to) return this
        val valFrom = shortcutAt(from) ?: return this
        val valTo = shortcutAt(to)
        return when {
            from is HomeTopBarSlotTarget.Right && to is HomeTopBarSlotTarget.Right -> {
                if (valTo == null) {
                    val reordered = right.filterIndexed { i, _ -> i != from.index } + valFrom
                    copy(right = reordered).normalized()
                } else {
                    val reordered = right.toMutableList().apply {
                        this[from.index] = valTo
                        this[to.index] = valFrom
                    }
                    copy(right = reordered).normalized()
                }
            }
            from is HomeTopBarSlotTarget.Left && to is HomeTopBarSlotTarget.Right -> {
                if (valTo != null) {
                    val nextRight = right.toMutableList().apply { this[to.index] = valFrom }
                    HomeTopBarShortcutsLayout(left = valTo, right = nextRight).normalized()
                } else if (right.size < MAX_RIGHT) {
                    HomeTopBarShortcutsLayout(left = null, right = right + valFrom).normalized()
                } else {
                    this
                }
            }
            from is HomeTopBarSlotTarget.Right && to is HomeTopBarSlotTarget.Left -> {
                if (valTo != null) {
                    val nextRight = right.toMutableList().apply { this[from.index] = valTo }
                    HomeTopBarShortcutsLayout(left = valFrom, right = nextRight).normalized()
                } else {
                    val nextRight = right.filterIndexed { i, _ -> i != from.index }
                    HomeTopBarShortcutsLayout(left = valFrom, right = nextRight).normalized()
                }
            }
            else -> this
        }
    }

    fun placeShortcutAt(
        shortcut: HomeTopBarShortcut,
        target: HomeTopBarSlotTarget,
    ): HomeTopBarShortcutsLayout = when (target) {
        HomeTopBarSlotTarget.Left -> withLeft(shortcut)
        is HomeTopBarSlotTarget.Right -> {
            val existingIdx = right.indexOf(shortcut)
            when {
                existingIdx != -1 && target.index in right.indices ->
                    swapSlots(HomeTopBarSlotTarget.Right(existingIdx), target)
                existingIdx != -1 ->
                    if (existingIdx == right.lastIndex) this else moveRight(existingIdx, right.lastIndex)
                target.index in right.indices -> {
                    val nextLeft = if (left == shortcut) null else left
                    val nextRight = right.toMutableList().apply { this[target.index] = shortcut }
                    HomeTopBarShortcutsLayout(left = nextLeft, right = nextRight).normalized()
                }
                right.size < MAX_RIGHT -> addRight(shortcut)
                else -> this
            }
        }
    }

    fun insertRightAt(shortcut: HomeTopBarShortcut, index: Int): HomeTopBarShortcutsLayout {
        val nextLeft = if (left == shortcut) null else left
        val oldIdx = right.indexOf(shortcut)
        if (oldIdx != -1) {
            val without = right.filterIndexed { i, _ -> i != oldIdx }.toMutableList()
            val bounded = index.coerceIn(0, without.size)
            without.add(bounded, shortcut)
            return HomeTopBarShortcutsLayout(left = nextLeft, right = without).normalized()
        }
        if (right.size >= MAX_RIGHT) return this
        val bounded = index.coerceIn(0, right.size)
        val nextRight = right.toMutableList().apply { add(bounded, shortcut) }
        return HomeTopBarShortcutsLayout(left = nextLeft, right = nextRight).normalized()
    }

    fun availableShortcuts(): List<HomeTopBarShortcut> =
        HomeTopBarShortcut.entries.filter { it != left && it !in right }

    fun summaryText(): String {
        val leftLabel = left?.label ?: "无"
        val rightLabel = if (right.isEmpty()) "无" else right.joinToString(" · ") { it.label }
        return "左侧：$leftLabel · 右侧：$rightLabel"
    }

    companion object {
        const val MAX_LEFT = 1
        const val MAX_RIGHT = 3
        val DEFAULT_LEFT = HomeTopBarShortcut.AVATAR
        val DEFAULT_RIGHT = listOf(
            HomeTopBarShortcut.SEARCH,
            HomeTopBarShortcut.HISTORY,
            HomeTopBarShortcut.MESSAGES,
        )

        fun parse(leftRaw: String?, rightRaw: String?): HomeTopBarShortcutsLayout {
            val parsedLeft = if (leftRaw == null) {
                DEFAULT_LEFT
            } else {
                HomeTopBarShortcut.fromId(leftRaw.trim())
            }
            val parsedRight = if (rightRaw == null) {
                DEFAULT_RIGHT
            } else {
                rightRaw.split(',')
                    .mapNotNull { HomeTopBarShortcut.fromId(it.trim()) }
                    .distinct()
                    .take(MAX_RIGHT)
            }
            val rightWithHistory = if (
                HomeTopBarShortcut.MESSAGES in parsedRight &&
                HomeTopBarShortcut.HISTORY !in parsedRight &&
                parsedRight.size < MAX_RIGHT
            ) {
                parsedRight.toMutableList().apply {
                    add(indexOf(HomeTopBarShortcut.MESSAGES), HomeTopBarShortcut.HISTORY)
                }
            } else {
                parsedRight
            }
            return HomeTopBarShortcutsLayout(left = parsedLeft, right = rightWithHistory).normalized()
        }
    }
}
