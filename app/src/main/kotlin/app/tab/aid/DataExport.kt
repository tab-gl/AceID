package app.tab.aid

import org.json.JSONArray
import org.json.JSONObject
import tab.aid.core.AccountRepository

/**
 * "Export my data" (production checklist 85).
 *
 * The account document, the devices and the activity the app already reads, as one JSON
 * text the share sheet can carry. It makes the same read-only GET calls the screens make
 * — nothing new is asked of the service and nothing is written anywhere except the text
 * the person chooses to send.
 *
 * The activity is paged up to [MAX_ACTIVITY_PAGES] pages so a year of entries does not
 * turn one tap into hundreds of requests; the page cap is stated in the document itself
 * so a partial export cannot be mistaken for a complete one.
 */
object DataExport {

    private const val MAX_ACTIVITY_PAGES = 10
    private const val PAGE_SIZE = 100

    suspend fun build(repository: AccountRepository): String {
        val root = JSONObject()
        root.put("exported_at", System.currentTimeMillis() / 1000L)

        val account = repository.me(fresh = true)
        root.put("account", JSONObject().apply {
            put("sub", account.subject)
            put("name", account.displayName ?: JSONObject.NULL)
            put("email", account.email ?: JSONObject.NULL)
            put("username", account.username ?: JSONObject.NULL)
            put("picture", account.pictureUrl ?: JSONObject.NULL)
            put("claims", JSONObject(account.claims as Map<*, *>))
        })

        val devices = JSONArray()
        repository.devices().forEach { device ->
            devices.put(JSONObject().apply {
                put("id", device.id)
                put("name", device.name ?: JSONObject.NULL)
                put("platform", device.platform ?: JSONObject.NULL)
                put("last_seen_at", device.lastSeenAt ?: JSONObject.NULL)
                put("created_at", device.createdAt ?: JSONObject.NULL)
                put("current", device.current)
                put("trusted", device.trusted ?: JSONObject.NULL)
                put("revoked", device.revoked)
            })
        }
        root.put("devices", devices)

        val activity = JSONArray()
        var cursor: String? = null
        var pages = 0
        do {
            val page = repository.activity(limit = PAGE_SIZE, cursor = cursor)
            page.entries.forEach { entry ->
                activity.put(JSONObject().apply {
                    put("id", entry.id)
                    put("at", entry.occurredAtEpochSeconds ?: JSONObject.NULL)
                    put("category", entry.category ?: JSONObject.NULL)
                    put("action", entry.action ?: JSONObject.NULL)
                    put("detail", entry.detail ?: JSONObject.NULL)
                    put("security", entry.securityRelevant)
                })
            }
            cursor = page.nextCursor
            pages += 1
        } while (cursor != null && pages < MAX_ACTIVITY_PAGES)
        root.put("activity", activity)
        root.put("activity_pages_exported", pages)
        root.put("activity_truncated", cursor != null)

        return root.toString(2)
    }
}
