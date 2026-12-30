package dev.goodwy.core.controller.util

import android.content.Context

object PreferenceManagerProvider {
    @Volatile private var instance: PreferenceManager? = null

    fun get(context: Context): PreferenceManager =
        instance ?: synchronized(this) {
            instance ?: PreferenceManager(context.applicationContext).also { instance = it }
        }
}