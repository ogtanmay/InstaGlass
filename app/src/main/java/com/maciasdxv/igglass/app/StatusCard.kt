package com.maciasdxv.igglass.app

import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Info
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maciasdxv.igglass.BuildConfig
import androidx.compose.material3.Text as M3Text
import top.yukonga.miuix.kmp.basic.Text as MiuixText

private const val IG_PACKAGE = "com.instagram.android"

/**
 * La tarjeta de estado:
 *  - Activa (root LSPosed/Vector): verde "Working", abre Instagram al tocar.
 *  - Activa sin root (LSPatch sincronizado): verde "Working (Non-Root)", abre Instagram al tocar.
 *  - Lista para LSPatch (sin root aún sin ping): tarjeta informativa con guía de instalación sin root.
 */
@Composable
internal fun StatusCard(
    active: Boolean,
    hookSyncAt: Long = 0L,
    hookIgVersion: String? = null,
) {
    val context = LocalContext.current
    val igVersion = remember { instagramVersion(context) } ?: hookIgVersion
    val version = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
    val openInstagram: () -> Unit = {
        context.packageManager.getLaunchIntentForPackage(IG_PACKAGE)?.let(context::startActivity)
    }
    var showGuide by remember { mutableStateOf(false) }

    val miuix = LocalUiStyle.current == UiStyle.MIUIX
    val shape = RoundedCornerShape(if (miuix) 16.dp else 24.dp)
    val card = Modifier
        .padding(horizontal = if (miuix) 12.dp else 16.dp)
        .padding(bottom = 12.dp)
        .fillMaxWidth()
        .clip(shape)

    val clickInstagram = Modifier.clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null,
        onClick = openInstagram,
    )

    when {
        active -> WorkingCard(
            modifier = card.then(clickInstagram),
            title = "Working",
            subtitle = "Version: $version",
            igVersion = igVersion,
        )
        hookSyncAt > 0L -> WorkingCard(
            modifier = card.then(clickInstagram),
            title = "Working (Non-Root)",
            subtitle = "LSPatch sync active · $version",
            igVersion = igVersion,
        )
        else -> NonRootReadyCard(
            modifier = card.clickable { showGuide = true },
            igVersion = igVersion,
        )
    }

    AppDialog(
        show = showGuide,
        title = "Non-root setup (LSPatch)",
        message = "1. Patch Instagram in LSPatch (enable Inject loader dex) and install the patched APK.\n" +
            "2. In LSPatch > Apps > Instagram > Module Scope, select InstaGlass.\n" +
            "3. Open Instagram — visual changes sync automatically, and you can long-press the Explore tab anytime for the in-app liquid glass menu.",
        confirmText = if (igVersion != null) "Open Instagram" else "Got it",
        dismissText = "Close",
        onConfirm = {
            showGuide = false
            if (igVersion != null) openInstagram()
        },
        onDismiss = { showGuide = false },
        header = { Icon(Icons.Rounded.AutoAwesome) },
    )
}

@Composable
private fun WorkingCard(
    modifier: Modifier,
    title: String,
    subtitle: String,
    igVersion: String?,
) {
    val dark = LocalDarkTheme.current
    val dynamic = LocalDynamicColor.current
    val container = when {
        dynamic -> Palette.container
        dark -> Color(0xFF1A3825)
        else -> Color(0xFFDFFAE4)
    }
    Box(modifier.height(116.dp).background(container)) {
        // El check enorme, asomando por la esquina inferior derecha.
        Box(
            modifier = Modifier.fillMaxSize().offset(27.dp, 31.dp),
            contentAlignment = Alignment.BottomEnd,
        ) {
            Icon(
                Icons.Rounded.CheckCircle,
                tint = if (dynamic) Palette.primary.copy(alpha = 0.8f) else Color(0xFF36D167),
                modifier = Modifier.size(110.dp),
            )
        }
        if (igVersion != null) {
            Box(
                modifier = Modifier.fillMaxSize().padding(16.dp, 10.dp),
                contentAlignment = Alignment.BottomStart,
            ) {
                CardText("Instagram $igVersion", 16.sp, FontWeight.Medium)
            }
        }
        Box(
            modifier = Modifier.fillMaxSize().padding(16.dp, 14.dp),
            contentAlignment = Alignment.TopStart,
        ) {
            Column {
                CardText(title, 22.sp, FontWeight.SemiBold)
                Spacer(Modifier.height(1.dp))
                CardText(subtitle, 15.sp, FontWeight.Normal)
            }
        }
    }
}

@Composable
private fun NonRootReadyCard(modifier: Modifier, igVersion: String?) {
    Row(
        modifier.background(Palette.container).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Info)
        Spacer(Modifier.width(12.dp))
        Column {
            CardText("Non-Root Mode (LSPatch)", 18.sp, FontWeight.SemiBold)
            CardText(
                if (igVersion != null) {
                    "Patch Instagram with LSPatch and enable InstaGlass in its scope, or use LSPosed/Vector with root. Tap for setup steps."
                } else {
                    "Install Instagram (or patch it with LSPatch) and enable InstaGlass in its scope. Tap for setup steps."
                },
                14.sp,
                FontWeight.Normal,
            )
        }
    }
}

/** Texto de la tarjeta con el mismo tamaño en Miuix y en Material 3. */
@Composable
private fun CardText(text: String, size: TextUnit, weight: FontWeight) {
    val color = Palette.onSurface
    if (LocalUiStyle.current == UiStyle.MIUIX) {
        MiuixText(text, fontSize = size, fontWeight = weight, color = color)
    } else {
        M3Text(text, fontSize = size, fontWeight = weight, color = color)
    }
}

/** La versión de Instagram instalada (sin el sufijo de compilación), o null si no está. */
private fun instagramVersion(context: Context): String? = try {
    context.packageManager.getPackageInfo(IG_PACKAGE, 0).versionName
        ?.split('.')?.take(3)?.joinToString(".")
} catch (_: PackageManager.NameNotFoundException) {
    null
}
