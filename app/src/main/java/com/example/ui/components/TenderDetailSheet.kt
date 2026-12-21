package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.live.LivePortal
import com.example.data.model.Tender
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.LiveGreenBg
import com.example.ui.theme.PortalBlue
import com.example.ui.theme.PortalBlueBg
import com.example.ui.theme.UrgentRed
import com.example.ui.theme.UrgentRedBg
import com.example.util.TenderFormatters
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TenderDetailSheet(
    tender: Tender,
    isSaved: Boolean,
    onDismiss: () -> Unit,
    onToggleSave: () -> Unit,
    onOpenOnPortal: (LivePortal) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val daysLeft = TenderFormatters.daysUntilClosing(tender.closingDate)
    val isUrgent = daysLeft != null && daysLeft in 0..3
    val hasDirectPdf = TenderFormatters.isDirectPdfUrl(tender.pdfUrl)
    val targetPortal = resolveLivePortal(tender.sourcePortal)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 20.dp)
                .testTag("tender_detail_sheet")
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(color = PortalBlueBg, shape = RoundedCornerShape(6.dp)) {
                    Text(
                        text = tender.sourcePortal.ifBlank { "Gov Portal" },
                        style = MaterialTheme.typography.labelMedium,
                        color = PortalBlue,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                if (tender.category.isNotBlank()) {
                    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(6.dp)) {
                        Text(
                            text = tender.category,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                Surface(
                    color = if (isUrgent) UrgentRedBg else LiveGreenBg,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = TenderFormatters.closingBadgeLabel(daysLeft),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isUrgent) UrgentRed else LiveGreen,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Tender / Work Details",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = tender.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(12.dp))

            DetailRow(
                icon = Icons.Outlined.Business,
                label = "Department",
                value = tender.department.ifBlank { "Government Department" }
            )
            Spacer(modifier = Modifier.height(8.dp))
            val locationText = listOf(tender.city, tender.state)
                .filter { it.isNotBlank() }
                .joinToString(", ") { TenderFormatters.toTitleCase(it) }
                .ifBlank { "India" }
            DetailRow(
                icon = Icons.Outlined.LocationOn,
                label = "Location",
                value = locationText
            )
            Spacer(modifier = Modifier.height(8.dp))
            DetailRow(
                icon = Icons.Outlined.CalendarToday,
                label = "Closing Date",
                value = TenderFormatters.formatDisplayDate(tender.closingDate)
            )

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            Spacer(modifier = Modifier.height(14.dp))

            // Est. Value & EMD block
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ValueBox(
                    label = "Estimated Value",
                    value = when {
                        tender.estimatedValue > 0.0 -> TenderFormatters.formatInrCompact(tender.estimatedValue)
                        hasDirectPdf -> "Inside Bid PDF"
                        else -> "On Live Portal"
                    },
                    modifier = Modifier.weight(1f)
                )
                ValueBox(
                    label = "EMD Amount",
                    value = when {
                        tender.emdAmount > 0.0 -> TenderFormatters.formatInrCompact(tender.emdAmount)
                        hasDirectPdf -> "Inside Bid PDF"
                        else -> "On Live Portal"
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            if (tender.estimatedValue <= 0.0 || tender.emdAmount <= 0.0) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp).padding(top = 1.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (hasDirectPdf) {
                                "This portal keeps the official Est. Value & EMD inside the tender PDF. Tap Download PDF below to view full figures without login."
                            } else {
                                "This portal protects detail links with a short browser session (to avoid 'Session Expired' errors). Tap Open on Portal to search ID \"${tender.effectiveId.take(28)}\" directly in mobile view."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Tender ID row with 1-tap copy
            Surface(
                color = MaterialTheme.colorScheme.background,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Tender / Bid ID",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = tender.effectiveId,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    IconButton(
                        onClick = { copyTenderId(context, tender.effectiveId) },
                        modifier = Modifier.testTag("detail_copy_id_button")
                    ) {
                        Icon(Icons.Rounded.ContentCopy, "Copy Tender ID", modifier = Modifier.size(18.dp))
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Primary action button(s)
            if (hasDirectPdf) {
                Button(
                    onClick = { TenderFormatters.downloadOrOpenPdf(context, tender.pdfUrl, tender.effectiveId) },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("detail_download_pdf_button")
                ) {
                    Icon(Icons.Rounded.Description, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Download Official PDF")
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val portalAction: @Composable () -> Unit = {
                    Icon(Icons.Rounded.Public, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Open on ${targetPortal.shortLabel}", maxLines = 1, softWrap = false)
                }
                if (hasDirectPdf) {
                    OutlinedButton(
                        onClick = {
                            copyTenderId(context, tender.effectiveId)
                            onDismiss()
                            onOpenOnPortal(targetPortal)
                        },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("detail_open_portal_button")
                    ) { portalAction() }
                } else {
                    Button(
                        onClick = {
                            copyTenderId(context, tender.effectiveId)
                            onDismiss()
                            onOpenOnPortal(targetPortal)
                        },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("detail_open_portal_button")
                    ) { portalAction() }
                }

                IconButton(onClick = onToggleSave) {
                    Icon(
                        imageVector = if (isSaved) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder,
                        contentDescription = "Save tender",
                        tint = if (isSaved) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = {
                        TenderFormatters.shareTender(context, tender.title, tender.effectiveId, tender.pdfUrl)
                    }
                ) {
                    Icon(Icons.Outlined.Share, "Share tender", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun DetailRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String
) {
    Row(verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth()) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp).padding(top = 2.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun ValueBox(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

private fun resolveLivePortal(sourcePortal: String): LivePortal {
    val src = sourcePortal.lowercase()
    return when {
        src.contains("gem") -> LivePortal.GEM
        src.contains("cppp") -> LivePortal.CPPP
        src.contains("sppp") -> LivePortal.RAJ_SPPP
        src.contains("eproc rajasthan") || src.contains("rajasthan") -> LivePortal.RAJ_EPROC
        else -> LivePortal.CENTRAL_ETENDERS
    }
}

private fun copyTenderId(context: Context, tenderId: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText("tender_id", tenderId))
    Toast.makeText(context, "Copied Tender ID: $tenderId", Toast.LENGTH_SHORT).show()
}
