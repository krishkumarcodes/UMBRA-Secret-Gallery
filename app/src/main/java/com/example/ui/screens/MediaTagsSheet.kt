package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.data.db.MediaItem
import com.example.data.vault.TagRules
import com.example.ui.components.AppChip
import com.example.ui.components.AppSurface
import com.example.ui.components.LocalOverlayController
import com.example.ui.components.OverlayBottomSheet
import com.example.ui.components.PhIcon
import com.example.ui.components.UmbraIcons
import com.example.ui.theme.LocalUmbraTheme
import com.example.ui.theme.UmbraTextStyles

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MediaTagsSheet(
    item: MediaItem,
    allExistingTags: List<String>,
    topTagNames: List<String>,
    onUpdateTags: (Long, List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val theme = LocalUmbraTheme.current
    val overlay = LocalOverlayController.current
    var tags by remember(item.id, item.tags) { mutableStateOf(TagRules.parseTags(item.tags)) }
    var input by remember { mutableStateOf("") }

    fun addTag(raw: String) {
        val clean = TagRules.normalizeTag(raw)
        if (clean.isEmpty()) return
        if (clean in tags) {
            input = ""
            return
        }
        if (tags.size >= TagRules.MAX_TAGS_PER_ITEM) {
            overlay.showSnackbar("Maximum ${TagRules.MAX_TAGS_PER_ITEM} tags per item")
            return
        }
        val next = tags + clean
        tags = next
        input = ""
        onUpdateTags(item.id, next)
    }

    fun removeTag(tag: String) {
        val next = tags.filterNot { it == tag }
        tags = next
        onUpdateTags(item.id, next)
    }

    val normalizedQuery = TagRules.normalizeTag(input)
    val autocompleteSuggestions = remember(normalizedQuery, allExistingTags, tags) {
        if (normalizedQuery.isEmpty()) emptyList()
        else allExistingTags.filter { it.contains(normalizedQuery) && it !in tags }.take(6)
    }
    val popularSuggestions = remember(topTagNames, allExistingTags, tags) {
        val base = topTagNames.ifEmpty { allExistingTags }
        base.filter { it !in tags }.take(8)
    }

    OverlayBottomSheet(
        key = "media_tags_${item.id}",
        onDismiss = onDismiss,
        footer = {
            AppSurface(
                shape = CircleShape,
                colorOverride = theme.accent,
                borderColorOverride = theme.accent,
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text(
                    text = "Done",
                    style = UmbraTextStyles.BodyLSemiBold,
                    color = theme.onAccent,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Tags", style = UmbraTextStyles.TitleL, color = theme.textPrimary)
            Text(
                text = "${tags.size} / ${TagRules.MAX_TAGS_PER_ITEM}",
                style = UmbraTextStyles.NumeralsTabularM,
                color = theme.textSecondary
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { if (it.length <= TagRules.MAX_TAG_LENGTH) input = it },
                placeholder = { Text("Add tag (max 24 chars)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { addTag(input) }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = theme.textPrimary,
                    unfocusedTextColor = theme.textPrimary,
                    focusedBorderColor = theme.accent,
                    unfocusedBorderColor = theme.hairline,
                    focusedPlaceholderColor = theme.textTertiary,
                    unfocusedPlaceholderColor = theme.textTertiary
                ),
                modifier = Modifier.weight(1f)
            )
            AppSurface(
                shape = CircleShape,
                colorOverride = if (normalizedQuery.isNotEmpty()) theme.accent else theme.surfaceRaised,
                borderColorOverride = if (normalizedQuery.isNotEmpty()) theme.accent else theme.hairline,
                onClick = { addTag(input) },
                modifier = Modifier.height(48.dp)
            ) {
                Text(
                    text = "Add",
                    style = UmbraTextStyles.BodyM,
                    fontWeight = FontWeight.SemiBold,
                    color = if (normalizedQuery.isNotEmpty()) theme.onAccent else theme.textSecondary,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 18.dp)
                )
            }
        }

        if (autocompleteSuggestions.isNotEmpty()) {
            Text("Matching tags", style = UmbraTextStyles.Caption, color = theme.textSecondary)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(autocompleteSuggestions, key = { it }) { sug ->
                    AppChip(
                        label = sug,
                        selected = false,
                        onClick = { addTag(sug) }
                    )
                }
            }
        }

        Text("Current tags", style = UmbraTextStyles.Caption, color = theme.textSecondary)
        if (tags.isEmpty()) {
            Text(
                text = "No tags yet",
                style = UmbraTextStyles.BodyM,
                color = theme.textTertiary
            )
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                tags.forEach { tag ->
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .clickable { removeTag(tag) },
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            modifier = Modifier
                                .background(theme.surfaceRaised, CircleShape)
                                .border(1.dp, theme.hairline, CircleShape)
                                .padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (TagRules.isSmartTag(tag)) {
                                PhIcon(
                                    resId = UmbraIcons.Sparkle,
                                    contentDescription = "Smart tag",
                                    tint = theme.textSecondary,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                            Text(
                                text = tag,
                                style = UmbraTextStyles.BodyM,
                                color = theme.textPrimary
                            )
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(theme.hairline),
                                contentAlignment = Alignment.Center
                            ) {
                                PhIcon(
                                    resId = UmbraIcons.Close,
                                    contentDescription = "Remove $tag",
                                    tint = theme.textSecondary,
                                    modifier = Modifier.size(11.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        if (popularSuggestions.isNotEmpty()) {
            Text("Most used", style = UmbraTextStyles.Caption, color = theme.textSecondary)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                popularSuggestions.forEach { sug ->
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .clickable { addTag(sug) },
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            modifier = Modifier
                                .background(theme.surfaceRaised, CircleShape)
                                .border(1.dp, theme.hairline, CircleShape)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PhIcon(
                                resId = UmbraIcons.Plus,
                                contentDescription = null,
                                tint = theme.textSecondary,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = sug,
                                style = UmbraTextStyles.BodyM,
                                color = theme.textPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}
