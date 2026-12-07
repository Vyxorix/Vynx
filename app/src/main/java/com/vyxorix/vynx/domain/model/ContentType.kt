package com.vyxorix.vynx.domain.model

/**
 * Built-in v1 content types supported by VYNX.
 * Video is intentionally excluded from v1 scope.
 */
enum class ContentType {
    TEXT,
    NOTE,
    CODE_SNIPPET,
    MARKDOWN,
    CLIPBOARD,
    URL,
    IMAGE,
    DOCUMENT,
    FILE,
    TEMPLATE,
    WORKFLOW
}
