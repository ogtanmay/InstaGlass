package com.maciasdxv.igglass

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.SharedPreferences
import android.database.Cursor
import android.net.Uri
import android.os.Bundle

/**
 * Puente de ajustes sin root (compatible con LSPatch y LSPosed):
 * expone las preferencias de la app mediante [ContentProvider.call] para que
 * el proceso de Instagram pueda leerlas y actualizarlas sin necesitar
 * `MODE_WORLD_READABLE` ni permisos root.
 */
class SettingsProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val ctx = context ?: return null
        val (prefs, _) = openCompanionPrefs(ctx)
        return when (method) {
            METHOD_GET_ALL -> {
                recordHookPing(prefs, extras)
                Settings.toBundle(prefs).apply {
                    putBoolean(EXTRA_COMPANION_READY, true)
                }
            }
            METHOD_PUT_SETTING -> {
                val key = arg ?: return null
                val def = Settings.byKey[key] ?: return null
                val editor = prefs.edit()
                when (def) {
                    is Settings.Bool -> {
                        val value = extras?.getBoolean(EXTRA_VALUE_BOOL, def.default) ?: def.default
                        editor.putBoolean(key, value)
                    }
                    is Settings.Number -> {
                        val value = extras?.getFloat(EXTRA_VALUE_FLOAT, def.default) ?: def.default
                        editor.putFloat(key, value.coerceIn(def.min, def.max))
                    }
                }
                val ts = extras?.getLong(Settings.KEY_UPDATED_AT, System.currentTimeMillis())
                    ?: System.currentTimeMillis()
                editor.putLong(Settings.KEY_UPDATED_AT, ts)
                recordHookPing(editor, extras)
                editor.apply()
                Settings.apply(prefs)
                Bundle().apply {
                    putBoolean(EXTRA_OK, true)
                    putLong(Settings.KEY_UPDATED_AT, ts)
                }
            }
            METHOD_RESET_ALL -> {
                val ts = extras?.getLong(Settings.KEY_UPDATED_AT, System.currentTimeMillis())
                    ?: System.currentTimeMillis()
                val editor = prefs.edit()
                Settings.all.forEach { editor.remove(it.key) }
                editor.putLong(Settings.KEY_UPDATED_AT, ts)
                recordHookPing(editor, extras)
                editor.apply()
                Settings.resetFields()
                Bundle().apply {
                    putBoolean(EXTRA_OK, true)
                    putLong(Settings.KEY_UPDATED_AT, ts)
                }
            }
            METHOD_SYNC_FROM_IG -> {
                val incoming = extras ?: return null
                val incomingTs = incoming.getLong(Settings.KEY_UPDATED_AT, 0L)
                val currentTs = prefs.getLong(Settings.KEY_UPDATED_AT, 0L)
                val editor = prefs.edit()
                recordHookPing(editor, incoming)
                if (incomingTs > currentTs) {
                    for (s in Settings.all) {
                        when (s) {
                            is Settings.Bool -> if (incoming.containsKey(s.key)) {
                                editor.putBoolean(s.key, incoming.getBoolean(s.key, s.default))
                            }
                            is Settings.Number -> if (incoming.containsKey(s.key)) {
                                editor.putFloat(s.key, incoming.getFloat(s.key, s.default).coerceIn(s.min, s.max))
                            }
                        }
                    }
                    editor.putLong(Settings.KEY_UPDATED_AT, incomingTs)
                    editor.apply()
                    Settings.apply(prefs)
                } else {
                    editor.apply()
                }
                Bundle().apply {
                    putBoolean(EXTRA_OK, true)
                    putLong(Settings.KEY_UPDATED_AT, maxOf(incomingTs, currentTs))
                }
            }
            else -> null
        }
    }

    private fun recordHookPing(prefs: SharedPreferences, extras: Bundle?) {
        val editor = prefs.edit()
        recordHookPing(editor, extras)
        editor.apply()
    }

    private fun recordHookPing(editor: SharedPreferences.Editor, extras: Bundle?) {
        editor.putLong(Settings.KEY_LAST_HOOK_SYNC_AT, System.currentTimeMillis())
        val igVersion = extras?.getString(EXTRA_IG_VERSION)
        if (!igVersion.isNullOrBlank()) {
            editor.putString(Settings.KEY_LAST_HOOK_IG_VERSION, igVersion)
        }
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0

    companion object {
        const val METHOD_GET_ALL = "get_all"
        const val METHOD_PUT_SETTING = "put_setting"
        const val METHOD_RESET_ALL = "reset_all"
        const val METHOD_SYNC_FROM_IG = "sync_from_ig"

        const val EXTRA_OK = "ok"
        const val EXTRA_COMPANION_READY = "companion_ready"
        const val EXTRA_VALUE_BOOL = "value_bool"
        const val EXTRA_VALUE_FLOAT = "value_float"
        const val EXTRA_IG_VERSION = "ig_version"

        val CONTENT_URI: Uri
            get() = Uri.parse("content://${Settings.PROVIDER_AUTHORITY}")

        @Suppress("DEPRECATION")
        fun openCompanionPrefs(context: Context): Pair<SharedPreferences, Boolean> = try {
            context.getSharedPreferences(Settings.PREFS_NAME, Context.MODE_WORLD_READABLE) to true
        } catch (_: SecurityException) {
            context.getSharedPreferences(Settings.PREFS_NAME, Context.MODE_PRIVATE) to false
        }
    }
}
