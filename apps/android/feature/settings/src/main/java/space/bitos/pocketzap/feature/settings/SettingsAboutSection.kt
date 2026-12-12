package space.bitos.pocketzap.feature.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import space.bitos.pocketzap.core.ai.BuildConfig
import space.bitos.pocketzap.core.ui.PzBrandMark
import space.bitos.pocketzap.core.ui.PzCard
import space.bitos.pocketzap.core.ui.PzColors
import space.bitos.pocketzap.core.ui.PzDivider
import space.bitos.pocketzap.core.ui.pzString

internal object PocketZapAboutInfo {
    const val HOMEPAGE_URL = "https://bitos.space"
    const val REPOSITORY_URL = "https://github.com/bitoslabs/pocket"
    const val PRIVACY_URL = "https://pocket.bitos.space/privacy.html"
    const val DOWNLOADS_URL = "https://pocket.bitos.space/download.html"
    const val NJUMP_BASE = "https://njump.me/"
    const val OWNER_NPUB = "npub12l8q8wph9ygk0hv00pf8g558pvftr0hav2r8npfq66nm04sswnwsylp57e"
    const val CONTRIBUTOR_NPUB = "npub1ujh9lp7vw38yatm0vsxy7xuwxl3j98qvnyatyyg9xszufpyxn2fskqagph"

