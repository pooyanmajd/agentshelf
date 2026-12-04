package com.agentshelf.app.model

data class MiniAppDefinition(
    val title: String,
    val screens: List<MiniAppScreen>,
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
    ;

    companion object {
        fun fromWireName(value: String): ComponentType? = entries.firstOrNull { it.wireName == value }
    }
}

data class SavedMiniApp(
    val id: String,
    val rawDefinition: String,
    val definition: MiniAppDefinition,
)

data class GeneratedMiniApp(
    val rawDefinition: String,
    val definition: MiniAppDefinition,
)
