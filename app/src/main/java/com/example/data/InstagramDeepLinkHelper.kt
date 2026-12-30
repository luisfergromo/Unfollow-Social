package com.example.data

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

object InstagramDeepLinkHelper {
    fun openProfile(context: Context, username: String) {
        val cleanUsername = username.trim().removePrefix("@")
        if (cleanUsername.isEmpty()) return

        val profileUri = Uri.parse("https://www.instagram.com/$cleanUsername/")
        val appIntent = Intent(Intent.ACTION_VIEW, profileUri).apply {
            setPackage("com.instagram.android")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(appIntent)
        } catch (_: ActivityNotFoundException) {
            val browserIntent = Intent(Intent.ACTION_VIEW, profileUri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(browserIntent) }
        }
    }
}
