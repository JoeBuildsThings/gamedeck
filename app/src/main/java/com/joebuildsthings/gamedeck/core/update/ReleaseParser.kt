package com.joebuildsthings.gamedeck.core.update

import org.json.JSONException
import org.json.JSONObject

data class ReleaseInfo(val tag: String, val pageUrl: String, val apkUrl: String?, val notes: String)

/** Reads the GitHub "latest release" payload. Anything unexpected gives null. */
object ReleaseParser {

    fun parse(json: String): ReleaseInfo? {
        return try {
            val root = JSONObject(json)
            if (root.optBoolean("draft", false) || root.optBoolean("prerelease", false)) return null
            if (!root.has("tag_name") || root.isNull("tag_name")) return null
            if (!root.has("html_url") || root.isNull("html_url")) return null
            val tag = root.optString("tag_name", "").trim()
            val pageUrl = root.optString("html_url", "").trim()
            if (tag.isEmpty() || pageUrl.isEmpty()) return null
            val notes = if (root.isNull("body")) "" else root.optString("body", "")
            var apkUrl: String? = null
            val assets = root.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    if (asset.optString("name", "").endsWith(".apk", ignoreCase = true)) {
                        val url = asset.optString("browser_download_url", "")
                        if (url.isNotEmpty()) {
                            apkUrl = url
                            break
                        }
                    }
                }
            }
            ReleaseInfo(tag, pageUrl, apkUrl, notes)
        } catch (e: JSONException) {
            null
        }
    }
}
