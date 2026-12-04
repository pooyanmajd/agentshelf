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
)

enum class ComponentType(val wireName: String) {
    TEXT("text"),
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
