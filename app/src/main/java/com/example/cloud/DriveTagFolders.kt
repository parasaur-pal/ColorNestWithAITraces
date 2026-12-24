package com.example.cloud

import com.example.data.ColoringPage
import java.security.MessageDigest
import java.util.Locale

/**
 * Helpers for mapping ColorNest page tags to sanitized Google Drive subfolder names
 * and safely building Google Drive REST v3 search query literals and appProperties keys.
 */
object DriveTagFolders {
    const val MAIN_FOLDER_NAME = "ColorNest Originals"
    const val FOLDER_MIME_TYPE = "application/vnd.google-apps.folder"
    const val SHORTCUT_MIME_TYPE = "application/vnd.google-apps.shortcut"
    const val APP_PROP_TARGET_ID = "colornestTargetId"
    const val APP_PROP_TAG_KEY = "colornestTagKey"

    private const val MAX_FOLDER_NAME_LENGTH = 64
    private const val MAX_APP_PROP_KEY_UTF8_BYTES = 90
    private val FORBIDDEN_CHARS = Regex("[/\\\\:*?\"<>|\\r\\n\\t]+")
    private val MULTI_SPACE = Regex("\\s+")
    private val TAG_SPLITTER = Regex("[,;]+")

    /**
     * Extracts unique, sanitized tag folder names for a [ColoringPage].
     * Uses category (excluding "Uncategorized"), subcategory, topic, theme, and difficulty.
     * Comma/semicolon-separated values in subcategory, topic, and theme become separate folders.
     * Freeform notes and titles are intentionally excluded.
     */
    fun extractTags(page: ColoringPage): List<String> {
        val candidates = buildList {
            val cat = page.category.trim()
            if (cat.isNotEmpty() && !cat.equals("Uncategorized", ignoreCase = true)) {
                add(cat)
            }
            addAll(splitMultiTag(page.subcategory))
            addAll(splitMultiTag(page.topic))
            addAll(splitMultiTag(page.theme))
            val diff = page.difficulty.trim()
            if (diff.isNotEmpty()) {
                add(diff)
            }
        }
        return deduplicateTags(candidates)
    }

    /**
     * Sanitizes and deduplicates an arbitrary list of tag names case-insensitively,
     * preserving the first encountered display casing.
     */
    fun deduplicateTags(rawTags: List<String>): List<String> {
        val seen = linkedMapOf<String, String>()
        for (raw in rawTags) {
            val cleaned = sanitizeFolderName(raw)
            if (cleaned.isEmpty()) continue
            val key = cleaned.lowercase(Locale.ROOT)
            if (key !in seen) {
                seen[key] = cleaned
            }
        }
        return seen.values.toList()
    }

    /**
     * Converts a raw tag string into a Drive-safe folder name.
     * Returns an empty string if nothing usable remains.
     */
    fun sanitizeFolderName(raw: String): String {
        val normalized = raw
            .replace(FORBIDDEN_CHARS, " ")
            .replace(MULTI_SPACE, " ")
            .trim()
            .trimEnd('.')
            .trim()
        if (normalized.isEmpty()) return ""
        return if (normalized.length <= MAX_FOLDER_NAME_LENGTH) {
            normalized
        } else {
            normalized.take(MAX_FOLDER_NAME_LENGTH).trim().trimEnd('.').trim()
        }
    }

    /**
     * Produces a stable, lowercase lookup key for a tag folder.
     */
    fun normalizeTagKey(raw: String): String =
        sanitizeFolderName(raw).lowercase(Locale.ROOT)

    /**
     * Returns a Drive `appProperties` value guaranteed to stay safely under Drive's
     * 124-byte combined key+value UTF-8 limit.
     */
    fun compactAppPropTagKey(raw: String): String {
        val normalized = normalizeTagKey(raw)
        if (normalized.toByteArray(Charsets.UTF_8).size <= MAX_APP_PROP_KEY_UTF8_BYTES) {
            return normalized
        }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(normalized.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    /**
     * Escapes backslashes and single quotes for Google Drive v3 `q=` string literals.
     */
    fun escapeDriveQueryLiteral(value: String): String =
        value.replace("\\", "\\\\").replace("'", "\\'")

    private fun splitMultiTag(raw: String): List<String> =
        raw.split(TAG_SPLITTER)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
}
