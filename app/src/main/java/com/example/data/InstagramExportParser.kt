package com.example.data

import android.content.Context
import android.net.Uri
import com.example.model.InstagramAccount
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

data class ExportParseResult(
    val followingCount: Int,
    val followersCount: Int,
    val nonFollowers: List<InstagramAccount>
)

class InstagramExportParser {

    suspend fun parseUri(context: Context, uri: Uri): ExportParseResult = withContext(Dispatchers.IO) {
        val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: return@withContext ExportParseResult(0, 0, emptyList())

        val isZip = rawBytes.size >= 4 &&
            rawBytes[0] == 0x50.toByte() &&
            rawBytes[1] == 0x4B.toByte()

        val followingSet = linkedSetOf<String>()
        val followersSet = linkedSetOf<String>()

        if (isZip) {
            ZipInputStream(rawBytes.inputStream()).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val name = entry.name.lowercase()
                        val isFollowingFile = name.endsWith("following.json") ||
                            name.endsWith("following.html")
                        val isFollowersFile = (name.contains("followers_") && (name.endsWith(".json") || name.endsWith(".html"))) ||
                            name.endsWith("followers.json") ||
                            name.endsWith("followers.html")

                        if (isFollowingFile || isFollowersFile) {
                            val text = readZipEntryText(zis)
                            val extracted = if (name.endsWith(".json")) {
                                extractUsernamesFromJson(text)
                            } else {
                                extractUsernamesFromHtml(text)
                            }
                            if (isFollowingFile) {
                                followingSet.addAll(extracted)
                            } else {
                                followersSet.addAll(extracted)
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        } else {
            val text = rawBytes.toString(Charsets.UTF_8)
            val trimmed = text.trimStart()
            if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
                val obj = runCatching { JSONObject(trimmed) }.getOrNull()
                if (obj != null && (obj.has("following") || obj.has("followers"))) {
                    obj.optJSONArray("following")?.let { arr ->
                        for (i in 0 until arr.length()) {
                            arr.optString(i).trim().takeIf { it.isNotEmpty() }?.let { followingSet.add(it) }
                        }
                    }
                    obj.optJSONArray("followers")?.let { arr ->
                        for (i in 0 until arr.length()) {
                            arr.optString(i).trim().takeIf { it.isNotEmpty() }?.let { followersSet.add(it) }
                        }
                    }
                } else {
                    followingSet.addAll(extractUsernamesFromJson(trimmed))
                }
            } else {
                followingSet.addAll(extractUsernamesFromHtml(text))
            }
        }

        val normalizedFollowers = followersSet.map { it.lowercase() }.toSet()
        val nonFollowers = followingSet
            .filter { it.lowercase() !in normalizedFollowers }
            .sortedBy { it.lowercase() }
            .map { username ->
                InstagramAccount(
                    id = username.lowercase(),
                    username = username
                )
            }

        ExportParseResult(
            followingCount = followingSet.size,
            followersCount = followersSet.size,
            nonFollowers = nonFollowers
        )
    }

    private fun readZipEntryText(zis: ZipInputStream): String {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var read = zis.read(buffer)
        while (read != -1) {
            output.write(buffer, 0, read)
            read = zis.read(buffer)
        }
        return output.toString(Charsets.UTF_8.name())
    }

    private fun extractUsernamesFromJson(raw: String): Set<String> {
        val result = linkedSetOf<String>()
        val trimmed = raw.trim()
        if (trimmed.startsWith("[")) {
            runCatching { parseEntryArray(JSONArray(trimmed), result) }
        } else if (trimmed.startsWith("{")) {
            runCatching {
                val root = JSONObject(trimmed)
                val keys = root.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val arr = root.optJSONArray(key)
                    if (arr != null) {
                        parseEntryArray(arr, result)
                    }
                }
            }
        }
        return result
    }

    private fun parseEntryArray(array: JSONArray, out: MutableSet<String>) {
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val stringList = item.optJSONArray("string_list_data")
            var extracted: String? = null
            if (stringList != null && stringList.length() > 0) {
                val first = stringList.optJSONObject(0)
                extracted = first?.optString("value")?.takeIf { it.isNotBlank() }
                if (extracted.isNullOrBlank()) {
                    val href = first?.optString("href").orEmpty()
                    extracted = usernameFromInstagramUrl(href)
                }
            }
            if (extracted.isNullOrBlank()) {
                extracted = item.optString("title").takeIf { it.isNotBlank() }
            }
            extracted?.trim()?.removePrefix("@")?.takeIf { it.isNotBlank() }?.let { out.add(it) }
        }
    }

    private fun extractUsernamesFromHtml(html: String): Set<String> {
        val regex = Regex("""https?://(?:www\.)?instagram\.com/(?:_u/)?([A-Za-z0-9._]+)""")
        val ignored = setOf("accounts", "explore", "p", "reel", "stories", "direct")
        return regex.findAll(html)
            .map { it.groupValues[1] }
            .filter { it.lowercase() !in ignored }
            .toCollection(linkedSetOf())
    }

    private fun usernameFromInstagramUrl(url: String): String? {
        val match = Regex("""instagram\.com/(?:_u/)?([A-Za-z0-9._]+)""").find(url)
        return match?.groupValues?.getOrNull(1)
    }
}
