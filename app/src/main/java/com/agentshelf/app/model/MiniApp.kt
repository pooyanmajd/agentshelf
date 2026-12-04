package com.agentshelf.app.model

data class MiniAppDefinition(
    val title: String,
    val screens: List<MiniAppScreen>,
    val coverSourceId: String? = null,
)

data class MiniAppScreen(
    val title: String,
    val components: List<MiniAppComponent>,
)

data class MiniAppComponent(
    val type: ComponentType,
    val label: String,
    val body: String? = null,
    val source: String? = null,
    val date: String? = null,
    val items: List<MiniAppItem> = emptyList(),
    val columns: List<String> = emptyList(),
    val rows: List<List<String>> = emptyList(),
    val options: List<String> = emptyList(),
    val sourceId: String? = null,
    val minutes: Int? = null,
)

data class MiniAppItem(
    val title: String,
    val detail: String? = null,
    val value: String? = null,
    val status: String? = null,
)

enum class ComponentType(val wireName: String) {
    HEADING("heading"),
    TEXT("text"),
    LIST("list"),
    ARTICLE("article"),
    FIXTURES("fixtures"),
    SCORES("scores"),
    STATS("stats"),
    TABLE("table"),
    TIMELINE("timeline"),
    PROGRESS("progress"),
    SINGLE_CHOICE("single-choice"),
    NEWS("news"),
    REMINDER("reminder"),
    COUNTER("counter"),
    CHECK("check"),
    NOTE("note"),
    IMAGE("image"),
    ;

    val keepsUserValue: Boolean
        get() = this == PROGRESS ||
            this == SINGLE_CHOICE ||
            this == COUNTER ||
            this == CHECK ||
            this == NOTE

    companion object {
        fun fromWireName(value: String): ComponentType? = entries.firstOrNull { it.wireName == value }
    }
}

object StudioImageSources {
    const val STADIUM = "stadium"
    const val BOTANICAL = "botanical"
    const val NEWSROOM = "newsroom"
    const val MOUNTAINS = "mountains"
    const val OCEAN = "ocean"
    const val CITY = "city"
    const val LIBRARY = "library"
    const val KITCHEN = "kitchen"
    const val SPACE = "space"

    val all = listOf(
        STADIUM,
        BOTANICAL,
        NEWSROOM,
        MOUNTAINS,
        OCEAN,
        CITY,
        LIBRARY,
        KITCHEN,
        SPACE,
    )

    fun isSupported(sourceId: String): Boolean = sourceId in all
}

data class SavedMiniApp(
    val id: String,
    val rawDefinition: String,
    val definition: MiniAppDefinition,
    val controlIds: List<List<String>> = emptyList(),
) {
    fun controlId(screenIndex: Int, componentIndex: Int): String {
        return controlIds.getOrNull(screenIndex)?.getOrNull(componentIndex)
            ?: "legacy:$screenIndex:$componentIndex"
    }
}

data class MiniAppRevision(
    val id: String,
    val instruction: String,
    val rawDefinition: String,
    val createdAt: Long,
)

data class MiniAppRevisionSummary(
    val id: String,
    val instruction: String,
    val createdAt: Long,
)

data class GeneratedMiniApp(
    val rawDefinition: String,
    val definition: MiniAppDefinition,
    val originControlIds: List<List<String?>> = emptyList(),
)
