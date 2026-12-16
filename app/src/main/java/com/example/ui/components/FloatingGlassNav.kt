package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalUmbraTheme
import com.example.ui.theme.UmbraTextStyles

enum class UmbraTab(val label: String, val routeTag: String) {
    HOME("Home", "tab_home"),
    GALLERY("Gallery", "tab_gallery"),
    ALBUMS("Albums", "tab_albums"),
    VAULT("Vault", "tab_vault")
}

@Composable
fun FloatingGlassNav(
    currentTab: UmbraTab,
    visible: Boolean,
    onSelectTab: (UmbraTab) -> Unit,
    onImportClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalUmbraTheme.current
    val haptics = LocalUmbraHaptics.current

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .displayCutoutPadding()
            .padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        val visDur = if (theme.reduceMotion) 0 else 180
        AnimatedVisibility(
            visible = visible,
            enter = slideInVertically(tween(visDur, easing = FastOutSlowInEasing)) { it * 2 } + fadeIn(tween(visDur)),
            exit = slideOutVertically(tween(visDur, easing = FastOutSlowInEasing)) { it * 2 } + fadeOut(tween(visDur))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlassSurface(
                    shape = RoundedCornerShape(32.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(64.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight()
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        UmbraTab.entries.forEach { tab ->
                            val selected = tab == currentTab
                            val slotWeight by animateFloatAsState(
                                targetValue = if (selected) 1.75f else 1f,
                                animationSpec = if (theme.reduceMotion) {
                                    tween(0)
                                } else {
                                    spring(
                                        dampingRatio = 0.82f,
                                        stiffness = Spring.StiffnessMedium
                                    )
                                },
                                label = "nav_slot_${tab.name}"
                            )
                            val iconRes = when (tab) {
                                UmbraTab.HOME -> if (selected) UmbraIcons.HouseDuotone else UmbraIcons.House
                                UmbraTab.GALLERY -> if (selected) UmbraIcons.ImagesDuotone else UmbraIcons.Images
                                UmbraTab.ALBUMS -> if (selected) UmbraIcons.StackDuotone else UmbraIcons.Stack
                                UmbraTab.VAULT -> if (selected) UmbraIcons.ShieldCheckDuotone else UmbraIcons.ShieldCheck
                            }

                            Box(
                                modifier = Modifier
                                    .weight(slotWeight)
                                    .fillMaxHeight()
                                    .testTag(tab.routeTag)
                                    .clip(CircleShape)
                                    .background(if (selected) theme.accent else Color.Transparent)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = {
                                            haptics.tick()
                                            onSelectTab(tab)
                                        }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(horizontal = if (selected) 10.dp else 4.dp)
                                ) {
                                    PhIcon(
                                        resId = iconRes,
                                        contentDescription = tab.label,
                                        tint = if (selected) theme.onAccent else theme.textSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    if (selected) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = tab.label,
                                            style = UmbraTextStyles.Caption,
                                            fontWeight = FontWeight.SemiBold,
                                            color = theme.onAccent,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                GlassSurface(
                    shape = CircleShape,
                    borderColorOverride = theme.textPrimary.copy(alpha = 0.45f),
                    onClick = onImportClick,
                    modifier = Modifier
                        .size(64.dp)
                        .testTag("fab_import")
                ) {
                    PhIcon(
                        resId = UmbraIcons.Plus,
                        contentDescription = "Import media",
                        tint = theme.textPrimary,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(28.dp)
                    )
                }
            }
        }
    }
}
