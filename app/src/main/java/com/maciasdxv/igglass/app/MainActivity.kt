package com.maciasdxv.igglass.app

import android.content.Context
import android.content.SharedPreferences
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.compose.ui.res.painterResource
import com.maciasdxv.igglass.R
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Palette as PaletteIcon
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SwipeVertical
import androidx.compose.material.icons.rounded.TabletAndroid
import androidx.compose.material.icons.rounded.ToggleOn
import androidx.compose.material.icons.rounded.Toll
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.toShape
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.IntOffset
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Info
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import com.maciasdxv.igglass.Settings
import kotlin.concurrent.thread
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {

    private lateinit var store: SettingsStore
    private lateinit var nav: NavState
    private var lastSyncedUpdatedAt = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        store = SettingsStore.open(this)
        // La vista previa usa GlassParams de este proceso: arrancar con lo guardado.
        Settings.apply(store.prefs)
        lastSyncedUpdatedAt = store.prefs.getLong(Settings.KEY_UPDATED_AT, 0L)
        PreviewPosts.load(this)
        nav = NavState().apply {
            hookSyncAt = store.lastHookSyncAt
            hookIgVersion = store.lastHookIgVersion
        }
        setContent {
            var appearance by remember { mutableStateOf(Appearance.load(store.prefs)) }
            // Fuera del tema: cambiar de Miuix a Material reconstruye todo lo de
            // dentro, y la navegación se perdería (volvería a la portada).
            AppTheme(appearance) {
                StatusBarIcons()
                App(store, appearance, nav) {
                    appearance = it
                    it.save(store.prefs)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (!::store.isInitialized || !::nav.isInitialized) return
        val currentTs = store.prefs.getLong(Settings.KEY_UPDATED_AT, 0L)
        if (currentTs != lastSyncedUpdatedAt) {
            lastSyncedUpdatedAt = currentTs
            Settings.apply(store.prefs)
            nav.generation++
        }
        nav.hookSyncAt = store.lastHookSyncAt
        nav.hookIgVersion = store.lastHookIgVersion
    }
}

/** Íconos de la barra de estado según el tema de la app (que puede no seguir al sistema). */
@Composable
private fun StatusBarIcons() {
    val view = LocalView.current
    val dark = LocalDarkTheme.current
    SideEffect {
        val window = (view.context as? ComponentActivity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
}

/**
 * Dónde guarda la app. Con el módulo activo en LSPosed/Vector,
 * MODE_WORLD_READABLE funciona (lo intercepta el framework). Sin root (LSPatch),
 * se guarda en MODE_PRIVATE y se sincroniza mediante [com.maciasdxv.igglass.SettingsProvider].
 */
internal class SettingsStore(val prefs: SharedPreferences, val moduleActive: Boolean) {
    val lastHookSyncAt: Long
        get() = prefs.getLong(Settings.KEY_LAST_HOOK_SYNC_AT, 0L)

    val lastHookIgVersion: String?
        get() = prefs.getString(Settings.KEY_LAST_HOOK_IG_VERSION, null)

    companion object {
        fun open(context: Context): SettingsStore {
            val (prefs, worldReadable) = com.maciasdxv.igglass.SettingsProvider.openCompanionPrefs(context)
            return SettingsStore(prefs, worldReadable)
        }
    }
}

private sealed interface Screen {
    data object Home : Screen
    data object Customize : Screen
    data object About : Screen
    data class Section(val section: Settings.Section) : Screen
}

private val Settings.Section.description: String
    get() = when (this) {
        Settings.Section.FEATURES -> "Turn each effect on or off"
        Settings.Section.CAPSULE -> "Size, blur, tint and lens of the glass"
        Settings.Section.PILL -> "The selection pill and how it moves"
        Settings.Section.TOUCH -> "Press, glow and stretch"
        Settings.Section.SCROLL -> "Shrinking while you scroll"
        Settings.Section.TABLET -> "The side rail on tablets"
        Settings.Section.MENUS -> "Peek cards, context menus and glass modals"
    }

private val Settings.Section.icon: ImageVector
    get() = when (this) {
        Settings.Section.FEATURES -> Icons.Rounded.ToggleOn
        Settings.Section.CAPSULE -> Icons.Rounded.BlurOn
        Settings.Section.PILL -> Icons.Rounded.Toll
        Settings.Section.TOUCH -> Icons.Rounded.TouchApp
        Settings.Section.SCROLL -> Icons.Rounded.SwipeVertical
        Settings.Section.TABLET -> Icons.Rounded.TabletAndroid
        Settings.Section.MENUS -> Icons.Rounded.Layers
    }
/** Secciones cuyos ajustes se ven en la barra de muestra. */
private val Settings.Section.hasPreview: Boolean
    get() = this == Settings.Section.CAPSULE || this == Settings.Section.PILL ||
        this == Settings.Section.TOUCH || this == Settings.Section.SCROLL ||
        this == Settings.Section.MENUS

/** Estado de navegación de la app; vive fuera del tema (ver MainActivity). */
private class NavState {
    var screen by mutableStateOf<Screen>(Screen.Home)
    // Sube al restablecer todo o sincronizar desde Instagram, para que cada control vuelva a leer su valor.
    var generation by mutableIntStateOf(0)
    // Tema de Instagram en la vista previa; se mantiene al cambiar de sección.
    var lightPreview by mutableStateOf(false)
    // Última sincronización recibida desde Instagram vía SettingsProvider (modo sin root).
    var hookSyncAt by androidx.compose.runtime.mutableLongStateOf(0L)
    var hookIgVersion by mutableStateOf<String?>(null)
}

@Composable
private fun App(store: SettingsStore, appearance: Appearance, nav: NavState, onAppearance: (Appearance) -> Unit) {
    var screen by nav::screen
    var generation by nav::generation
    var lightPreview by nav::lightPreview

    if (screen != Screen.Home) BackHandler { screen = Screen.Home }
    // Entrar a una sección desliza desde la derecha; volver, al revés. En
    // Material 3 con el resorte expressive del tema.
    val material = LocalUiStyle.current == UiStyle.MATERIAL
    val slide: FiniteAnimationSpec<IntOffset> =
        if (material) MaterialTheme.motionScheme.defaultSpatialSpec() else tween(280)
    val fade: FiniteAnimationSpec<Float> =
        if (material) MaterialTheme.motionScheme.defaultEffectsSpec() else tween(200)
    AnimatedContent(
        targetState = screen,
        transitionSpec = {
            val dir = if (targetState != Screen.Home) 1 else -1
            (slideInHorizontally(slide) { w -> dir * w / 4 } + fadeIn(fade)) togetherWith
                (slideOutHorizontally(slide) { w -> -dir * w / 4 } + fadeOut(fade))
        },
        label = "screen",
    ) { target ->
        when (val s = target) {
            Screen.Home -> HomeScreen(
                store,
                hookSyncAt = nav.hookSyncAt,
                hookIgVersion = nav.hookIgVersion,
                onOpen = { screen = it },
                onResetAll = { generation++ },
            )
            Screen.Customize -> CustomizeScreen(appearance, onAppearance, onBack = { screen = Screen.Home })
            Screen.About -> AboutScreen(onBack = { screen = Screen.Home })
            is Screen.Section -> SectionScreen(
                store, s.section, generation,
                lightPreview = lightPreview,
                onLightChange = { lightPreview = it },
                onBack = { screen = Screen.Home },
            )
        }
    }
}

@Composable
private fun HomeScreen(
    store: SettingsStore,
    hookSyncAt: Long,
    hookIgVersion: String?,
    onOpen: (Screen) -> Unit,
    onResetAll: () -> Unit,
) {
    val context = LocalContext.current
    var confirmReset by remember { mutableStateOf(false) }
    AppScaffold(
        title = "InstaGlass",
        subtitle = "Liquid glass for Instagram",
        brand = painterResource(R.drawable.instaglass_logo),
        fab = { RestartFab() },
    ) {
        item(key = "status") { StatusCard(store.moduleActive, hookSyncAt, hookIgVersion) }
        group("Glass", key = "sections") {
            Settings.Section.entries.forEach { s ->
                row {
                    ArrowRow(s.title, s.description, icon = s.icon, iconShape = MaterialShapes.Cookie6Sided.toShape()) {
                        onOpen(Screen.Section(s))
                    }
                }
            }
        }
        group("App", key = "app") {
            row {
                ArrowRow("Customize", "Style, theme, colors and palette", icon = Icons.Rounded.PaletteIcon, iconShape = MaterialShapes.Cookie6Sided.toShape()) {
                    onOpen(Screen.Customize)
                }
            }
            row {
                // Pide confirmación: tocarlo por accidente borraría todos los ajustes.
                ArrowRow("Reset glass settings", "Back to the factory values", icon = Icons.Rounded.RestartAlt, iconShape = MaterialShapes.Cookie6Sided.toShape()) {
                    confirmReset = true
                }
            }
            row {
                ArrowRow("About", "InstaGlass, the developer and credits", icon = Icons.Rounded.Info, iconShape = MaterialShapes.Cookie6Sided.toShape()) {
                    onOpen(Screen.About)
                }
            }
        }
    }
    AppDialog(
        show = confirmReset,
        title = "Reset glass settings?",
        message = "Every capsule, pill, touch and scrolling value goes back to its factory default. " +
            "Your Customize choices are kept.",
        confirmText = "Reset",
        dismissText = "Cancel",
        destructive = true,
        onConfirm = {
            confirmReset = false
            val editor = store.prefs.edit()
            Settings.all.forEach { editor.remove(it.key) }
            editor.putLong(Settings.KEY_UPDATED_AT, System.currentTimeMillis())
            editor.apply()
            Settings.resetFields()
            onResetAll()
            Toast.makeText(context, "Defaults restored", Toast.LENGTH_SHORT).show()
        },
        onDismiss = { confirmReset = false },
        header = { Icon(Icons.Rounded.RestartAlt) },
    )
}

@Composable
private fun CustomizeScreen(appearance: Appearance, onChange: (Appearance) -> Unit, onBack: () -> Unit) {
    AppScaffold(title = "Customize", subtitle = "Make this app yours", onBack = onBack) {
        group("Interface", key = "style") {
            row {
                DropdownRow(
                    "Style", "How this app looks",
                    items = UiStyle.entries.map { it.title },
                    selected = appearance.style.ordinal,
                ) { onChange(appearance.copy(style = UiStyle.entries[it])) }
            }
            row {
                DropdownRow(
                    "Theme", null,
                    items = ColorMode.entries.map { it.title },
                    selected = appearance.colorMode.ordinal,
                ) { onChange(appearance.copy(colorMode = ColorMode.entries[it])) }
            }
        }
        val picked = appearance.keyColor != 0
        group("Color", key = "color") {
            row {
                SwitchRow(
                    "Wallpaper colors",
                    if (picked) "Off while a key color is picked (tap A to go back to automatic)."
                    else "Material You (Monet): the system picks the colors from your wallpaper.",
                    checked = appearance.monet && !picked,
                    enabled = !picked,
                ) { onChange(appearance.copy(monet = it)) }
            }
            row {
                Column {
                    BodyText(
                        "Key color",
                        color = Palette.summary,
                        modifier = Modifier.padding(start = 16.dp, top = 12.dp),
                    )
                    ColorSwatches(appearance.keyColor) { onChange(appearance.copy(keyColor = it)) }
                }
            }
            row {
                DropdownRow(
                    "Palette style",
                    if (picked) "How the colors are derived from the key color" else "Pick a key color to use it",
                    items = PaletteStyle.entries.map { it.title },
                    selected = appearance.palette.ordinal,
                    enabled = picked,
                ) { onChange(appearance.copy(palette = PaletteStyle.entries[it])) }
            }
        }
        group(null, key = "note") {
            row {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Info, tint = Palette.summary)
                    Spacer(Modifier.width(12.dp))
                    BodyText(
                        "These options only change this app. The glass in Instagram follows Instagram's own theme.",
                        color = Palette.summary,
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionScreen(
    store: SettingsStore,
    section: Settings.Section,
    generation: Int,
    lightPreview: Boolean,
    onLightChange: (Boolean) -> Unit,
    onBack: () -> Unit,
) {
    val settings = remember(section) { Settings.all.filter { it.section == section } }
    AppScaffold(
        title = section.title,
        subtitle = section.description,
        onBack = onBack,
        fab = { RestartFab() },
        header = if (section.hasPreview) {
            {
                if (section == Settings.Section.MENUS) {
                    var menuMode by remember { mutableStateOf(PreviewMenuView.Mode.POST) }
                    Column(Modifier.padding(bottom = 8.dp)) {
                        MenuPreview(
                            mode = menuMode,
                            light = lightPreview,
                            modifier = Modifier.padding(horizontal = 16.dp).height(216.dp),
                        )
                        MenuPreviewControls(lightPreview, onLightChange, menuMode) { menuMode = it }
                    }
                } else {
                    // Fija arriba: se ve el cambio mientras mueves los controles de abajo.
                    Column(Modifier.padding(bottom = 8.dp)) {
                        Preview(
                            demoCompact = section == Settings.Section.SCROLL,
                            light = lightPreview,
                            modifier = Modifier.padding(horizontal = 16.dp).height(200.dp),
                        )
                        PreviewControls(lightPreview, onLightChange)
                    }
                }
            }
        } else {
            null
        },
    ) {
        group(null, key = "$section-$generation") {
            settings.forEach { setting ->
                row {
                    when (setting) {
                        is Settings.Bool -> BoolSetting(store.prefs, setting)
                        is Settings.Number -> NumberSetting(store.prefs, setting)
                    }
                }
            }
        }
    }
}

/** La barra flotante de muestra, con las piezas reales del módulo, con ancho de teléfono. */
@Composable
private fun Preview(demoCompact: Boolean, light: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    // Dar me gusta a un post invita a seguir a su autor en Instagram.
    var askFollow by remember { mutableStateOf(false) }
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        AndroidView(
            factory = { PreviewBarView(it) },
            update = {
                it.demoCompact = demoCompact
                if (it.light != light) it.light = light
                it.onLike = { askFollow = true }
            },
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .fillMaxHeight()
                .clip(RoundedCornerShape(24.dp)),
        )
    }
    AppDialog(
        show = askFollow,
        title = "Liked it? Follow @${PreviewPosts.CREATOR}",
        message = "These photos are theirs. Open their profile in Instagram to see more.",
        confirmText = "Open profile",
        dismissText = "Not now",
        onConfirm = {
            askFollow = false
            openInstagramProfile(context, PreviewPosts.CREATOR)
        },
        onDismiss = { askFollow = false },
        header = PreviewPosts.avatar?.let { avatar ->
            {
                Image(
                    avatar.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(80.dp).clip(CircleShape),
                )
            }
        },
    )
}

/** Abre un perfil en la app de Instagram (o en el navegador si no está). */
private fun openInstagramProfile(context: Context, username: String) {
    val uri = Uri.parse("https://www.instagram.com/_u/$username")
    val app = Intent(Intent.ACTION_VIEW, uri).setPackage("com.instagram.android")
    runCatching { context.startActivity(app) }
        .onFailure { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) } }
}

@Composable
private fun RestartFab() {
    val context = LocalContext.current
    Fab("Restart Instagram", Icons.Rounded.RestartAlt) { restartInstagram(context) }
}

@Composable
private fun BoolSetting(prefs: SharedPreferences, setting: Settings.Bool) {
    var checked by remember { mutableStateOf(prefs.getBoolean(setting.key, setting.default)) }
    SwitchRow(setting.title, summary(setting), checked) {
        checked = it
        setting.field.set(it)
        Settings.touch()
        prefs.edit()
            .putBoolean(setting.key, it)
            .putLong(Settings.KEY_UPDATED_AT, System.currentTimeMillis())
            .apply()
    }
}

@Composable
private fun NumberSetting(prefs: SharedPreferences, setting: Settings.Number) {
    var value by remember { mutableFloatStateOf(prefs.getFloat(setting.key, setting.default)) }
    fun live(v: Float) {
        value = v
        // En vivo en la vista previa; se guarda al soltar.
        setting.field.set(v)
        Settings.touch()
    }
    SliderRow(
        title = setting.title,
        summary = summary(setting),
        value = value,
        range = setting.min..setting.max,
        valueText = format(value, setting.unit),
        canReset = value != setting.default,
        onChange = ::live,
        onFinished = {
            prefs.edit()
                .putFloat(setting.key, value)
                .putLong(Settings.KEY_UPDATED_AT, System.currentTimeMillis())
                .apply()
        },
        onReset = {
            live(setting.default)
            prefs.edit()
                .remove(setting.key)
                .putLong(Settings.KEY_UPDATED_AT, System.currentTimeMillis())
                .apply()
        },
    )
}

private fun summary(setting: Settings.Setting): String? = Settings.formatSummary(setting)

private fun format(value: Float, unit: String): String = Settings.formatValue(value, unit)

/**
 * Cierra Instagram con root para aplicar los cambios que requieren reinicio.
 * En teléfonos sin root (LSPatch), abre Info de la app de Instagram para
 * pulsar "Forzar detención" con un toque.
 */
private fun restartInstagram(context: Context) {
    thread {
        val ok = try {
            Runtime.getRuntime().exec(arrayOf("su", "-c", "am force-stop com.instagram.android")).waitFor() == 0
        } catch (_: Throwable) {
            false
        }
        android.os.Handler(context.mainLooper).post {
            if (ok) {
                Toast.makeText(context, "Instagram closed. Open it again to apply.", Toast.LENGTH_SHORT).show()
            } else {
                val installed = runCatching {
                    context.packageManager.getPackageInfo("com.instagram.android", 0)
                    true
                }.getOrDefault(false)
                if (!installed) {
                    Toast.makeText(context, "Instagram is not installed.", Toast.LENGTH_SHORT).show()
                } else {
                    val intent = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.parse("package:com.instagram.android")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    runCatching { context.startActivity(intent) }
                    Toast.makeText(
                        context,
                        "No root — tap Force stop in App Info, then reopen Instagram.",
                        Toast.LENGTH_LONG,
                    ).show()
                }
            }
        }
    }
}

/** Debajo de la barra de muestra: tema claro u oscuro de Instagram. */
@Composable
private fun PreviewControls(light: Boolean, onLightChange: (Boolean) -> Unit) {
    Box(Modifier.fillMaxWidth().padding(top = 12.dp), contentAlignment = Alignment.Center) {
        SegmentedRow(listOf("Dark", "Light"), if (light) 1 else 0, { onLightChange(it == 1) })
    }
}

@Composable
private fun MenuPreview(mode: PreviewMenuView.Mode, light: Boolean, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        AndroidView(
            factory = { PreviewMenuView(it) },
            update = {
                if (it.mode != mode) it.mode = mode
                if (it.light != light) it.light = light
            },
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .fillMaxHeight()
                .clip(RoundedCornerShape(24.dp)),
        )
    }
}

@Composable
private fun MenuPreviewControls(
    light: Boolean,
    onLightChange: (Boolean) -> Unit,
    mode: PreviewMenuView.Mode,
    onModeChange: (PreviewMenuView.Mode) -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().padding(top = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SegmentedRow(
            PreviewMenuView.Mode.entries.map { it.label },
            mode.ordinal,
            { onModeChange(PreviewMenuView.Mode.entries[it]) },
        )
        SegmentedRow(listOf("Dark", "Light"), if (light) 1 else 0, { onLightChange(it == 1) })
    }
}
