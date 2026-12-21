package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit

object TenderFormatters {
    private val indiaLocale = Locale("en", "IN")
    private val isoDateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
        isLenient = false
    }
    private val displayDateFormat = SimpleDateFormat("dd MMM yyyy", Locale.US)

    /** Formats INR values cleanly in Crores (Cr), Lakhs (L), or standard Indian grouping. */
    fun formatInrCompact(amount: Double): String {
        if (amount <= 0.0) return "₹0"
        return when {
            amount >= 10_000_000.0 -> {
                val crores = amount / 10_000_000.0
                if (crores >= 100) String.format(Locale.US, "₹%.0f Cr", crores)
                else String.format(Locale.US, "₹%.2f Cr", crores)
            }
            amount >= 100_000.0 -> {
                val lakhs = amount / 100_000.0
                if (lakhs >= 100) String.format(Locale.US, "₹%.0f L", lakhs)
                else String.format(Locale.US, "₹%.2f L", lakhs)
            }
            else -> {
                val fmt = NumberFormat.getCurrencyInstance(indiaLocale)
                fmt.maximumFractionDigits = 0
                fmt.format(amount)
            }
        }
    }

    /** Returns calendar days remaining until closingDate (0 = today, negative = closed). */
    fun daysUntilClosing(closingDate: String): Int? {
        if (closingDate.isBlank()) return null
        return try {
            val targetDate = isoDateFormat.parse(closingDate.trim()) ?: return null
            val today = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val target = Calendar.getInstance().apply {
                time = targetDate
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val diffMs = target.timeInMillis - today.timeInMillis
            TimeUnit.MILLISECONDS.toDays(diffMs).toInt()
        } catch (_: Exception) {
            null
        }
    }

    fun formatDisplayDate(closingDate: String): String {
        if (closingDate.isBlank()) return "N/A"
        return try {
            val parsed = isoDateFormat.parse(closingDate.trim()) ?: return closingDate
            displayDateFormat.format(parsed)
        } catch (_: Exception) {
            closingDate
        }
    }

    fun closingBadgeLabel(daysLeft: Int?): String = when {
        daysLeft == null -> "Date TBA"
        daysLeft < 0 -> "Closed"
        daysLeft == 0 -> "Closes Today"
        daysLeft == 1 -> "1 day left"
        daysLeft <= 3 -> "$daysLeft days left"
        else -> "$daysLeft days left"
    }

    fun toTitleCase(raw: String): String {
        if (raw.isBlank()) return raw
        return raw.trim()
            .split(Regex("\\s+"))
            .joinToString(" ") { word ->
                word.lowercase(Locale.US).replaceFirstChar { it.titlecase(Locale.US) }
            }
    }

    /** True only for direct no-login PDF endpoints (static .pdf or GeM showbidDocument). */
    fun isDirectPdfUrl(url: String): Boolean {
        val safeUrl = url.trim()
        if (!safeUrl.startsWith("https://")) return false
        return safeUrl.endsWith(".pdf", ignoreCase = true) ||
            safeUrl.contains(".pdf?", ignoreCase = true) ||
            safeUrl.contains("showbidDocument", ignoreCase = true)
    }

    /** True for NIC GePNIC session-bound links that show "Your session has expired" when opened externally. */
    fun isSessionBoundPortalUrl(url: String): Boolean {
        val lower = url.trim().lowercase(Locale.US)
        return lower.contains("session=t") ||
            lower.contains("directlink") ||
            lower.contains("&sp=") ||
            lower.contains("?sp=") ||
            lower.contains("service=direct")
    }

    /** Extracts a positive INR value from Indian tender text (e.g. "₹ 15,40,000", "Rs. 12.5 Lakh", "2.4 Cr"). */
    fun extractInrAmount(raw: String): Double {
        val text = raw.trim()
        if (text.isEmpty()) return 0.0
        val unitRegex = Regex("(?:₹|rs\\.?|inr)?\\s*([0-9][0-9,]*(?:\\.[0-9]+)?)\\s*(crores?|cr\\.?|lakhs?|lacs?|l\\b)", RegexOption.IGNORE_CASE)
        unitRegex.find(text)?.let { m ->
            val num = m.groupValues[1].replace(",", "").toDoubleOrNull() ?: return@let
            val unit = m.groupValues[2].lowercase(Locale.US)
            val multiplier = if (unit.startsWith("c")) 10_000_000.0 else 100_000.0
            val total = num * multiplier
            if (total in 100.0..1e13) return total
        }
        val plainRegex = Regex("(?:₹|rs\\.?|inr)\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)", RegexOption.IGNORE_CASE)
        plainRegex.find(text)?.let { m ->
            val num = m.groupValues[1].replace(",", "").toDoubleOrNull() ?: return@let
            if (num in 100.0..1e13) return num
        }
        return 0.0
    }

    fun openExternalUrl(context: Context, url: String) {
        val safeUrl = url.trim()
        if (safeUrl.isEmpty() || (!safeUrl.startsWith("https://") && !safeUrl.startsWith("http://"))) {
            Toast.makeText(context, "Invalid tender PDF link", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(context, "No browser or PDF viewer found", Toast.LENGTH_SHORT).show()
        }
    }

    /** Downloads direct tender PDFs to Downloads without login; never dumps session-bound NIC links into Chrome. */
    fun downloadOrOpenPdf(context: Context, url: String, tenderIdHint: String = "tender") {
        val safeUrl = url.trim()
        if (isSessionBoundPortalUrl(safeUrl)) {
            Toast.makeText(
                context,
                "Open via Live portal tab (direct link requires an active portal session)",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        if (safeUrl.isEmpty() || !safeUrl.startsWith("https://")) {
            openExternalUrl(context, safeUrl)
            return
        }
        if (!isDirectPdfUrl(safeUrl)) {
            openExternalUrl(context, safeUrl)
            return
        }
        try {
            val safeName = tenderIdHint.replace(Regex("[^A-Za-z0-9_-]"), "_").take(40).ifBlank { "tender" }
            val request = android.app.DownloadManager.Request(Uri.parse(safeUrl))
                .setTitle("Tender $safeName.pdf")
                .setDescription("Downloading official tender PDF")
                .setMimeType("application/pdf")
                .setNotificationVisibility(android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(android.os.Environment.DIRECTORY_DOWNLOADS, "Tender_${safeName}.pdf")
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as? android.app.DownloadManager
            if (dm != null) {
                dm.enqueue(request)
                Toast.makeText(context, "Downloading PDF to Downloads…", Toast.LENGTH_SHORT).show()
            } else {
                openExternalUrl(context, safeUrl)
            }
        } catch (_: Exception) {
            openExternalUrl(context, safeUrl)
        }
    }

    fun shareTender(context: Context, title: String, tenderId: String, pdfUrl: String) {
        val text = buildString {
            append(title)
            append("\nTender ID: ")
            append(tenderId)
            if (pdfUrl.isNotBlank() && !isSessionBoundPortalUrl(pdfUrl)) {
                append("\nDocument: ")
                append(pdfUrl)
            }
        }
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Tender: $tenderId")
            putExtra(Intent.EXTRA_TEXT, text)
        }
        try {
            context.startActivity(Intent.createChooser(sendIntent, "Share tender"))
        } catch (_: Exception) {
            Toast.makeText(context, "Unable to share tender", Toast.LENGTH_SHORT).show()
        }
    }
}
