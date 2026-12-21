package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.live.LivePortal
import com.example.data.model.TenderDataSource
import com.example.ui.TendersUiState
import com.example.util.TenderFormatters
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.LiveGreenBg
import com.example.ui.theme.LiveGreenBright
import com.example.ui.theme.PortalBlue
import com.example.ui.theme.PortalBlueBg

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AutomationScreen(
    uiState: TendersUiState,
    onSyncLivePhone: () -> Unit = {},
    onOpenLivePortal: (LivePortal) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val databaseId = stringResource(R.string.firestore_database_id)

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("automation_screen_list"),
        contentPadding = PaddingValues(bottom = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item(key = "automation_header") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DeepNavy)
                    .padding(
                        top = statusBarTop + 18.dp,
                        bottom = 20.dp,
                        start = 16.dp,
                        end = 16.dp
                    )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp)
                        .align(Alignment.Center)
                ) {
                    Text(
                        text = "Live Sync Status",
                        style = MaterialTheme.typography.headlineMedium,
                        color = CrispWhite
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Direct phone-network sync (no US IP block) & optional Firestore cloud feed",
                        style = MaterialTheme.typography.bodySmall,
                        color = CrispWhite.copy(alpha = 0.80f)
                    )
                }
            }
        }

        item(key = "connection_status") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Firestore Connection",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Surface(
                                color = if (uiState.dataSource == TenderDataSource.FirestoreLive) LiveGreenBg else PortalBlueBg,
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (uiState.dataSource == TenderDataSource.FirestoreLive) LiveGreenBright else PortalBlue
                                            )
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = when (uiState.dataSource) {
                                            TenderDataSource.FirestoreLive -> "FIRESTORE LIVE"
                                            TenderDataSource.DeviceLive -> "PHONE SYNC LIVE"
                                            TenderDataSource.FallbackSample -> "SAMPLE DATA"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (uiState.dataSource.isLive) LiveGreen else PortalBlue,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        InfoCodeRow(label = "Database ID", value = databaseId)
                        Spacer(modifier = Modifier.height(6.dp))
                        InfoCodeRow(label = "Tenders Path", value = "tenders/{tender_id}")
                        Spacer(modifier = Modifier.height(6.dp))
                        InfoCodeRow(label = "Bookmarks Path", value = "users/{uid}/savedTenders/{tender_id}")
                    }
                }
            }
        }

        item(key = "official_portals") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .padding(start = 16.dp, end = 16.dp, bottom = 14.dp)
            ) {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Direct Phone-IP Sync & Live Portals",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = buildString {
                                append("Fetch live GeM, CPPP & Rajasthan bids directly over your Indian network")
                                uiState.lastDirectSyncLabel?.let { append(" (last sync: $it)") }
                                append(".")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = onSyncLivePhone,
                            enabled = !uiState.isDirectSyncing,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("sync_screen_run_phone_sync")
                        ) {
                            if (uiState.isDirectSyncing) {
                                CircularProgressIndicator(
                                    color = CrispWhite,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Syncing live bids…")
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Sync,
                                    contentDescription = "Run direct phone sync",
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Sync Live on Phone Now")
                            }
                        }

                        if (uiState.portalStatuses.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                uiState.portalStatuses.forEach { st ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp))
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = st.portal.label,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = if (st.succeeded) "${st.count} live" else st.note,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (st.succeeded) LiveGreen else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            LivePortal.entries.forEach { portal ->
                                OutlinedButton(
                                    onClick = { onOpenLivePortal(portal) },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("open_portal_${portal.id}")
                                ) {
                                    Text(portal.shortLabel, style = MaterialTheme.typography.labelLarge)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                        contentDescription = "Open ${portal.label} inside Live tab",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "pipeline_files") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                PipelineCard(
                    icon = Icons.Rounded.Code,
                    title = "scraper.py",
                    badge = "Firebase Admin SDK",
                    description = "Normalizes city and state values to lowercase, validates tender_id against Firestore document rules, applies polite request delays, and upserts records into tenders/{tender_id} using SERVER_TIMESTAMP."
                )
                PipelineCard(
                    icon = Icons.Rounded.Schedule,
                    title = ".github/workflows/scrape.yml",
                    badge = "Every 4 Hours + Manual",
                    description = "Triggered on cron '0 */4 * * *' and workflow_dispatch. Installs Python dependencies and runs scraper.py using your FIREBASE_SERVICE_ACCOUNT GitHub Secret."
                )
                PipelineCard(
                    icon = Icons.Rounded.VerifiedUser,
                    title = "GitHub Secret Setup",
                    badge = "Required Once",
                    description = "In GitHub → Settings → Secrets and variables → Actions, add a secret named FIREBASE_SERVICE_ACCOUNT containing the JSON key generated from Firebase Console → Project settings → Service accounts."
                )
                PipelineCard(
                    icon = Icons.Rounded.Storage,
                    title = "Named Database Env Var",
                    badge = "FIRESTORE_DATABASE_ID",
                    description = "Set FIRESTORE_DATABASE_ID to the Database ID shown above (or leave blank for (default)) so scraper.py writes directly into the same Firestore database read by this Android app."
                )
            }
        }
    }
}

@Composable
private fun PipelineCard(
    icon: ImageVector,
    title: String,
    badge: String,
    description: String
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Surface(
                    color = PortalBlueBg,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelMedium,
                        color = PortalBlue,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun InfoCodeRow(label: String, value: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
