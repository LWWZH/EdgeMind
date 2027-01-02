package com.lwwzh.edgemind.core

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatDelegate

/**
 * Snapshot of the application context wrapped with the platform per-app
 * locales (issue #7). On API 26-32 AppCompat localizes only activity
 * contexts, so non-Compose string lookups (repositories, engines, ViewModel
 * helpers) resolve through this snapshot instead. Only the primary locale
 * matters for resource resolution here (`LocaleListCompat.unwrap()` returns
 * `Object`, hence the rebuild).
 *
 * Threading: the lookup extensions below read only this volatile snapshot and
 * never call [AppCompatDelegate], so background threads (native engine /
 * repository dispatchers) cannot race main-thread activity recreation while a
 * locale change is being applied. [refreshLocalizedContext] is the one place
 * that reads the delegate; call it on the main thread (MainActivity does so
 * in onCreate/onResume).
 *
 * Known limitation: before the first activity exists (e.g. engine init from
 * `Application.onCreate`) there is no delegate for the platform store to read
 * from, the snapshot is empty, and lookups fall back to the receiver's
 * (system) locale. Cosmetic only; it self-corrects once MainActivity resumes.
 */
@Volatile
private var cachedLocalizedContext: Context? = null

fun Context.refreshLocalizedContext() {
    val appContext = applicationContext
    val locales = AppCompatDelegate.getApplicationLocales()
    val first = if (locales.isEmpty) null else locales[0]
    cachedLocalizedContext = if (first == null) {
        null
    } else {
        val config = Configuration(appContext.resources.configuration)
        config.setLocales(LocaleList(first))
        appContext.createConfigurationContext(config)
    }
}

val Context.localizedForAppLocales: Context
    get() = cachedLocalizedContext ?: this

fun Context.localizedString(@StringRes id: Int, vararg args: Any?): String =
    localizedForAppLocales.getString(id, *args)
