package app.tab.aid.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import tab.aid.core.AccountPage
import app.tab.aid.ui.account.pageTitle
import app.tab.aid.ui.LocalDeveloperMode
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.sp
import app.tab.aid.R
import tab.aid.core.AppPreferences
import tab.aid.core.AceIdConfig
import tab.aid.core.ThemeChoice
import tab.aid.design.AceActionTile
import tab.aid.design.AceBackButton
import tab.aid.design.AceCard
import tab.aid.design.AceDivider
import tab.aid.design.AceKeyValue
import tab.aid.design.AceListRow
import tab.aid.design.AceNotice
import tab.aid.design.AceNoticeTone
import tab.aid.design.AcePageHeading
import tab.aid.design.AceSectionLabel
import tab.aid.design.AceSegmented
import tab.aid.design.AceStatusChip
import tab.aid.design.AceSwitchRow
import tab.aid.design.AceSymbols
import tab.aid.design.AceTypeScale
import tab.aid.design.AceTheme

/**
 * Settings.
 *
 * Ace ID documents theme, language and haptics as per-device preferences, and
 * adds an optional local app lock. Everything shown here is one of those. The
 * client id and issuer are displayed (they are public) so a tester can confirm
 * which environment a build talks to — a build problem that is otherwise
 * invisible.
 */
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    preferences: AppPreferences,
    config: AceIdConfig,
    biometricAvailable: Boolean,
    onSetTheme: (ThemeChoice) -> Unit,
    onSetHaptics: (Boolean) -> Unit,
    onSetBiometricLock: (Boolean) -> Unit,
    onSignOut: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenTerms: () -> Unit,
    onOpenIdentityWeb: () -> Unit,
    onOpenDeleteId: () -> Unit,
    modifier: Modifier = Modifier,
    onSetDeveloperMode: (Boolean) -> Unit = {},
    onOpenPage: (AccountPage) -> Unit = {},
    onSetNotifications: (Boolean) -> Unit = {},
    onExportData: () -> Unit = {},
    onShareDiagnostics: () -> Unit = {},
) {
    val developer = LocalDeveloperMode.current
    val palette = AceTheme.palette
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = AceTheme.spacing.screenGutter),
    ) {
        Spacer(Modifier.height(AceTheme.spacing.half))
        AceBackButton(onClick = onBack)
        Spacer(Modifier.height(AceTheme.spacing.tight))
        AcePageHeading(
            eyebrow = stringResource(R.string.settings_eyebrow),
            title = stringResource(R.string.settings_title),
            supporting = stringResource(R.string.settings_supporting),
        )
        Spacer(Modifier.height(AceTheme.spacing.card))

        AceCard(Modifier.fillMaxWidth()) {
            AceSectionLabel(stringResource(R.string.settings_account))
            Spacer(Modifier.height(AceTheme.spacing.half))
            AccountPage.entries
                .filter { developer || it != AccountPage.Webhooks }
                .forEachIndexed { index, page ->
                    if (index > 0) AceDivider()
                    AceListRow(
                        title = stringResource(pageTitle(page)),
                        leading = AceSymbols.Shield,
                        showChevron = true,
                        onClick = { onOpenPage(page) },
                    )
                }
        }

        Spacer(Modifier.height(AceTheme.spacing.tight))

        AceCard(Modifier.fillMaxWidth()) {
            AceSectionLabel(stringResource(R.string.settings_appearance))
            Spacer(Modifier.height(AceTheme.spacing.tight))
            AceSegmented(
                options = listOf(
                    ThemeChoice.System to stringResource(R.string.settings_theme_system),
                    ThemeChoice.Light to stringResource(R.string.settings_theme_light),
                    ThemeChoice.Dark to stringResource(R.string.settings_theme_dark),
                ),
                selected = preferences.theme,
                onSelect = onSetTheme,
            )
            Spacer(Modifier.height(AceTheme.spacing.step))
            Text(
                text = stringResource(R.string.settings_theme_note),
                style = AceTypeScale.Small,
                color = palette.muted,
            )
        }

        Spacer(Modifier.height(AceTheme.spacing.tight))

        AceCard(Modifier.fillMaxWidth()) {
            AceSectionLabel(stringResource(R.string.settings_behaviour))
            Spacer(Modifier.height(AceTheme.spacing.half))
            AceSwitchRow(
                title = stringResource(R.string.settings_haptics),
                description = stringResource(R.string.settings_haptics_description),
                checked = preferences.hapticsEnabled,
                onCheckedChange = onSetHaptics,
            )
            // Alerts need the runtime permission on Android 13+. It is asked for at the
            // moment the switch goes on, not at launch, so the prompt arrives with the
            // reason attached.
            val context = LocalContext.current
            val permissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission(),
            ) { granted ->
                onSetNotifications(granted)
            }
            AceSwitchRow(
                title = stringResource(R.string.settings_notifications),
                description = stringResource(R.string.settings_notifications_description),
                checked = preferences.notificationsEnabled,
                onCheckedChange = { wanted ->
                    if (!wanted) {
                        onSetNotifications(false)
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                        PackageManager.PERMISSION_GRANTED
                    ) {
                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        onSetNotifications(true)
                    }
                },
            )
            AceDivider()
            AceSwitchRow(
                title = stringResource(R.string.settings_biometric),
                description = if (biometricAvailable) {
                    stringResource(R.string.settings_biometric_available)
                } else {
                    stringResource(R.string.settings_biometric_unavailable)
                },
                checked = preferences.biometricLockEnabled && biometricAvailable,
                enabled = biometricAvailable,
                onCheckedChange = onSetBiometricLock,
            )
            AceDivider()
            AceSwitchRow(
                title = stringResource(R.string.settings_developer),
                description = stringResource(R.string.settings_developer_description),
                checked = developer,
                onCheckedChange = onSetDeveloperMode,
            )
        }

        if (!biometricAvailable && preferences.biometricLockEnabled) {
            Spacer(Modifier.height(AceTheme.spacing.step))
            AceNotice(
                text = stringResource(R.string.settings_biometric_saved_notice),
                tone = AceNoticeTone.Warning,
            )
        }

        Spacer(Modifier.height(AceTheme.spacing.tight))

        if (developer) {
            AceCard(Modifier.fillMaxWidth()) {
                AceSectionLabel(stringResource(R.string.settings_environment))
                Spacer(Modifier.height(AceTheme.spacing.step))
                // Identifiers, not prose: a client id, an issuer and a redirect URI are read
                // character by character and copied into AIDC, so they render in the mono
                // face and wrap instead of truncating.
                val clientId = config.clientId.takeIf { it.isNotBlank() }
                if (clientId != null) {
                    AceKeyValue(label = stringResource(R.string.settings_client_id), value = clientId, mono = true)
                } else {
                    AceNotice(
                        text = stringResource(R.string.settings_no_client_id),
                        tone = AceNoticeTone.Error,
                    )
                }
                Spacer(Modifier.height(AceTheme.spacing.step))
                AceKeyValue(label = stringResource(R.string.settings_issuer), value = config.issuer, mono = true)
                Spacer(Modifier.height(AceTheme.spacing.step))
                AceKeyValue(label = stringResource(R.string.settings_redirect_uri), value = config.redirectUri, mono = true)
            }

            Spacer(Modifier.height(AceTheme.spacing.tight))
        }

        AceCard(Modifier.fillMaxWidth()) {
            AceSectionLabel(stringResource(R.string.settings_data))
            Spacer(Modifier.height(AceTheme.spacing.half))
            AceActionTile(
                title = stringResource(R.string.settings_export),
                supporting = stringResource(R.string.settings_export_supporting),
                symbol = AceSymbols.Download,
                onClick = onExportData,
                modifier = Modifier.fillMaxWidth(),
            )
            AceDivider()
            AceActionTile(
                title = stringResource(R.string.settings_diagnostics),
                supporting = stringResource(R.string.settings_diagnostics_supporting),
                symbol = AceSymbols.Clipboard,
                onClick = onShareDiagnostics,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(Modifier.height(AceTheme.spacing.tight))

        AceCard(Modifier.fillMaxWidth()) {
            AceSectionLabel(stringResource(R.string.settings_session))
            Spacer(Modifier.height(AceTheme.spacing.step))
            Text(
                text = stringResource(R.string.settings_sign_out_body),
                style = AceTypeScale.Small,
                color = palette.muted,
            )
            Spacer(Modifier.height(AceTheme.spacing.tight))
            AceActionTile(
                title = stringResource(R.string.settings_sign_out),
                supporting = stringResource(R.string.settings_sign_out_supporting),
                symbol = AceSymbols.LogOut,
                onClick = onSignOut,
                destructive = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(Modifier.height(AceTheme.spacing.tight))

        AceCard(Modifier.fillMaxWidth()) {
            AceSectionLabel(stringResource(R.string.settings_about))
            Spacer(Modifier.height(AceTheme.spacing.half))
            AboutRow(stringResource(R.string.settings_privacy), onOpenPrivacy)
            AceDivider()
            AboutRow(stringResource(R.string.settings_terms), onOpenTerms)
            AceDivider()
            AboutRow(stringResource(R.string.settings_manage), onOpenIdentityWeb)
            AceDivider()
            // Deletion is a browser flow: the endpoint requires a first-party browser
            // session cookie, which a native Bearer client never has. The app therefore
            // links out and says so, rather than offering a button that could not work.
            AboutRow(
                label = stringResource(R.string.settings_delete),
                onClick = onOpenDeleteId,
                supporting = stringResource(R.string.settings_delete_supporting),
            )
            AceDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = AceTheme.spacing.tight),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AceStatusChip(label = stringResource(R.string.settings_platform_chip), tone = palette.ink)
                Spacer(Modifier.weight(1f))
                Text(
                    text = app.tab.aid.BuildConfig.VERSION_NAME,
                    style = AceTypeScale.Chip.copy(fontSize = 10.sp),
                    color = palette.muted,
                )
            }
        }

        Spacer(Modifier.height(AceTheme.spacing.display))
    }
}


@Composable
private fun AboutRow(
    label: String,
    onClick: () -> Unit,
    supporting: String? = null,
) {
    AceListRow(
        title = label,
        supporting = supporting,
        leading = AceSymbols.External,
        onClick = onClick,
    )
}
