package tab.aid.app.ui.identity

import tab.aid.design.aceHeading
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import tab.aid.app.R
import tab.aid.app.ui.failureMessage
import tab.aid.core.FailureKind
import tab.aid.core.ProfileChange
import tab.aid.core.ProfileDetails
import tab.aid.design.AceMotion
import tab.aid.design.AceNotice
import tab.aid.design.AceNoticeTone
import tab.aid.design.AcePrimaryButton
import tab.aid.design.AceSheet
import tab.aid.design.AceTextButton
import tab.aid.design.AceTextField
import tab.aid.design.AceTheme
import tab.aid.design.AceTypeScale

/**
 * The Edit profile sheet.
 *
 * The fields are the ones `POST /api/me` accepts and the account page edits: display
 * name, username, email, birth date, birth year, gender and timezone. The sheet opens
 * with the current values and sends only what changed — a field left untouched is not
 * in the request, which is how the server tells "leave it alone" from "clear it".
 *
 * A username change can be refused by the server's cooldown; that failure is shown in
 * the sheet, under the fields, so the person can fix the username without losing the
 * rest of the edit.
 */
@Composable
fun EditProfileSheet(
    details: ProfileDetails,
    saving: Boolean,
    errorKind: FailureKind?,
    errorDetail: String?,
    onSave: (ProfileChange) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = AceTheme.palette
    var displayName by remember(details) { mutableStateOf(details.displayName.orEmpty()) }
    var username by remember(details) { mutableStateOf(details.username.orEmpty()) }
    var email by remember(details) { mutableStateOf(details.email.orEmpty()) }
    var birthDate by remember(details) { mutableStateOf(details.birthDate.orEmpty()) }
    var birthYear by remember(details) { mutableStateOf(details.birthYear?.toString().orEmpty()) }
    var gender by remember(details) { mutableStateOf(details.gender.orEmpty()) }
    var timezone by remember(details) { mutableStateOf(details.timezone.orEmpty()) }

    AceSheet(onDismissRequest = { if (!saving) onDismiss() }) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // An error notice arriving (or leaving) grows the sheet with the
                // expressive spring rather than snapping the fields down.
                .animateContentSize(animationSpec = AceMotion.spatial())
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AceTheme.spacing.card)
                .padding(bottom = AceTheme.spacing.card),
        ) {
            Text(
                text = aceHeading(stringResource(R.string.identity_edit_title)),
                style = AceTypeScale.Title,
                color = palette.ink,
            )
            Spacer(Modifier.height(AceTheme.spacing.tight))
            Text(
                text = stringResource(R.string.identity_edit_supporting),
                style = AceTypeScale.Small,
                color = palette.muted,
            )
            Spacer(Modifier.height(AceTheme.spacing.field))

            if (errorKind != null) {
                AceNotice(
                    text = failureMessage(kind = errorKind, detail = errorDetail),
                    tone = AceNoticeTone.Error,
                )
                Spacer(Modifier.height(AceTheme.spacing.field))
            }

            AceTextField(
                value = displayName,
                onValueChange = { displayName = it },
                label = stringResource(R.string.identity_field_display_name),
                enabled = !saving,
            )
            Spacer(Modifier.height(AceTheme.spacing.field))
            AceTextField(
                value = username,
                onValueChange = { username = it },
                label = stringResource(R.string.identity_field_username),
                enabled = !saving,
            )
            if (!details.usernameChangeAllowed) {
                val availableAt = details.usernameChangeAvailableAt
                if (availableAt != null) {
                    Spacer(Modifier.height(AceTheme.spacing.tight))
                    Text(
                        text = stringResource(R.string.identity_edit_username_cooldown, availableAt.take(10)),
                        style = AceTypeScale.Small,
                        color = palette.muted,
                    )
                }
            }
            Spacer(Modifier.height(AceTheme.spacing.field))
            AceTextField(
                value = email,
                onValueChange = { email = it },
                label = stringResource(R.string.identity_field_email),
                enabled = !saving,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            )
            Spacer(Modifier.height(AceTheme.spacing.field))
            AceTextField(
                value = birthDate,
                onValueChange = { birthDate = it },
                label = stringResource(R.string.identity_field_birth_date),
                placeholder = stringResource(R.string.identity_edit_birth_date_hint),
                enabled = !saving,
            )
            Spacer(Modifier.height(AceTheme.spacing.field))
            AceTextField(
                value = birthYear,
                onValueChange = { birthYear = it.filter { char -> char.isDigit() }.take(4) },
                label = stringResource(R.string.identity_field_birth_year),
                enabled = !saving,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            Spacer(Modifier.height(AceTheme.spacing.field))
            AceTextField(
                value = gender,
                onValueChange = { gender = it },
                label = stringResource(R.string.identity_field_gender),
                enabled = !saving,
            )
            Spacer(Modifier.height(AceTheme.spacing.field))
            AceTextField(
                value = timezone,
                onValueChange = { timezone = it },
                label = stringResource(R.string.identity_field_timezone),
                enabled = !saving,
            )

            Spacer(Modifier.height(AceTheme.spacing.card))
            // Only an edited value is judged: a stored one is the server's business.
            val today = java.time.LocalDate.now()
            val dateInvalid = birthDate.isNotBlank() && birthDate != details.birthDate.orEmpty() &&
                runCatching { java.time.LocalDate.parse(birthDate.trim()) }.getOrNull()
                    ?.let { it.isAfter(today) || it.year < 1900 } != false
            val yearInvalid = birthYear.isNotBlank() && birthYear != details.birthYear?.toString().orEmpty() &&
                birthYear.toIntOrNull()?.let { it in 1900..today.year } != true
            if (dateInvalid || yearInvalid) {
                AceNotice(text = stringResource(R.string.identity_edit_birth_invalid), tone = AceNoticeTone.Error)
                Spacer(Modifier.height(AceTheme.spacing.tight))
            }
            AcePrimaryButton(
                text = stringResource(
                    if (saving) R.string.identity_edit_saving else R.string.identity_edit_save,
                ),
                onClick = {
                    val after = details.copy(
                        displayName = displayName.trim().ifBlank { null },
                        username = username.trim().ifBlank { null },
                        email = email.trim().ifBlank { null },
                        birthDate = birthDate.trim().ifBlank { null },
                        birthYear = birthYear.trim().toIntOrNull(),
                        gender = gender.trim().ifBlank { null },
                        timezone = timezone.trim().ifBlank { null },
                    )
                    onSave(ProfileChange.between(details, after))
                },
                enabled = !saving && !dateInvalid && !yearInvalid,
                loading = saving,
            )
            Spacer(Modifier.height(AceTheme.spacing.tight))
            AceTextButton(
                text = stringResource(R.string.identity_edit_cancel),
                onClick = onDismiss,
                enabled = !saving,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
