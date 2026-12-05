package io.github.aahh.mediamanager2.tv.ui.browse

// razor: exists only for on-device A/B measurement (`adb shell setprop debug.mm2.exp noA,noC`, then restart the app) and
// is removed, with every `else` branch it guards, before the pull request.
internal object SpeedExperiments {
    private val off: List<String> = runCatching {
        Class.forName("android.os.SystemProperties").getMethod("get", String::class.java, String::class.java)
            .invoke(null, "debug.mm2.exp", "") as String
    }.getOrDefault("").split(',').map { it.trim() }.filter { it.isNotBlank() }

    val fixA: Boolean = "noA" !in off
    val fixC: Boolean = "noC" !in off
    val fixD1: Boolean = "noD1" !in off
    val fixD2: Boolean = "noD2" !in off
}
