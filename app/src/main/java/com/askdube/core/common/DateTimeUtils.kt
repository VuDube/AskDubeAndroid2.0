package com.askdube.core.common

import java.math.BigDecimal
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

object IdGenerator {
    fun newId(): String = UUID.randomUUID().toString()
}

object DateTimeUtils {
    private val zaLocale = Locale.Builder().setLanguage("en").setRegion("ZA").build()
    private val dateFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy", zaLocale)
        .withZone(ZoneId.systemDefault())
    private val dateTimeFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm", zaLocale)
        .withZone(ZoneId.systemDefault())

    fun nowMillis(): Long = System.currentTimeMillis()

    fun formatDate(epochMillis: Long): String =
        dateFormatter.format(Instant.ofEpochMilli(epochMillis))

    fun formatDateTime(epochMillis: Long): String =
        dateTimeFormatter.format(Instant.ofEpochMilli(epochMillis))

    fun formatZar(amount: BigDecimal): String {
        val formatter = NumberFormat.getCurrencyInstance(zaLocale)
        return formatter.format(amount)
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
        val gb = mb / 1024.0
        return String.format(Locale.US, "%.2f GB", gb)
    }
}
