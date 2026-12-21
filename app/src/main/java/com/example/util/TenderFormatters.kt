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

    /** Downloads direct tender PDFs to the public Downloads folder without requiring login, falling back to browser. */
    fun downloadOrOpenPdf(context: Context, url: String, tenderIdHint: String = "tender") {
        val safeUrl = url.trim()
        if (safeUrl.isEmpty() || !safeUrl.startsWith("https://")) {
            openExternalUrl(context, safeUrl)
            return
        }
        val looksLikePdf = safeUrl.endsWith(".pdf", ignoreCase = true) ||
            safeUrl.contains("showbidDocument", ignoreCase = true)
        if (!looksLikePdf) {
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
            if (pdfUrl.isNotBlank()) {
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
