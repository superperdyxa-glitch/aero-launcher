package com.aerolaunch

import android.content.Context

/**
 * Доступ к локализованным строкам из не-UI классов (net/, launch/, runtime/, auth/).
 * Контекст инициализируется при старте приложения.
 */
object L10n {

    @Volatile
    private var context: Context? = null

    fun init(context: Context) {
        this.context = context.applicationContext
    }

    /** Строка ресурса с подстановкой аргументов. */
    fun t(resId: Int, vararg args: Any): String =
        context?.getString(resId, *args) ?: ""
}
