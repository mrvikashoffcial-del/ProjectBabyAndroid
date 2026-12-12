package com.projectbaby.ai.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle

object BraveCustomTabRouter {
    private const val BRAVE_PACKAGE = "com.brave.browser"
    private const val EXTRA_CUSTOM_TABS_SESSION = "android.support.customtabs.extra.SESSION"
    private const val EXTRA_CUSTOM_TABS_TOOLBAR_COLOR = "android.support.customtabs.extra.TOOLBAR_COLOR"
    private const val EXTRA_CUSTOM_TABS_SHOW_TITLE = "android.support.customtabs.extra.TITLE_VISIBILITY"

    fun openUrl(context: Context, rawUrl: String): Boolean {
        val url = if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) {
            rawUrl
        } else {
            "https://$rawUrl"
        }
        val uri = Uri.parse(url)

        val customTabIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            val extras = Bundle().apply {
                putBinder(EXTRA_CUSTOM_TABS_SESSION, null)
            }
            putExtras(extras)
            putExtra(EXTRA_CUSTOM_TABS_TOOLBAR_COLOR, 0xFF020612.toInt())
            putExtra(EXTRA_CUSTOM_TABS_SHOW_TITLE, 1)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        // Prefer Brave Browser first for ad-free lightweight browsing
        val braveIntent = Intent(customTabIntent).setPackage(BRAVE_PACKAGE)
        val openedInBrave = runCatching {
            context.startActivity(braveIntent)
            true
        }.getOrDefault(false)

        if (openedInBrave) return true

        // Fallback to default system browser
        return runCatching {
            context.startActivity(customTabIntent)
            true
        }.getOrDefault(false)
    }

    fun searchWeb(context: Context, query: String): Boolean {
        val encoded = Uri.encode(query.trim())
        val searchUrl = "https://search.brave.com/search?q=$encoded"
        return openUrl(context, searchUrl)
    }
}
