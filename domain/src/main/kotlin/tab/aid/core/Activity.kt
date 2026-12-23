package tab.aid.core

/**
 * One entry of the account's activity log: a sign-in, a consent grant, a security
 * change. Modelled from the product's own description of `GET /api/me/logs`
 * (`identity.ace-base.cc/llms.txt`) and the activity view at `/me/activity`.
 *
 * The service strips sensitive metadata before returning a row, so this model does
 * not carry an IP address, a user agent or a device fingerprint — it carries what the
 * product says it is willing to show, no more.
 */
data class ActivityEntry(
    /** Server-assigned identifier, used as the list key and for paging. */
    val id: String,
    /** Epoch seconds, as the log endpoint reports them. Null when the row has none. */
    val occurredAtEpochSeconds: Long?,
    /** The product's category for the row ("auth", "app", "security", …). */
    val category: String?,
    /** Short human-readable action, e.g. "Signed in". */
    val action: String?,
    /** Optional detail line: which app, which method, which device class. */
    val detail: String?,
    /** Whether the row is a security-relevant change, so the UI can mark it. */
    val securityRelevant: Boolean,
    /** Server-stripped metadata, projected to scalars only (objects/arrays dropped). */
    val metadata: Map<String, String> = emptyMap(),
) {
    /** Falls back to the category, then to a neutral label, so a row is never blank. */
    val title: String
        get() = action?.takeIf { it.isNotBlank() }
            ?: category?.takeIf { it.isNotBlank() }?.replaceFirstChar { it.uppercase() }
            ?: "Activity"
}

/**
 * The paged result of a log query.
 *
 * Cursor-based, as the native contract documents: [nextCursor] is the value the server
 * returned and must be sent back unchanged. It is null when the server did not include
 * one, which is how the guide says paging ends — so a missing cursor is a stop, never a
 * reason to guess an offset.
 */
data class ActivityPage(
    val entries: List<ActivityEntry>,
    val nextCursor: String?,
    /** Total number of rows the service holds, when the server reports it. */
    val total: Int? = null,
) {
    val hasMore: Boolean get() = nextCursor != null
}
