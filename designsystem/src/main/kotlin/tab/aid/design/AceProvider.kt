package tab.aid.design

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The identity providers Ace ID federates with, and their own brand marks.
 *
 * These are not Ace ID glyphs. The marks are the providers' logos, copied path for path
 * from the product's sign-in page (`public/login.html`), in the provider's own colours —
 * GitHub in the theme ink (its mark is monochrome), Microsoft's four squares and
 * Discord's blurple as themselves. A tinted glyph would not be the provider's logo, and
 * the generic globe that used to sit on all three said nothing about which account a
 * tap would open.
 */
enum class AceProvider(val logo: Int) {
    GitHub(R.drawable.ic_provider_github),
    Microsoft(R.drawable.ic_provider_microsoft),
    Discord(R.drawable.ic_provider_discord),
}

/**
 * The provider's logo. Decorative — the button around it carries the label — and never
 * tinted: `Image`, not `Icon`, because a `ColorFilter` would flatten Microsoft's four
 * squares and Discord's blurple into one colour.
 */
@Composable
fun AceProviderLogo(
    provider: AceProvider,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
) {
    Image(
        painter = painterResource(provider.logo),
        contentDescription = null,
        modifier = modifier.size(size),
    )
}
