package com.ravi7mech.yify

import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration

/**
 * TV mode: the dedicated `tv` build, or any build running on an Android TV. On TV there are no
 * downloads, streams keep only a small window of the movie on disk, and caches are smaller.
 */
object DeviceProfile {
    fun isTv(context: Context): Boolean =
        BuildConfig.TV_BUILD ||
            context.getSystemService(UiModeManager::class.java)?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION
}
