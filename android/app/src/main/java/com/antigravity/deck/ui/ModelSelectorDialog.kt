package com.antigravity.deck.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antigravity.deck.i18n.LocalDeckStrings
import com.antigravity.deck.model.OrchestratorConfig
import com.antigravity.deck.model.ReasoningEffort
import com.antigravity.deck.ui.theme.DeckColors

private enum class ModelSelectorTab {
    STANDARD,
    ORCHESTRATOR
}

/**
 * 通常モデルの選択と Orchestrator の専用構成 (Planner / Executor) を行える AI モデル設定ダイアログ。
 */
@Composable
fun ModelSelectorDialog(
    currentModel: String,
    currentEffort: ReasoningEffort,
    availableModels: List<String>,
    orchestratorConfig: OrchestratorConfig,
    onSelectStandardModel: (String) -> Unit,
    onSelectEffort: (ReasoningEffort) -> Unit,
    onApplyOrchestratorConfig: (OrchestratorConfig, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val s = LocalDeckStrings.current
    val isOrchestratorActive = currentModel.startsWith("Orchestrator", ignoreCase = true)
    var activeTab by remember(currentModel) {
        mutableStateOf(
            if (isOrchestratorActive) ModelSelectorTab.ORCHESTRATOR else ModelSelectorTab.STANDARD
        )
    }

    val baseModels = remember(availableModels) {
        availableModels.filterNot { it.startsWith("Orchestrator", ignoreCase = true) }
    }
    val standardChoices = remember(availableModels, currentModel) {
        val base = if (availableModels.contains(currentModel)) {
            availableModels
        } else {
            listOf(currentModel) + availableModels
        }
        base.filterNot { it.startsWith("Orchestrator", ignoreCase = true) }
    }

    var plannerModel by remember(orchestratorConfig) { mutableStateOf(orchestratorConfig.plannerModel) }
    var plannerEffort by remember(orchestratorConfig) { mutableStateOf(orchestratorConfig.plannerEffort) }
    var executorModel by remember(orchestratorConfig) { mutableStateOf(orchestratorConfig.executorModel) }
    var executorEffort by remember(orchestratorConfig) { mutableStateOf(orchestratorConfig.executorEffort) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DeckColors.Surface,
        titleContentColor = DeckColors.TextPrimary,
        textContentColor = DeckColors.TextPrimary,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = DeckColors.AccentBlue,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = s.modelSelectorTitle,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 17.sp
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 通常モデルと Orchestrator 専用 GUI の切替タブ
                Surface(
                    color = DeckColors.SurfaceElevated,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, DeckColors.BorderMuted)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(
                            ModelSelectorTab.STANDARD to s.modelTabStandard,
                            ModelSelectorTab.ORCHESTRATOR to s.modelTabOrchestrator
                        ).forEach { (tab, label) ->
                            val selected = activeTab == tab
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { activeTab = tab },
                                color = if (selected) DeckColors.AccentBlue else Color.Transparent,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = label,
                                    color = if (selected) Color.White else DeckColors.TextSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(vertical = 7.dp, horizontal = 8.dp),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 390.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (activeTab == ModelSelectorTab.STANDARD) {
                        standardChoices.forEach { model ->
                            val selected = model == currentModel
                            ModelChoiceRow(
                                label = model,
                                selected = selected,
                                onClick = {
                                    onSelectStandardModel(model)
                                    onDismiss()
                                }
                            )
                        }

                        HorizontalDivider(color = DeckColors.BorderMuted)

                        Text(
                            text = s.modelEffortLabel,
                            color = DeckColors.TextSecondary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        EffortSelectorRow(
                            selectedEffort = currentEffort,
                            onSelect = onSelectEffort
                        )
                    } else {
                        // Planner -> Executor の視覚的な連携カード
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = DeckColors.AccentBlue.copy(alpha = 0.10f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, DeckColors.AccentBlue.copy(alpha = 0.4f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "PLANNER",
                                        color = DeckColors.AccentBlue,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "$plannerModel (${plannerEffort.label})",
                                        color = DeckColors.TextPrimary,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = null,
                                    tint = DeckColors.AccentBlue,
                                    modifier = Modifier.size(16.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "EXECUTOR",
                                        color = DeckColors.StatusDone,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "$executorModel (${executorEffort.label})",
                                        color = DeckColors.TextPrimary,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        // クイックプリセット
                        Text(
                            text = s.orchestratorPresetTitle,
                            color = DeckColors.TextSecondary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                s.orchestratorPresetNeon to ("Gemini 4 Neon" to "Gemini 4 Hydrogen"),
                                s.orchestratorPresetCarbon to ("Gemini 4 Carbon" to "Gemini 4 Hydrogen"),
                                s.orchestratorPresetArgon to ("Gemini 4 Argon" to "Gemini 4 Hydrogen")
                            ).forEach { (presetLabel, pair) ->
                                val isMatch = plannerModel == pair.first && executorModel == pair.second
                                Surface(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            plannerModel = pair.first
                                            executorModel = pair.second
                                        },
                                    color = if (isMatch) {
                                        DeckColors.AccentBlue.copy(alpha = 0.16f)
                                    } else {
                                        DeckColors.SurfaceElevated
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (isMatch) DeckColors.AccentBlue else DeckColors.BorderMuted
                                    )
                                ) {
                                    Text(
                                        text = presetLabel,
                                        color = if (isMatch) DeckColors.AccentBlue else DeckColors.TextPrimary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = DeckColors.BorderMuted)

                        // Planner モデルと推論レベル設定
                        Text(
                            text = s.orchestratorPlannerLabel,
                            color = DeckColors.AccentBlue,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        ModelChipWrap(
                            models = baseModels,
                            selectedModel = plannerModel,
                            onSelect = { plannerModel = it }
                        )
                        EffortSelectorRow(
                            selectedEffort = plannerEffort,
                            onSelect = { plannerEffort = it }
                        )

                        HorizontalDivider(color = DeckColors.BorderMuted)

                        // Executor モデルと推論レベル設定
                        Text(
                            text = s.orchestratorExecutorLabel,
                            color = DeckColors.StatusDone,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        ModelChipWrap(
                            models = baseModels,
                            selectedModel = executorModel,
                            onSelect = { executorModel = it }
                        )
                        EffortSelectorRow(
                            selectedEffort = executorEffort,
                            onSelect = { executorEffort = it }
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (activeTab == ModelSelectorTab.ORCHESTRATOR) {
                Button(
                    onClick = {
                        onApplyOrchestratorConfig(
                            OrchestratorConfig(
                                plannerModel = plannerModel,
                                plannerEffort = plannerEffort,
                                executorModel = executorModel,
                                executorEffort = executorEffort
                            ),
                            true
                        )
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DeckColors.AccentBlue,
                        contentColor = Color.White
                    )
                ) {
                    Text(text = s.orchestratorApplyButton, fontWeight = FontWeight.SemiBold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = s.closeButton, color = DeckColors.TextSecondary)
            }
        }
    )
}

@Composable
private fun ModelChoiceRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .clickable(onClick = onClick),
        color = if (selected) DeckColors.AccentBlue.copy(alpha = 0.14f) else DeckColors.SurfaceElevated,
        shape = RoundedCornerShape(9.dp),
        border = BorderStroke(1.dp, if (selected) DeckColors.AccentBlue else DeckColors.BorderMuted)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                color = if (selected) DeckColors.AccentBlue else DeckColors.TextPrimary,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
            )
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = DeckColors.AccentBlue,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun ModelChipWrap(
    models: List<String>,
    selectedModel: String,
    onSelect: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        models.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                pair.forEach { model ->
                    val selected = model == selectedModel
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSelect(model) },
                        color = if (selected) {
                            DeckColors.AccentBlue.copy(alpha = 0.16f)
                        } else {
                            DeckColors.SurfaceElevated
                        },
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(
                            1.dp,
                            if (selected) DeckColors.AccentBlue else DeckColors.BorderMuted
                        )
                    ) {
                        Text(
                            text = model,
                            color = if (selected) DeckColors.AccentBlue else DeckColors.TextPrimary,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EffortSelectorRow(
    selectedEffort: ReasoningEffort,
    onSelect: (ReasoningEffort) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        ReasoningEffort.entries.forEach { effort ->
            val selected = effort == selectedEffort
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(7.dp))
                    .clickable { onSelect(effort) },
                color = if (selected) DeckColors.AccentBlue else DeckColors.SurfaceElevated,
                shape = RoundedCornerShape(7.dp),
                border = BorderStroke(
                    1.dp,
                    if (selected) DeckColors.AccentBlue else DeckColors.BorderMuted
                )
            ) {
                Text(
                    text = effort.label,
                    color = if (selected) Color.White else DeckColors.TextSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)
                )
            }
        }
    }
}
