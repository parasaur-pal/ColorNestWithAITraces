package com.example.ui.model

enum class LibraryFilter(val label: String) {
    ALL("All Pages"),
    USER_GALLERY("User Gallery"),
    ORIGINALS("Originals"),
    FAVORITES("Favorites"),
    NOT_STARTED("Not Started"),
    IN_PROGRESS("In Progress"),
    COMPLETED("Completed"),
    EASY("Easy"),
    MEDIUM("Medium"),
    INTRICATE("Intricate")
}

enum class SortOrder(val label: String) {
    NEWEST("Newest"),
    OLDEST("Oldest"),
    TITLE_ASC("A–Z"),
    TITLE_DESC("Z–A")
}

data class LibraryStats(
    val total: Int = 0,
    val originals: Int = 0,
    val galleryCopies: Int = 0,
    val favorites: Int = 0,
    val notStarted: Int = 0,
    val completed: Int = 0,
    val inProgress: Int = 0,
    val transparentCount: Int = 0
)

data class CategoryNode(
    val name: String,
    val count: Int,
    val subcategories: List<SubcategoryNode>
)

data class SubcategoryNode(
    val name: String,
    val count: Int
)
