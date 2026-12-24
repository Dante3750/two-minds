package io.github.dante3750.twominds.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.dante3750.twominds.ui.*

/** The privacy policy, right in the app (the same text is on the website, both built from data/privacy.md) */
@Composable
fun PrivacyScreen(rules: Boolean = false) {
    val p = pal; val ctx = LocalContext.current
    Page {
        TopBar(if (rules) "Community rules" else "Privacy policy")
        (if (rules) TERMS else PRIVACY).forEach { (k, t) ->
            when (k) {
                "date" -> Small(t)
                "h" -> Txt(t, Modifier.padding(top = 10.dp), size = 18.sp, weight = FontWeight.Bold, raw = true)
                "li" -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    androidx.compose.foundation.layout.Box(Modifier.padding(top = 9.dp).size(5.dp).clip(CircleShape).background(p.muted))
                    Txt(t, Modifier.weight(1f), size = 15.sp, raw = true, lineHeight = 22.sp)
                }
                else -> Txt(t, size = 15.sp, raw = true, lineHeight = 22.sp)
            }
        }
        Txt("Open on the web", Modifier.press(label = "Open on the web") { openUrl(ctx, if (rules) "https://dante3750.github.io/two-minds/terms/" else PRIVACY_URL) }.padding(vertical = 12.dp), size = 14.sp, weight = FontWeight.SemiBold, color = p.p2)
    }
}

/** the Community rules as plain text, for a sheet (used before you have a profile) */
@Composable
fun RulesText() {
    val p = pal
    TERMS.forEach { (k, t) ->
        when (k) {
            "date" -> Small(t)
            "h" -> Txt(t, Modifier.padding(top = 8.dp), size = 17.sp, weight = FontWeight.Bold, raw = true)
            "li" -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                androidx.compose.foundation.layout.Box(Modifier.padding(top = 9.dp).size(5.dp).clip(CircleShape).background(p.muted))
                Txt(t, Modifier.weight(1f), size = 14.sp, raw = true, lineHeight = 21.sp)
            }
            else -> Txt(t, size = 14.sp, raw = true, lineHeight = 21.sp)
        }
    }
}
