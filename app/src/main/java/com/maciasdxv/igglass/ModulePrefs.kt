package com.maciasdxv.igglass

import android.content.Context
import android.content.SharedPreferences
import android.os.Bundle
import de.robv.android.xposed.XSharedPreferences
import java.util.concurrent.Executors

/**
 * Los ajustes del módulo leídos desde el proceso de Instagram.
 *
 * Soporta tres vías en orden de disponibilidad/frescura para funcionar tanto
 * en LSPosed (root) como en LSPatch (sin root, local o embebido):
 *  1. Caché local dentro de Instagram ([Settings.LOCAL_IG_PREFS]), que el menú
 *     in-app actualiza al instante sin permisos especiales.
 *  2. [SettingsProvider] (ContentProvider exportado de la app compañera) para
 *     sincronización bidireccional sin `MODE_WORLD_READABLE`.
 *  3. [XSharedPreferences] clásico cuando está activo en LSPosed/Vector.
 */
internal object ModulePrefs {

    private val xsp by lazy { XSharedPreferences(BuildConfig.APPLICATION_ID, Settings.PREFS_NAME) }
    private val ioExecutor = Executors.newSingleThreadExecutor()

    @Volatile
    private var lastAppliedUpdatedAt = -1L

    @Volatile
    private var igVersionCached: String? = null

    fun load(context: Context? = null) {
        if (context == null) {
            loadFromXspOnly()
            return
        }
        val appCtx = context.applicationContext
        val localPrefs = localPrefs(appCtx)
        val localTs = localPrefs.getLong(Settings.KEY_UPDATED_AT, 0L)
        val providerBundle = fetchProviderBundle(appCtx)
        val providerTs = providerBundle?.getLong(Settings.KEY_UPDATED_AT, 0L) ?: -1L

        when {
            providerBundle != null && providerTs > localTs -> {
                Settings.applyBundle(providerBundle, localPrefs)
                lastAppliedUpdatedAt = providerTs
                GlassLog.i("ajustes cargados desde app compañera (ts=$providerTs)")
            }
            localTs > 0L -> {
                Settings.apply(localPrefs)
                lastAppliedUpdatedAt = localTs
                if (providerBundle != null && localTs > providerTs) {
                    pushLocalToProviderAsync(appCtx, localPrefs)
                }
                GlassLog.i("ajustes cargados desde caché local de Instagram (ts=$localTs)")
            }
            providerBundle != null -> {
                Settings.applyBundle(providerBundle, localPrefs)
                lastAppliedUpdatedAt = providerTs.coerceAtLeast(0L)
                GlassLog.i("ajustes iniciales sincronizados desde app compañera")
            }
            else -> loadFromXspOnly()
        }
    }

    fun reloadIfChanged(context: Context? = null): Boolean {
        if (context == null) {
            return reloadFromXspIfChanged()
        }
        val appCtx = context.applicationContext
        val localPrefs = localPrefs(appCtx)
        val localTs = localPrefs.getLong(Settings.KEY_UPDATED_AT, 0L)
        val providerBundle = fetchProviderBundle(appCtx)
        val providerTs = providerBundle?.getLong(Settings.KEY_UPDATED_AT, 0L) ?: -1L

        if (providerBundle != null && providerTs > maxOf(localTs, lastAppliedUpdatedAt)) {
            Settings.applyBundle(providerBundle, localPrefs)
            lastAppliedUpdatedAt = providerTs
            GlassLog.i("ajustes recargados desde app compañera (ts=$providerTs)")
            return true
        }
        if (localTs > lastAppliedUpdatedAt) {
            Settings.apply(localPrefs)
            lastAppliedUpdatedAt = localTs
            if (providerBundle != null && localTs > providerTs) {
                pushLocalToProviderAsync(appCtx, localPrefs)
            }
            GlassLog.i("ajustes recargados desde caché local (ts=$localTs)")
            return true
        }
        if (providerBundle == null && localTs == 0L) {
            return reloadFromXspIfChanged()
        }
        return false
    }

