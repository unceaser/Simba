@file:OptIn(ExperimentalLayoutApi::class)

package com.pylypchuk.simba.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pylypchuk.simba.BuildConfig
import com.pylypchuk.simba.R
import com.pylypchuk.simba.ui.components.AnimatedCatBadge
import com.pylypchuk.simba.ui.components.CatChorus
import com.pylypchuk.simba.ui.components.CatVoice
import androidx.compose.runtime.remember
import androidx.compose.ui.res.colorResource
import com.pylypchuk.simba.ui.components.CatLogo
import com.pylypchuk.simba.ui.components.CatLook
import com.pylypchuk.simba.ui.components.CatLooks
import com.pylypchuk.simba.ui.theme.bannerBrush

@Composable
internal fun SettingsAbout() {
    AboutHero()
    SettingsCard(stringResource(R.string.settings_formats)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (format in listOf("EPUB", "FB2", "FB2.ZIP", "MOBI", "AZW", "PRC", "PDF", "DOCX", "ODT", "RTF", "TXT", "HTML", "CBZ")) {
                Text(
                    format,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }
        Text(
            stringResource(R.string.settings_formats_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
    Text(
        stringResource(R.string.settings_footer) + "\n" + stringResource(R.string.settings_fonts_license),
        style = MaterialTheme.typography.bodySmall,
        textAlign = TextAlign.Center,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun AboutHero() {
    val chorus = remember { CatChorus() }
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = Color.Transparent,
        contentColor = Color.White,
        shadowElevation = 4.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(Modifier.background(bannerBrush())) {
            CatLogo(Modifier.size(220.dp).align(Alignment.BottomEnd).offset(x = 70.dp, y = 60.dp), alpha = 0.10f)
            Column(
                Modifier.fillMaxWidth().padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Simba тут завжди у своєму рідному червоному кружечку, хоч би яку тему обрано
                AnimatedCatBadge(
                    104.dp, badge = listOf(colorResource(R.color.badge_cabernet), Color(0xFF7A111B)),
                    voice = CatVoice.KITTEN_MEOW, chorus = chorus, seed = 0, appearDelay = 80,
                )
                Text(
                    "Simba", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Black,
                    textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() },
                )
                Text(
                    stringResource(R.string.about_subtitle, BuildConfig.VERSION_NAME),
                    style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(20.dp))
                Text(
                    stringResource(R.string.developers),
                    style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() },
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DeveloperCat(
                        look = CatLooks.Ragdoll, name = "Y. Pylypchuk",
                        description = stringResource(R.string.cat_ragdoll_description),
                        say = stringResource(R.string.cat_meow), seed = 1, voice = CatVoice.MEOW, chorus = chorus,
                    )
                    DeveloperCat(
                        look = CatLooks.Black, name = "Derves",
                        description = stringResource(R.string.cat_black_description),
                        say = stringResource(R.string.cat_purr), seed = 2, voice = CatVoice.PURR, chorus = chorus,
                    )
                }
                Text(
                    stringResource(R.string.cat_tap_hint),
                    style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
        }
    }
}

@Composable
private fun DeveloperCat(look: CatLook, name: String, description: String, say: String, seed: Int, voice: CatVoice, chorus: CatChorus) {
    // Рівні колонки переходять на окремі рядки, коли збільшені підписи не вміщаються поруч.
    val nameSize = MaterialTheme.typography.titleSmall.fontSize
    val width = with(LocalDensity.current) { nameSize.toDp() * 7 + 24.dp }.coerceAtLeast(112.dp)
    Column(Modifier.width(width), horizontalAlignment = Alignment.CenterHorizontally) {
        AnimatedCatBadge(
            74.dp, look = look, description = description, say = say, seed = seed,
            voice = voice, chorus = chorus, appearDelay = 220L + seed * 140L,
        )
        Text(
            name, style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
            modifier = Modifier.background(Color.Black.copy(alpha = 0.16f), RoundedCornerShape(16.dp))
                .padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}
