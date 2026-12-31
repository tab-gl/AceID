package tab.aid.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import tab.aid.core.AccountPage
import tab.aid.core.PageRow
import tab.aid.core.PageSection
import tab.aid.core.PageSectionKind

/** Turns the account page documents into rows, ignoring anything it does not recognise. */
internal object AccountPageProjector {

    fun project(page: AccountPage, body: JsonObject): List<PageSection> = when (page) {
        AccountPage.SignInMethods -> listOf(
            PageSection(
                PageSectionKind.Passkeys,
                body.objects("passkeys").map { PageRow(it.text("name").orEmpty(), it.date("createdAt")) },
            ),
            PageSection(PageSectionKind.Emails, emails(body)),
            PageSection(
                PageSectionKind.Providers,
                body.objects("linkedProviders").map { provider ->
                    PageRow(
                        provider.text("provider").orEmpty().replaceFirstChar { it.uppercase() },
                        provider.text("email"),
                    )
                },
            ),
            PageSection(
                PageSectionKind.Authenticator,
                listOf(PageRow("", on = body.flag("totpEnabled") == true)),
            ),
        )

        AccountPage.TrustedBrowsers -> listOf(
            PageSection(
                PageSectionKind.Browsers,
                body.objects("browsers").map {
                    val label = it.text("label")
                    PageRow(
                        title = label ?: it.text("user_agent").orEmpty(),
                        detail = listOfNotNull(label?.let { _ -> it.text("user_agent") }, it.date("last_seen_at"))
                            .joinToString("\n").ifBlank { null },
                        current = it.flag("current") == true,
                    )
                },
            ),
        )

        AccountPage.Webhooks -> listOf(
            PageSection(
                PageSectionKind.Webhooks,
                body.objects("webhooks").map {
                    val url = it.text("url").orEmpty()
                    val label = it.text("label")
                    PageRow(label ?: url, url.takeIf { label != null }, it.flag("enabled"))
                },
            ),
        )
    }

    private fun emails(body: JsonObject): List<PageRow> {
        val primary = body.text("primaryEmail")?.let {
            PageRow(it, on = body.flag("primaryEmailVerified"), current = true)
        }
        return listOfNotNull(primary) + body.objects("emailBinds").mapNotNull { bind ->
            bind.text("email")?.let { PageRow(it, on = bind.flag("verified")) }
        }
    }

    private fun JsonObject.objects(key: String): List<JsonObject> =
        (this[key] as? JsonArray)?.filterIsInstance<JsonObject>().orEmpty()

    private fun JsonObject.text(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

    private fun JsonObject.date(key: String): String? = text(key)?.take(10)

    private fun JsonObject.flag(key: String): Boolean? = (this[key] as? JsonPrimitive)?.booleanOrNull
}
