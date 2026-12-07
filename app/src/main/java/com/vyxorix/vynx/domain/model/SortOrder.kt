package com.vyxorix.vynx.domain.model

/**
 * Default sort ordering options for workspace lists.
 */
enum class SortOrder(val label: String) {
    UPDATED_DESC("Recently updated"),
    CREATED_DESC("Newest created"),
    TITLE_ASC("Title A–Z")
}