    /** Guarda un ajuste cambiado desde el menú in-app en Instagram y lo sincroniza en segundo plano. */
    fun saveFromInApp(context: Context, setting: Settings.Setting, value: Any) {
        val appCtx = context.applicationContext
        val now = System.currentTimeMillis()
        when (setting) {
            is Settings.Bool -> setting.field.set(value as Boolean)
            is Settings.Number -> setting.field.set((value as Float).coerceIn(setting.min, setting.max))
        }
        Settings.touch()
        lastAppliedUpdatedAt = now

        val editor = localPrefs(appCtx).edit().putLong(Settings.KEY_UPDATED_AT, now)
        when (setting) {
            is Settings.Bool -> editor.putBoolean(setting.key, setting.field.get())
            is Settings.Number -> editor.putFloat(setting.key, setting.field.get())
        }
        editor.apply()

        val extras = Bundle().apply {
            putLong(Settings.KEY_UPDATED_AT, now)
            igVersion(appCtx)?.let { putString(SettingsProvider.EXTRA_IG_VERSION, it) }
            when (setting) {
                is Settings.Bool -> putBoolean(SettingsProvider.EXTRA_VALUE_BOOL, setting.field.get())
                is Settings.Number -> putFloat(SettingsProvider.EXTRA_VALUE_FLOAT, setting.field.get())
            }
        }
        ioExecutor.execute {
            safe("sincronizar ajuste in-app") {
                appCtx.contentResolver.call(
                    SettingsProvider.CONTENT_URI,
                    SettingsProvider.METHOD_PUT_SETTING,
                    setting.key,
                    extras,
                )
            }
        }
    }

    /** Restablece todos los ajustes desde el menú in-app y sincroniza con la app compañera. */
    fun resetFromInApp(context: Context) {
        val appCtx = context.applicationContext
        val now = System.currentTimeMillis()
        Settings.resetFields()
        lastAppliedUpdatedAt = now

        val editor = localPrefs(appCtx).edit()
        Settings.all.forEach { editor.remove(it.key) }
        editor.putLong(Settings.KEY_UPDATED_AT, now)
        editor.apply()

        val extras = Bundle().apply {
            putLong(Settings.KEY_UPDATED_AT, now)
            igVersion(appCtx)?.let { putString(SettingsProvider.EXTRA_IG_VERSION, it) }
        }
        ioExecutor.execute {
            safe("sincronizar reset in-app") {
                appCtx.contentResolver.call(
                    SettingsProvider.CONTENT_URI,
                    SettingsProvider.METHOD_RESET_ALL,
                    null,
                    extras,
                )
            }
        }
    }

    private fun localPrefs(context: Context): SharedPreferences =
        context.getSharedPreferences(Settings.LOCAL_IG_PREFS, Context.MODE_PRIVATE)

    private fun fetchProviderBundle(context: Context): Bundle? = try {
        val extras = Bundle().apply {
            igVersion(context)?.let { putString(SettingsProvider.EXTRA_IG_VERSION, it) }
        }
        context.contentResolver.call(
            SettingsProvider.CONTENT_URI,
            SettingsProvider.METHOD_GET_ALL,
            null,
            extras,
        )
    } catch (_: Throwable) {
        null
    }

    private fun pushLocalToProviderAsync(context: Context, localPrefs: SharedPreferences) {
        val bundle = Settings.toBundle(localPrefs).apply {
            igVersion(context)?.let { putString(SettingsProvider.EXTRA_IG_VERSION, it) }
        }
        ioExecutor.execute {
            safe("subir caché local a app compañera") {
                context.contentResolver.call(
                    SettingsProvider.CONTENT_URI,
                    SettingsProvider.METHOD_SYNC_FROM_IG,
                    null,
                    bundle,
                )
            }
        }
    }

    private fun loadFromXspOnly() {
        val p = xsp
        if (!p.file.canRead()) {
            GlassLog.w("ajustes no legibles (${p.file}); uso los de fábrica o caché local")
            return
        }
        Settings.apply(p)
        GlassLog.i("ajustes cargados por XSharedPreferences (${p.all.size} guardados)")
    }

    private fun reloadFromXspIfChanged(): Boolean {
        val p = xsp
        if (!p.hasFileChanged()) return false
        p.reload()
        Settings.apply(p)
        GlassLog.i("ajustes recargados por XSharedPreferences (${p.all.size} guardados)")
        return true
    }

    private fun igVersion(context: Context): String? {
        igVersionCached?.let { return it }
        val v = try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
                ?.split('.')?.take(3)?.joinToString(".")
        } catch (_: Throwable) {
            null
        }
        if (v != null) igVersionCached = v
        return v
    }
}
