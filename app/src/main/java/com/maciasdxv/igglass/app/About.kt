package com.maciasdxv.igglass.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maciasdxv.igglass.BuildConfig
import com.maciasdxv.igglass.R
import kotlinx.coroutines.launch
import androidx.compose.material3.Text as M3Text
import top.yukonga.miuix.kmp.basic.Text as MiuixText

private const val DEVELOPER = "David Macias"
private const val GITHUB_USER = "maciasdav"

/** Taps al logo para el easter egg. */
private const val SECRET_TAPS = 7

@Composable
internal fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    AppScaffold(title = "About", subtitle = "Who made this and with what", onBack = onBack) {
        item(key = "hero") { Hero() }
        group("Developer", key = "dev") {
            row { DeveloperRow { openUrl(context, "https://github.com/$GITHUB_USER") } }
        }
        group("About", key = "about") {
            row {
                BodyText(
                    "InstaGlass turns Instagram's tab bar into a floating capsule of liquid glass: " +
                        "real blur over the feed, a lens that bends light at the edges, a pill that slides " +
                        "with spring physics and a side rail for tablets. Works on both rooted phones (LSPosed / Vector) " +
                        "and non-root phones (LSPatch, with companion sync and an in-app menu by long-pressing Explore). " +
                        "It's only visual: it never touches your account, your data or the network.\n\n" +
                        "Every line of it was written, built and debugged on a tablet. No PC involved.",
                    color = Palette.summary,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
        group("Built with", key = "credits") {
            row {
                ArrowRow("Miuix", "HyperOS-style components, by YuKongA", icon = Icons.Rounded.Extension,
                    iconShape = MaterialShapes.Cookie6Sided.toShape()) {
                    openUrl(context, "https://github.com/compose-miuix-ui/miuix")
                }
            }
            row {
                ArrowRow("KernelSU", "Where the look of this app comes from", icon = Icons.Rounded.Shield,
                    iconShape = MaterialShapes.Cookie6Sided.toShape()) {
                    openUrl(context, "https://github.com/tiann/KernelSU")
                }
            }
            row {
                ArrowRow("LSPosed / Vector", "Rooted framework for injecting the glass",
                    icon = Icons.Rounded.AutoAwesome, iconShape = MaterialShapes.Cookie6Sided.toShape()) {
                    openUrl(context, "https://github.com/JingMatrix/LSPosed")
                }
            }
            row {
                ArrowRow("LSPatch (Non-Root)", "Patch Instagram to run InstaGlass without root",
                    icon = Icons.Rounded.AutoAwesome, iconShape = MaterialShapes.Cookie6Sided.toShape()) {
                    openUrl(context, "https://github.com/JingMatrix/LSPatch")
                }
            }
            row {
                ArrowRow(
                    "Preview photos",
                    "By @${PreviewPosts.CREATOR}",
                    icon = Icons.Rounded.PhotoCamera,
                    iconShape = MaterialShapes.Cookie6Sided.toShape(),
                ) { openUrl(context, "https://www.instagram.com/${PreviewPosts.CREATOR}") }
            }
            row {
                ArrowRow("Kyant0/backdrop", "The glass shaders (Apache 2.0)", icon = Icons.Rounded.BlurOn,
                    iconShape = MaterialShapes.Cookie6Sided.toShape()) {
                    openUrl(context, "https://github.com/Kyant0/backdrop")
                }
            }
            row {
                ArrowRow("Source code", "github.com/$GITHUB_USER/InstaGlass", icon = Icons.Rounded.Code,
                    iconShape = MaterialShapes.Cookie6Sided.toShape()) {
                    openUrl(context, "https://github.com/$GITHUB_USER/InstaGlass")
                }
            }
        }
    }
}

/**
 * El logo grande, el nombre y la versión. Easter egg: tocar el logo
 * [SECRET_TAPS] veces lo hace girar con un resorte y revela un mensaje.
 */
@Composable
private fun Hero() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val spin = remember { Animatable(0f) }
    val pop = remember { Animatable(1f) }
    var taps by remember { mutableIntStateOf(0) }
    val miuix = LocalUiStyle.current == UiStyle.MIUIX
    Column(
        Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            painterResource(R.drawable.instaglass_logo),
            contentDescription = "InstaGlass",
            modifier = Modifier
                .size(112.dp)
                .graphicsLayer {
                    rotationZ = spin.value
                    scaleX = pop.value
                    scaleY = pop.value
                }
                .clip(RoundedCornerShape(30.dp))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                    taps++
                    scope.launch {
                        // Cada toque: un pequeño rebote.
                        pop.snapTo(0.9f)
                        pop.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium))
                    }
                    if (taps == SECRET_TAPS) {
                        taps = 0
                        scope.launch {
                            spin.animateTo(spin.value + 720f, spring(Spring.DampingRatioLowBouncy, Spring.StiffnessVeryLow))
                        }
                        Toast.makeText(
                            context,
                            "🫧 You found the glass. Built on a Xiaomi Pad, with zero PCs.",
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                },
        )
        Spacer(Modifier.height(16.dp))
        if (miuix) {
            MiuixText("InstaGlass", fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
            MiuixText(
                "Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                color = Palette.summary,
            )
        } else {
            M3Text("InstaGlass", fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
            M3Text("Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", color = Palette.summary)
        }
        Spacer(Modifier.height(6.dp))
        BodyText(
            "iOS 26 liquid glass, inside Instagram.",
            color = Palette.summary,
            modifier = Modifier.padding(horizontal = 32.dp),
        )
    }
}

/** Tu foto de GitHub, tu nombre y tu usuario. */
@Composable
private fun DeveloperRow(onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painterResource(R.drawable.dev_avatar),
            contentDescription = null,
            modifier = Modifier.size(56.dp).clip(CircleShape),
        )
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            TitleText(DEVELOPER)
            BodyText("@$GITHUB_USER on GitHub", color = Palette.summary)
        }
        Icon(Icons.AutoMirrored.Rounded.OpenInNew)
    }
}

private fun openUrl(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}
