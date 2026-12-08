package com.crowdsense.ui.screens

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.crowdsense.R
import com.crowdsense.ui.components.HowItWorksDiagram
import java.util.Locale

private data class GuideItemRes(
    @param:StringRes val titleRes: Int,
    @param:StringRes val bodyRes: Int
)

private val quickStartItems = listOf(
    GuideItemRes(R.string.guide_qs_1_title, R.string.guide_qs_1_body),
    GuideItemRes(R.string.guide_qs_2_title, R.string.guide_qs_2_body),
    GuideItemRes(R.string.guide_qs_3_title, R.string.guide_qs_3_body),
    GuideItemRes(R.string.guide_qs_4_title, R.string.guide_qs_4_body),
    GuideItemRes(R.string.guide_qs_5_title, R.string.guide_qs_5_body),
    GuideItemRes(R.string.guide_qs_full_day_title, R.string.guide_qs_full_day_body)
)

private val glossaryItems = listOf(
    GuideItemRes(R.string.glossary_rssi_term, R.string.glossary_rssi_def),
    GuideItemRes(R.string.glossary_dbm_term, R.string.glossary_dbm_def),
    GuideItemRes(R.string.glossary_track_term, R.string.glossary_track_def),
    GuideItemRes(R.string.glossary_cluster_term, R.string.glossary_cluster_def),
    GuideItemRes(R.string.glossary_anchor_term, R.string.glossary_anchor_def),
    GuideItemRes(R.string.glossary_coverage_term, R.string.glossary_coverage_def),
    GuideItemRes(R.string.glossary_dwell_filter_term, R.string.glossary_dwell_filter_def),
    GuideItemRes(R.string.glossary_static_device_term, R.string.glossary_static_device_def),
    GuideItemRes(R.string.glossary_hotspot_term, R.string.glossary_hotspot_def),
    GuideItemRes(R.string.glossary_mac_rotation_term, R.string.glossary_mac_rotation_def),
    GuideItemRes(R.string.glossary_baseline_term, R.string.glossary_baseline_def),
    GuideItemRes(R.string.glossary_calibration_term, R.string.glossary_calibration_def),
    GuideItemRes(R.string.glossary_oem_autostart_term, R.string.glossary_oem_autostart_def),
    GuideItemRes(R.string.glossary_schedule_term, R.string.glossary_schedule_def),
    GuideItemRes(R.string.glossary_charger_term, R.string.glossary_charger_def),
    GuideItemRes(R.string.glossary_unrestricted_term, R.string.glossary_unrestricted_def),
    GuideItemRes(R.string.glossary_exact_alarm_term, R.string.glossary_exact_alarm_def),
    GuideItemRes(R.string.glossary_auto_export_term, R.string.glossary_auto_export_def),
    GuideItemRes(R.string.glossary_retention_term, R.string.glossary_retention_def)
)

private val faqItems = listOf(
    GuideItemRes(R.string.faq_q1_title, R.string.faq_q1_body),
    GuideItemRes(R.string.faq_q2_title, R.string.faq_q2_body),
    GuideItemRes(R.string.faq_q3_title, R.string.faq_q3_body),
    GuideItemRes(R.string.faq_q4_title, R.string.faq_q4_body)
)

@Composable
fun GuideScreen(
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    val resolvedGlossary = glossaryItems.map { item ->
        stringResource(item.titleRes) to stringResource(item.bodyRes)
    }
    val filteredGlossary = remember(searchQuery, resolvedGlossary) {
        val q = searchQuery.trim().lowercase(Locale.US)
        if (q.isEmpty()) {
            resolvedGlossary
        } else {
            resolvedGlossary.filter { (term, def) ->
                term.lowercase(Locale.US).contains(q) || def.lowercase(Locale.US).contains(q)
            }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Quick Start Checklist
        item {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.guide_section_quick_start),
                        style = MaterialTheme.typography.titleMedium
                    )
                    quickStartItems.forEach { step ->
                        Row(verticalAlignment = Alignment.Top) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = stringResource(step.titleRes),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = stringResource(step.bodyRes),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. How It Works (Compose Canvas Diagram)
        item {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.guide_section_how_it_works),
                        style = MaterialTheme.typography.titleMedium
                    )
                    HowItWorksDiagram()
                    Text(
                        text = stringResource(R.string.guide_how_it_works_caption),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // 3. Searchable Glossary
        item {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.guide_section_glossary),
                        style = MaterialTheme.typography.titleMedium
                    )
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text(stringResource(R.string.guide_glossary_search_hint)) },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Filled.Clear, contentDescription = null)
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (filteredGlossary.isEmpty()) {
                        Text(
                            text = stringResource(R.string.guide_glossary_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        filteredGlossary.forEachIndexed { idx, (term, def) ->
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = term,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = def,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (idx < filteredGlossary.lastIndex) {
                                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            }
                        }
                    }
                }
            }
        }

        // 4. FAQ
        item {
            Text(
                text = stringResource(R.string.guide_section_faq),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        items(faqItems) { faq ->
            FaqCard(
                question = stringResource(faq.titleRes),
                answer = stringResource(faq.bodyRes)
            )
        }

        // 5. Best Practices
        item {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.guide_section_best_practices),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = stringResource(R.string.bp_placement_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = stringResource(R.string.bp_placement_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.bp_range_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = stringResource(R.string.bp_range_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun FaqCard(
    question: String,
    answer: String
) {
    var expanded by remember { mutableStateOf(false) }
    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = question,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = null
                )
            }
            AnimatedVisibility(visible = expanded) {
                Text(
                    text = answer,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
    }
}
