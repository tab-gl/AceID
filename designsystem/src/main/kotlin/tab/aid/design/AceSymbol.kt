package tab.aid.design

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The Ace ID icon pack.
 *
 * The app's interface glyphs are the Hugeicons set
 * (https://icon-sets.iconify.design/hugeicons, MIT), 24×24, rounded stroke geometry.
 * Every symbol carries two cuts of its glyph: [icon] is the set's own 1.5 stroke and
 * [boldIcon] the same geometry at 2.2 — the heavier cut the selected destination wears.
 * Each is converted from the set's SVG source to a `VectorDrawable` with fill/stroke
 * bound to `?attr/currentColor` so it can be tinted. Nothing is redrawn.
 *
 * [AceIcon] draws the linear cut by default and the bold cut when `filled = true` — the
 * bottom bar uses the bold cut for the selected destination, and animates it on the
 * way in (see `AceNavIcon` in AceNavigation.kt, after hugeicons-animated's gestures).
 *
 * Ace ID's own brand marks (the logo, and the Instagram and Bluesky marks) are not in
 * Hugeicons and stay the product's artwork, so they have one cut for both. Provider
 * logos live in [AceProvider].
 */
enum class AceSymbols(val icon: Int, val boldIcon: Int = icon) {
    User(R.drawable.ic_ace_user_linear, R.drawable.ic_ace_user_bold),
    Shield(R.drawable.ic_ace_shield_linear, R.drawable.ic_ace_shield_bold),
    LogIn(R.drawable.ic_ace_login_linear, R.drawable.ic_ace_login_bold),
    LogOut(R.drawable.ic_ace_logout_linear, R.drawable.ic_ace_logout_bold),
    Grid(R.drawable.ic_ace_grid_linear, R.drawable.ic_ace_grid_bold),
    Home(R.drawable.ic_ace_home_linear, R.drawable.ic_ace_home_bold),
    Key(R.drawable.ic_ace_key_linear, R.drawable.ic_ace_key_bold),
    Link(R.drawable.ic_ace_link_linear, R.drawable.ic_ace_link_bold),
    Unlink(R.drawable.ic_ace_unlink_linear, R.drawable.ic_ace_unlink_bold),
    Devices(R.drawable.ic_ace_devices_linear, R.drawable.ic_ace_devices_bold),
    Gear(R.drawable.ic_ace_gear_linear, R.drawable.ic_ace_gear_bold),
    Bell(R.drawable.ic_ace_bell_linear, R.drawable.ic_ace_bell_bold),
    Mail(R.drawable.ic_ace_mail_linear, R.drawable.ic_ace_mail_bold),
    Pencil(R.drawable.ic_ace_pencil_linear, R.drawable.ic_ace_pencil_bold),
    Edit(R.drawable.ic_ace_edit_linear, R.drawable.ic_ace_edit_bold),
    Trash(R.drawable.ic_ace_trash_linear, R.drawable.ic_ace_trash_bold),
    Clock(R.drawable.ic_ace_clock_linear, R.drawable.ic_ace_clock_bold),
    Eye(R.drawable.ic_ace_eye_linear, R.drawable.ic_ace_eye_bold),
    Copy(R.drawable.ic_ace_copy_linear, R.drawable.ic_ace_copy_bold),
    Clipboard(R.drawable.ic_ace_clipboard_linear, R.drawable.ic_ace_clipboard_bold),
    Check(R.drawable.ic_ace_check_linear, R.drawable.ic_ace_check_bold),
    Close(R.drawable.ic_ace_close_linear, R.drawable.ic_ace_close_bold),
    Fingerprint(R.drawable.ic_ace_fingerprint_linear, R.drawable.ic_ace_fingerprint_bold),
    Qr(R.drawable.ic_ace_qr_linear, R.drawable.ic_ace_qr_bold),
    External(R.drawable.ic_ace_external_linear, R.drawable.ic_ace_external_bold),
    Refresh(R.drawable.ic_ace_refresh_linear, R.drawable.ic_ace_refresh_bold),
    Download(R.drawable.ic_ace_download_linear, R.drawable.ic_ace_download_bold),
    Upload(R.drawable.ic_ace_upload_linear, R.drawable.ic_ace_upload_bold),
    Sun(R.drawable.ic_ace_sun_linear, R.drawable.ic_ace_sun_bold),
    Moon(R.drawable.ic_ace_moon_linear, R.drawable.ic_ace_moon_bold),
    Swap(R.drawable.ic_ace_swap_linear, R.drawable.ic_ace_swap_bold),
    Lock(R.drawable.ic_ace_lock_linear, R.drawable.ic_ace_lock_bold),
    Alert(R.drawable.ic_ace_alert_linear, R.drawable.ic_ace_alert_bold),
    Location(R.drawable.ic_ace_location_linear, R.drawable.ic_ace_location_bold),
    Calendar(R.drawable.ic_ace_calendar_linear, R.drawable.ic_ace_calendar_bold),
    Globe(R.drawable.ic_ace_globe_linear, R.drawable.ic_ace_globe_bold),
    Image(R.drawable.ic_ace_image_linear, R.drawable.ic_ace_image_bold),
    Save(R.drawable.ic_ace_save_linear, R.drawable.ic_ace_save_bold),
    Instagram(R.drawable.ic_ace_instagram),
    Bluesky(R.drawable.ic_ace_bluesky),
    Cake(R.drawable.ic_ace_cake_linear, R.drawable.ic_ace_cake_bold),
    Logo(R.drawable.ic_ace_logo),
    Chevron(R.drawable.ic_ace_chevron_linear, R.drawable.ic_ace_chevron_bold),
}

/**
 * Draws an Ace ID glyph.
 *
 * Icons are decorative by default (the surrounding control carries the label); pass
 * [contentDescription] only when the glyph is the sole meaning of the element.
 *
 * [filled] picks the bold cut of the glyph — the selected destination in the bottom bar
 * is the place for it; everything else takes the linear cut.
 */
@Composable
fun AceIcon(
    symbol: AceSymbols,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    tint: Color = AceTheme.palette.ink,
    filled: Boolean = false,
    contentDescription: String? = null,
) {
    val resolved = if (filled) symbol.boldIcon else symbol.icon
    Icon(
        painter = painterResource(resolved),
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier.size(size),
    )
}
