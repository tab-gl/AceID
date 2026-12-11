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
 * Ace ID ships its own glyphs — filled, even-odd, 24×24, traced from the product's
 * icon sheet — in the web frontend (`public/js/ace-icons.js`). The drawables here
 * are those paths, unmodified apart from their fill being bound to
 * `?attr/currentColor` so a `VectorDrawable` can be tinted. Nothing is redrawn and
 * no Material Icons or generic outline sets are used.
 *
 * The pack is single-weight: Ace ID has an outline *and* a bold treatment, and the
 * bold variant is the one carried here, because it is what the web app renders.
 * `AceIcon(..., filled = true)` therefore selects the same artwork; the parameter
 * exists so call sites do not have to change if a light weight is added upstream.
 */
enum class AceSymbols(val icon: Int) {
    User(R.drawable.ic_ace_user),
    Shield(R.drawable.ic_ace_shield),
    LogIn(R.drawable.ic_ace_login),
    LogOut(R.drawable.ic_ace_logout),
    Grid(R.drawable.ic_ace_grid),
    Home(R.drawable.ic_ace_home),
    Key(R.drawable.ic_ace_key),
    Link(R.drawable.ic_ace_link),
    Unlink(R.drawable.ic_ace_unlink),
    Devices(R.drawable.ic_ace_devices),
    Gear(R.drawable.ic_ace_gear),
    Bell(R.drawable.ic_ace_bell),
    Mail(R.drawable.ic_ace_mail),
    Pencil(R.drawable.ic_ace_pencil),
    Edit(R.drawable.ic_ace_edit),
    Trash(R.drawable.ic_ace_trash),
    Clock(R.drawable.ic_ace_clock),
    Eye(R.drawable.ic_ace_eye),
    Copy(R.drawable.ic_ace_copy),
    Clipboard(R.drawable.ic_ace_clipboard),
    Check(R.drawable.ic_ace_check),
    Close(R.drawable.ic_ace_x),
    Fingerprint(R.drawable.ic_ace_fingerprint),
    Qr(R.drawable.ic_ace_qr),
    External(R.drawable.ic_ace_external),
    Refresh(R.drawable.ic_ace_refresh),
    Download(R.drawable.ic_ace_download),
    Upload(R.drawable.ic_ace_upload),
    Sun(R.drawable.ic_ace_sun),
    Moon(R.drawable.ic_ace_moon),
    Swap(R.drawable.ic_ace_swap),
    Lock(R.drawable.ic_ace_lock),
    Alert(R.drawable.ic_ace_alert),
    Location(R.drawable.ic_ace_location),
    Calendar(R.drawable.ic_ace_calendar),
    Globe(R.drawable.ic_ace_globe),
    Image(R.drawable.ic_ace_image),
    Save(R.drawable.ic_ace_save),
    Instagram(R.drawable.ic_ace_instagram),
    Bluesky(R.drawable.ic_ace_bluesky),
    Cake(R.drawable.ic_ace_cake),
    Logo(R.drawable.ic_ace_logo),
    Chevron(R.drawable.ic_ace_chevron),
}

/**
 * Draws an Ace ID glyph.
 *
 * Icons are decorative by default (the surrounding control carries the label); pass
 * [contentDescription] only when the glyph is the sole meaning of the element.
 */
@Composable
fun AceIcon(
    symbol: AceSymbols,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    tint: Color = AceTheme.palette.ink,
    filled: Boolean = true,
    contentDescription: String? = null,
) {
    val resolved = if (filled) symbol.icon else symbol.icon
    Icon(
        painter = painterResource(resolved),
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier.size(size),
    )
}