    fun shortNpub(npub: String): String =
        if (npub.length > 20) "${npub.take(12)}…${npub.takeLast(8)}" else npub
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AboutSection(
    appVersion: String,
    clipboard: ClipboardManager,
    onMessage: (String) -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    val openUrl: (String) -> Unit = { url ->
        runCatching { uriHandler.openUri(url) }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Hero card
        PzCard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(15.dp))
                        .background(PzColors.accent.copy(alpha = 0.14f))
                        .border(1.dp, PzColors.borderSoft, RoundedCornerShape(15.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    PzBrandMark(
                        modifier = Modifier.size(38.dp, 32.dp),
                        accent = PzColors.accent,
                        outlineColor = PzColors.text,
                        wingColor = PzColors.surface2,
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "PocketZap",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = PzColors.text,
                    )
                    Text(
                        text = pzString("about.tagline"),
                        style = MaterialTheme.typography.bodySmall,
                        color = PzColors.text2,
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AboutPillBadge(text = "v$appVersion", highlighted = true)
                AboutPillBadge(text = "Non-custodial")
                AboutPillBadge(text = "Open source")
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AboutActionButton(
                    icon = Icons.Filled.Language,
                    text = "bitos.space",
                    primary = true,
                    onClick = { openUrl(PocketZapAboutInfo.HOMEPAGE_URL) },
                    modifier = Modifier.weight(1f),
                )
                AboutActionButton(
                    icon = Icons.Filled.Code,
                    text = "Source",
                    primary = false,
                    onClick = { openUrl(PocketZapAboutInfo.REPOSITORY_URL) },
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AboutActionButton(
                    icon = Icons.Filled.Lock,
                    text = "Privacy",
                    primary = false,
                    onClick = { openUrl(PocketZapAboutInfo.PRIVACY_URL) },
                    modifier = Modifier.weight(1f),
                )
                AboutActionButton(
                    icon = Icons.Filled.Language,
                    text = "Downloads",
                    primary = false,
                    onClick = { openUrl(PocketZapAboutInfo.DOWNLOADS_URL) },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // What's inside
        PzCard {
            Text(
                text = "What's inside",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = PzColors.text,
            )
            AboutFeatureRow(
                icon = Icons.Filled.Lock,
                title = "Private journal",
                subtitle = "Entries encrypted with NIP-04 and stored as notes-to-self.",
            )
            PzDivider()
            AboutFeatureRow(
                icon = Icons.Filled.Bolt,
                title = "Sats tracker",
                subtitle = "Zap receipts in and out, with budgets, reports and categories.",
            )
            PzDivider()
            AboutFeatureRow(
                icon = Icons.Filled.CloudOff,
                title = "Offline & yours",
                subtitle = "Local-first on this device, optional Nostr sync, export anytime.",
            )
        }

        // Core contributor
        PzCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Contributor",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = PzColors.text,
                )
                AboutPillBadge(text = "Core", highlighted = true)
            }

            AboutNostrKeyBox(
                icon = Icons.Filled.Person,
                label = "Nostr public key",
                npub = PocketZapAboutInfo.CONTRIBUTOR_NPUB,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AboutActionButton(
                    icon = Icons.Filled.ContentCopy,
                    text = "Copy npub",
                    primary = false,
                    onClick = {
                        clipboard.setText(AnnotatedString(PocketZapAboutInfo.CONTRIBUTOR_NPUB))
                        onMessage("Contributor npub copied")
                    },
                    modifier = Modifier.weight(1f),
                )
                AboutActionButton(
                    icon = Icons.AutoMirrored.Filled.OpenInNew,
                    text = "View on Nostr",
                    primary = false,
                    onClick = {
                        openUrl("${PocketZapAboutInfo.NJUMP_BASE}${PocketZapAboutInfo.CONTRIBUTOR_NPUB}")
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Direct Lightning tips are hidden in Play builds; external payment
        // calls to action conflict with the store billing policies.
        if (!BuildConfig.STORE_BUILD) {
            PzCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Donate",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = PzColors.text,
                    )
                    AboutPillBadge(text = "⚡ sats", highlighted = true)
                }

                Text(
                    text = "Support the maintainer with a Lightning zap. No middlemen.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PzColors.text2,
                )

                AboutNostrKeyBox(
                    icon = Icons.Filled.Bolt,
                    label = "Maintainer",
                    npub = PocketZapAboutInfo.OWNER_NPUB,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AboutActionButton(
                        icon = Icons.Filled.Bolt,
                        text = "Zap on Nostr",
                        primary = true,
                        onClick = {
                            openUrl("${PocketZapAboutInfo.NJUMP_BASE}${PocketZapAboutInfo.OWNER_NPUB}")
                        },
                        modifier = Modifier.weight(1f),
                    )
                    AboutActionButton(
                        icon = Icons.Filled.ContentCopy,
                        text = "Copy npub",
                        primary = false,
                        onClick = {
                            clipboard.setText(AnnotatedString(PocketZapAboutInfo.OWNER_NPUB))
                            onMessage("Owner npub copied")
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        Text(
            text = "By BitOS · v$appVersion · Powered by the open social economy.",
            style = MaterialTheme.typography.labelSmall,
            color = PzColors.muted,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun AboutActionButton(
    icon: ImageVector,
    text: String,
    primary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(14.dp)
    if (primary) {
        Button(
            onClick = onClick,
            modifier = modifier.height(44.dp),
            shape = shape,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = PzColors.accent,
                contentColor = Color.White,
            ),
        ) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            modifier = modifier.height(44.dp),
            shape = shape,
            border = BorderStroke(1.dp, PzColors.borderSoft),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = PzColors.surface2,
                contentColor = PzColors.text,
            ),
        ) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun AboutPillBadge(
    text: String,
    highlighted: Boolean = false,
) {
    val bg = if (highlighted) PzColors.accent.copy(alpha = 0.14f) else PzColors.surface2
    val fg = if (highlighted) PzColors.accent else PzColors.text2
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = fg,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
private fun AboutFeatureRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(PzColors.accent.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = PzColors.accent,
                modifier = Modifier.size(18.dp),
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = PzColors.text,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = PzColors.text2,
            )
        }
    }
}

@Composable
private fun AboutNostrKeyBox(
    icon: ImageVector,
    label: String,
    npub: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(PzColors.surface2)
            .border(1.dp, PzColors.borderSoft, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(PzColors.accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = PzColors.accent,
                modifier = Modifier.size(16.dp),
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = PzColors.muted,
            )
            Text(
                text = PocketZapAboutInfo.shortNpub(npub),
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Medium,
                color = PzColors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
