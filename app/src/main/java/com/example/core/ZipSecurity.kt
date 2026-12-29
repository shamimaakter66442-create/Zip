package com.example.core

import com.example.model.FileCategory
import java.util.Locale
import kotlin.math.log10
import kotlin.math.pow

object ZipSecurity {

  private val driveLetterRegex = Regex("^[a-zA-Z]:")

  /**
   * Sanitizes and validates a raw ZIP entry name against ZIP Slip path traversal.
   * Returns a normalized POSIX path without leading slash, or null if unsafe.
   */
  fun normalizeSafeEntryPath(rawName: String): String? {
    if (rawName.isBlank() || rawName.contains('\u0000')) return null

    val slashNormalized = rawName.replace('\\', '/').trim()
    if (slashNormalized.startsWith("/") || driveLetterRegex.containsMatchIn(slashNormalized)) {
      return null
    }

    val segments = slashNormalized.split('/').filter { it.isNotEmpty() && it != "." }
    if (segments.isEmpty()) return null
    if (segments.any { it == ".." }) return null

    // Skip macOS metadata clutter
    if (segments.first() == "__MACOSX") return null

    return segments.joinToString("/")
  }

  /**
   * Detects a single shared top-level wrapper folder (e.g., "MyApp-main/") so that
   * project config detection and GitHub Actions workflow placement work reliably.
   */
  fun detectCommonRootPrefix(filePaths: List<String>): String {
    if (filePaths.isEmpty()) return ""
    val firstSegments =
      filePaths.mapNotNull { path ->
        val slash = path.indexOf('/')
        if (slash > 0) path.substring(0, slash) else null
      }
    if (firstSegments.size != filePaths.size) return ""
    val candidate = firstSegments.firstOrNull() ?: return ""
    return if (firstSegments.all { it == candidate }) "$candidate/" else ""
  }

  fun detectFileCategory(fileName: String): FileCategory {
    val lower = fileName.lowercase(Locale.US)
    return when {
      lower.endsWith(".kt") || lower.endsWith(".kts") && !lower.endsWith(".gradle.kts") ->
        FileCategory.KOTLIN
      lower.endsWith(".gradle.kts") ||
        lower.endsWith(".gradle") ||
        lower == "gradlew" ||
        lower == "gradlew.bat" -> FileCategory.GRADLE
      lower.endsWith(".java") -> FileCategory.JAVA
      lower.endsWith(".xml") || lower.endsWith(".svg") -> FileCategory.XML
      lower.endsWith(".json") ||
        lower.endsWith(".toml") ||
        lower.endsWith(".yaml") ||
        lower.endsWith(".yml") -> FileCategory.JSON_TOML
      lower.endsWith(".properties") || lower.endsWith(".pro") -> FileCategory.PROPERTIES
      lower.endsWith(".html") ||
        lower.endsWith(".htm") ||
        lower.endsWith(".css") ||
        lower.endsWith(".js") ||
        lower.endsWith(".ts") -> FileCategory.WEB
      lower.endsWith(".png") ||
        lower.endsWith(".jpg") ||
        lower.endsWith(".jpeg") ||
        lower.endsWith(".webp") ||
        lower.endsWith(".gif") -> FileCategory.IMAGE
      lower.endsWith(".dex") ||
        lower.endsWith(".arsc") ||
        lower.endsWith(".so") ||
        lower.endsWith(".apk") ||
        lower.endsWith(".aab") ||
        lower.endsWith(".jar") -> FileCategory.BINARY_DEX
      lower.endsWith(".md") || lower.endsWith(".txt") || lower.endsWith(".gitignore") ->
        FileCategory.MARKDOWN
      else -> FileCategory.OTHER
    }
  }

  private val binaryExtensions =
    setOf(
      "png", "jpg", "jpeg", "webp", "gif", "bmp", "ico",
      "dex", "arsc", "so", "apk", "aab", "jar", "zip", "class",
      "ttf", "otf", "woff", "woff2", "mp3", "mp4", "wav", "ogg",
      "pdf", "keystore", "jks", "p12", "bin", "db", "sqlite",
    )

  fun isTextPreviewable(fileName: String): Boolean {
    val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
    if (ext.isEmpty()) {
      val lower = fileName.lowercase(Locale.US)
      return lower in setOf("gradlew", "makefile", "dockerfile", "license", "readme", "gitignore")
    }
    return ext !in binaryExtensions
  }

  fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB")
    val digitGroups = (log10(bytes.toDouble()) / log10(1024.0)).toInt().coerceIn(0, units.lastIndex)
    val value = bytes / 1024.0.pow(digitGroups.toDouble())
    return if (digitGroups == 0) "$bytes B" else String.format(Locale.US, "%.1f %s", value, units[digitGroups])
  }

  fun sanitizePackageId(input: String): String {
    val cleaned =
      input
        .trim()
        .lowercase(Locale.US)
        .replace(Regex("[^a-z0-9._]"), "")
        .replace(Regex("\\.+"), ".")
        .trim('.')
    return if (cleaned.contains('.') && cleaned.firstOrNull()?.isLetter() == true) {
      cleaned
    } else {
      "com.example.app"
    }
  }

  fun isValidPackageId(input: String): Boolean {
    val regex = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+$")
    return regex.matches(input.trim())
  }
}
