package com.antigravity.deck.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antigravity.deck.i18n.DeckStrings
import com.antigravity.deck.i18n.LocalDeckStrings
import com.antigravity.deck.model.SlashCommandCategory
import com.antigravity.deck.model.SlashCommandItem
import com.antigravity.deck.ui.theme.DeckColors

private val FALLBACK_BUILTIN_COMMANDS = listOf(
    SlashCommandItem("/plan", "", SlashCommandCategory.BUILTIN, expectsArgs = true),
    SlashCommandItem("/goal", "", SlashCommandCategory.BUILTIN, expectsArgs = true),
    SlashCommandItem("/grill-me", "", SlashCommandCategory.BUILTIN, expectsArgs = true),
    SlashCommandItem("/boost", "", SlashCommandCategory.BUILTIN, expectsArgs = true),
    SlashCommandItem("/compact", "", SlashCommandCategory.BUILTIN, expectsArgs = false),
    SlashCommandItem("/schedule", "", SlashCommandCategory.BUILTIN, expectsArgs = true),
    SlashCommandItem("/browser", "", SlashCommandCategory.BUILTIN, expectsArgs = true),
    SlashCommandItem("/teamwork", "", SlashCommandCategory.BUILTIN, expectsArgs = true),
    SlashCommandItem("/swarm", "", SlashCommandCategory.BUILTIN, expectsArgs = true),
    SlashCommandItem("/learn", "", SlashCommandCategory.BUILTIN, expectsArgs = true),
    SlashCommandItem("/plugin", "", SlashCommandCategory.BUILTIN, expectsArgs = true),
    SlashCommandItem("/automation", "", SlashCommandCategory.BUILTIN, expectsArgs = true)
)

/**
 * PC 側から受け取った一覧に現在言語の説明文を補完し、未受信時は組み込み一覧を返す。
 */
internal fun resolveSlashCommands(
    remoteCommands: List<SlashCommandItem>,
    s: DeckStrings
): List<SlashCommandItem> {
    val source = remoteCommands.ifEmpty { FALLBACK_BUILTIN_COMMANDS }
    return source.map { item ->
        if (item.category == SlashCommandCategory.BUILTIN) {
            val localized = s.slashBuiltinDesc(item.command)
            if (localized.isNotEmpty()) item.copy(description = localized) else item
        } else {
            item
        }
    }
}

@Composable
private fun SlashCategoryBadge(category: SlashCommandCategory) {
    val s = LocalDeckStrings.current
    val (label, tint) = when (category) {
        SlashCommandCategory.BUILTIN -> s.slashCategoryBuiltin to DeckColors.AccentBlue
        SlashCommandCategory.WORKFLOW -> s.slashCategoryWorkflow to DeckColors.StatusDone
        SlashCommandCategory.SKILL -> s.slashCategorySkill to DeckColors.StatusApproval
    }
    Surface(
        color = tint.copy(alpha = 0.14f),
        shape = RoundedCornerShape(6.dp)
    ) {
        Text(
            text = label,
            color = tint,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun SlashCommandRow(
    item: SlashCommandItem,
    onInsert: () -> Unit,
    onSendNow: () -> Unit
) {
    val s = LocalDeckStrings.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onInsert)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = item.command,
                    color = DeckColors.AccentBlue,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                SlashCategoryBadge(category = item.category)
            }
            if (item.description.isNotBlank()) {
                Text(
                    text = item.description,
                    color = DeckColors.TextSecondary,
                    fontSize = 11.5.sp,
                    lineHeight = 15.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        IconButton(
            onClick = onSendNow,
            modifier = Modifier.size(32.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Send,
                contentDescription = s.slashCommandSendDesc,
                tint = DeckColors.AccentBlue,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

/**
 * 入力欄が / で始まるときに入力バー直上へ表示する絞り込み候補カード。
 */
@Composable
fun SlashCommandInlineSuggestions(
    query: String,
    commands: List<SlashCommandItem>,
    onInsertCommand: (SlashCommandItem) -> Unit,
    onSendCommand: (SlashCommandItem) -> Unit
) {
    val s = LocalDeckStrings.current
    val resolved = remember(commands, s) { resolveSlashCommands(commands, s) }
    val filtered = remember(query, resolved) {
        val needle = query.trim().lowercase()
        resolved
            .filter {
                it.command.lowercase().startsWith(needle) ||
                    it.command.lowercase().contains(needle.removePrefix("/")) ||
                    it.description.lowercase().contains(needle.removePrefix("/"))
            }
            .take(5)
    }

    if (filtered.isEmpty()) return

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = DeckColors.Surface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, DeckColors.AccentBlue.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
        ) {
            filtered.forEachIndexed { idx, item ->
                if (idx > 0) {
                    HorizontalDivider(color = DeckColors.BorderMuted)
                }
                SlashCommandRow(
                    item = item,
                    onInsert = { onInsertCommand(item) },
                    onSendNow = { onSendCommand(item) }
                )
            }
        }
    }
}

/**
 * 検索バー付きで全スラッシュコマンドと説明を一覧表示するダイアログ。
 */
@Composable
fun SlashCommandBrowserDialog(
    commands: List<SlashCommandItem>,
    onInsertCommand: (SlashCommandItem) -> Unit,
    onSendCommand: (SlashCommandItem) -> Unit,
    onDismiss: () -> Unit
) {
    val s = LocalDeckStrings.current
    val resolved = remember(commands, s) { resolveSlashCommands(commands, s) }
    var searchQuery by remember { mutableStateOf("") }

    val filtered = remember(searchQuery, resolved) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) {
            resolved
        } else {
            resolved.filter {
                it.command.lowercase().contains(q) || it.description.lowercase().contains(q)
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DeckColors.Surface,
        titleContentColor = DeckColors.TextPrimary,
        textContentColor = DeckColors.TextPrimary,
        title = {
            Text(
                text = s.slashCommandsTitle,
                fontWeight = FontWeight.SemiBold,
                fontSize = 17.sp
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            text = s.slashCommandsSearchHint,
                            color = DeckColors.TextSecondary,
                            fontSize = 12.5.sp
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = DeckColors.TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = DeckColors.TextPrimary,
                        unfocusedTextColor = DeckColors.TextPrimary,
                        focusedContainerColor = DeckColors.SurfaceElevated,
                        unfocusedContainerColor = DeckColors.SurfaceElevated,
                        focusedBorderColor = DeckColors.AccentBlue,
                        unfocusedBorderColor = DeckColors.BorderMuted
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                if (filtered.isEmpty()) {
                    Text(
                        text = s.slashCommandsEmpty,
                        color = DeckColors.TextSecondary,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        filtered.forEachIndexed { idx, item ->
                            if (idx > 0) {
                                HorizontalDivider(color = DeckColors.BorderMuted)
                            }
                            SlashCommandRow(
                                item = item,
                                onInsert = {
                                    onInsertCommand(item)
                                    onDismiss()
                                },
                                onSendNow = {
                                    onSendCommand(item)
                                    onDismiss()
                                }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = s.closeButton, color = DeckColors.AccentBlue)
            }
        }
    )
}
