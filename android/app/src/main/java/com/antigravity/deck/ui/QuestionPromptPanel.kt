package com.antigravity.deck.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antigravity.deck.i18n.LocalDeckStrings
import com.antigravity.deck.model.PendingQuestion
import com.antigravity.deck.model.QuestionAnswerSubmission
import com.antigravity.deck.ui.theme.DeckColors

/**
 * Antigravity の ask_question ツールによる選択式質問を表示し、回答または PC 返却を送信するパネル。
 */
@Composable
fun QuestionPromptPanel(
    pendingQuestion: PendingQuestion,
    onSubmitAnswers: (String, List<QuestionAnswerSubmission>) -> Unit,
    onDismissToPc: (String) -> Unit
) {
    val s = LocalDeckStrings.current

    val selectedMap = remember(pendingQuestion.id) {
        mutableStateMapOf<Int, Set<String>>()
    }
    val customTextMap = remember(pendingQuestion.id) {
        mutableStateMapOf<Int, String>()
    }

    val hasAnyInput = pendingQuestion.questions.indices.any { index ->
        !selectedMap[index].isNullOrEmpty() || !customTextMap[index].isNullOrBlank()
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        pendingQuestion.questions.forEachIndexed { qIndex, entry ->
            val currentSelected = selectedMap[qIndex].orEmpty()
            val currentCustom = customTextMap[qIndex].orEmpty()

            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = DeckColors.SurfaceElevated,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, DeckColors.StatusQuestion.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Q${qIndex + 1}",
                            color = DeckColors.StatusQuestion,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Surface(
                            color = DeckColors.StatusQuestion.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = if (entry.isMultiSelect) {
                                    s.questionMultiSelectBadge
                                } else {
                                    s.questionSingleSelectBadge
                                },
                                color = DeckColors.StatusQuestion,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Text(
                        text = entry.question,
                        color = DeckColors.TextPrimary,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 19.sp
                    )

                    entry.options.forEach { rawOption ->
                        val isRecommended = rawOption.startsWith("(Recommended)", ignoreCase = true)
                        val displayLabel = if (isRecommended) {
                            rawOption.removePrefix("(Recommended)").removePrefix("(recommended)").trim()
                        } else {
                            rawOption
                        }
                        val isChecked = currentSelected.contains(rawOption)

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    selectedMap[qIndex] = if (entry.isMultiSelect) {
                                        if (isChecked) currentSelected - rawOption else currentSelected + rawOption
                                    } else {
                                        setOf(rawOption)
                                    }
                                },
                            color = if (isChecked) {
                                DeckColors.StatusQuestion.copy(alpha = 0.14f)
                            } else {
                                DeckColors.Surface
                            },
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(
                                1.dp,
                                if (isChecked) DeckColors.StatusQuestion else DeckColors.BorderMuted
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (entry.isMultiSelect) {
                                    Checkbox(
                                        checked = isChecked,
                                        onCheckedChange = { checked ->
                                            selectedMap[qIndex] = if (checked) {
                                                currentSelected + rawOption
                                            } else {
                                                currentSelected - rawOption
                                            }
                                        },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = DeckColors.StatusQuestion,
                                            uncheckedColor = DeckColors.TextSecondary
                                        )
                                    )
                                } else {
                                    RadioButton(
                                        selected = isChecked,
                                        onClick = { selectedMap[qIndex] = setOf(rawOption) },
                                        colors = RadioButtonDefaults.colors(
                                            selectedColor = DeckColors.StatusQuestion,
                                            unselectedColor = DeckColors.TextSecondary
                                        )
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    if (isRecommended) {
                                        Surface(
                                            color = DeckColors.StatusDone.copy(alpha = 0.16f),
                                            shape = RoundedCornerShape(4.dp)
                                        ) {
                                            Text(
                                                text = s.questionRecommendedBadge,
                                                color = DeckColors.StatusDone,
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = displayLabel,
                                        color = DeckColors.TextPrimary,
                                        fontSize = 12.5.sp,
                                        lineHeight = 17.sp
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = currentCustom,
                        onValueChange = { customTextMap[qIndex] = it },
                        label = {
                            Text(
                                text = s.questionCustomInputLabel,
                                fontSize = 11.sp
                            )
                        },
                        placeholder = {
                            Text(
                                text = s.questionCustomInputPlaceholder,
                                color = DeckColors.TextSecondary,
                                fontSize = 12.sp
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(8.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = DeckColors.TextPrimary,
                            unfocusedTextColor = DeckColors.TextPrimary,
                            focusedContainerColor = DeckColors.Surface,
                            unfocusedContainerColor = DeckColors.Surface,
                            focusedBorderColor = DeckColors.StatusQuestion,
                            unfocusedBorderColor = DeckColors.BorderMuted
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = { onDismissToPc(pendingQuestion.id) },
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, DeckColors.BorderMuted),
                contentPadding = PaddingValues(vertical = 11.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Computer,
                    contentDescription = null,
                    tint = DeckColors.TextSecondary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = s.questionDismissToPcButton,
                    color = DeckColors.TextSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Button(
                onClick = {
                    val submissions = pendingQuestion.questions.mapIndexed { idx, entry ->
                        QuestionAnswerSubmission(
                            question = entry.question,
                            selectedOptions = selectedMap[idx].orEmpty().toList(),
                            customText = customTextMap[idx]?.trim()?.takeIf { it.isNotEmpty() }
                        )
                    }
                    onSubmitAnswers(pendingQuestion.id, submissions)
                },
                enabled = hasAnyInput,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = DeckColors.StatusQuestion,
                    contentColor = Color.White
                ),
                contentPadding = PaddingValues(vertical = 11.dp),
                modifier = Modifier.weight(1.3f)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Send,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = s.questionSubmitButton,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
