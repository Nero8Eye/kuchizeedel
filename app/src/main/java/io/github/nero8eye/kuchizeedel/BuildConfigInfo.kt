package io.github.nero8eye.kuchizeedel

import android.content.Context

/** Reads the installed version from the package manager, so no generated BuildConfig is needed. */
object BuildConfigInfo {
    fun versionName(context: Context): String =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
            .getOrNull() ?: ""
}
