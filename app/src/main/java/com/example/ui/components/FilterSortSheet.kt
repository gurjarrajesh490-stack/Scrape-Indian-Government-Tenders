package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ClosingWindow
import com.example.data.model.SortOption
import com.example.data.model.TenderFilters
import com.example.util.TenderFormatters

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FilterSortSheet(
    currentFilters: TenderFilters,
    availableStates: List<String>,
    availablePortals: List<String>,
    availableCategories: List<String>,
    onApply: (TenderFilters) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draft by remember(currentFilters) { mutableStateOf(currentFilters) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Filter & Sort Tenders",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_filter_sheet_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cd_close_sheet)
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            Spacer(modifier = Modifier.height(16.dp))

            // Max Tender Value (Budget Limit)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionHeader(stringResource(R.string.max_value_label))
                Text(
                    text = draft.maxValueInr?.let { "Up to ${TenderFormatters.formatInrCompact(it)}" }
                        ?: stringResource(R.string.max_value_all),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = stringResource(R.string.max_value_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                TenderFilters.budgetPresets.forEach { (label, value) ->
                    SelectablePillChip(
                        label = label,
                        selected = draft.maxValueInr == value,
                        onClick = { draft = draft.copy(maxValueInr = value) },
                        testTag = "budget_chip_${label.lowercase().replace(Regex("[^a-z0-9]"), "_")}"
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            // Smooth slider from ₹10 Lakh to ₹10 Crore (or step at right end = Any)
            val sliderOptions = remember {
                listOf(1_000_000.0, 2_500_000.0, 5_000_000.0, 10_000_000.0, 50_000_000.0, 100_000_000.0, 500_000_000.0, null)
            }
            val currentIndex = remember(draft.maxValueInr) {
                val exact = sliderOptions.indexOfFirst { it == draft.maxValueInr }
                if (exact >= 0) exact else sliderOptions.lastIndex
            }
            Slider(
                value = currentIndex.toFloat(),
                onValueChange = { raw ->
                    val idx = raw.toInt().coerceIn(0, sliderOptions.lastIndex)
                    draft = draft.copy(maxValueInr = sliderOptions[idx])
                },
                valueRange = 0f..sliderOptions.lastIndex.toFloat(),
                steps = sliderOptions.size - 2,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("budget_limit_slider")
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Sort By
            SectionHeader("Sort By")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                SortOption.entries.forEach { option ->
                    SelectablePillChip(
                        label = option.label,
                        selected = draft.sortOption == option,
                        onClick = { draft = draft.copy(sortOption = option) },
                        testTag = "sort_chip_${option.name.lowercase()}"
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Closing Window
            SectionHeader("Closing Date")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ClosingWindow.entries.forEach { window ->
                    SelectablePillChip(
                        label = window.label,
                        selected = draft.closingWindow == window,
                        onClick = { draft = draft.copy(closingWindow = window) },
                        testTag = "closing_chip_${window.name.lowercase()}"
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // State
            SectionHeader("State")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                availableStates.forEach { state ->
                    SelectablePillChip(
                        label = state,
                        selected = draft.selectedState.equals(state, ignoreCase = true),
                        onClick = { draft = draft.copy(selectedState = state) },
                        testTag = "state_chip_${state.lowercase().replace(" ", "_")}"
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Source Portal
            SectionHeader("Source Portal")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                availablePortals.forEach { portal ->
                    SelectablePillChip(
                        label = portal,
                        selected = draft.selectedPortal.equals(portal, ignoreCase = true),
                        onClick = { draft = draft.copy(selectedPortal = portal) },
                        testTag = "portal_chip_${portal.lowercase().replace(" ", "_")}"
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Category
            SectionHeader("Category")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                availableCategories.forEach { category ->
                    SelectablePillChip(
                        label = category,
                        selected = draft.selectedCategory.equals(category, ignoreCase = true),
                        onClick = { draft = draft.copy(selectedCategory = category) },
                        testTag = "category_chip_${category.lowercase().replace(" ", "_")}"
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        onReset()
                        onDismiss()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("reset_filters_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(stringResource(R.string.reset_filters))
                }
                Button(
                    onClick = {
                        onApply(draft)
                        onDismiss()
                    },
                    modifier = Modifier
                        .weight(1.4f)
                        .height(48.dp)
                        .testTag("apply_filters_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(stringResource(R.string.apply_filters))
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 8.dp)
    )
}

@Composable
private fun SelectablePillChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(text = label, style = MaterialTheme.typography.labelLarge) },
        leadingIcon = if (selected) {
            {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            }
        } else null,
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primary,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
        ),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.testTag(testTag)
    )
}
