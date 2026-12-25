package ani.dantotsu.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ani.dantotsu.ui.design.ZettaGlassBackdrop
import ani.dantotsu.ui.design.ZettaGlassStyle
import ani.dantotsu.ui.design.ZettaGlassSurface
import ani.dantotsu.ui.design.ZettaTokens
import ani.dantotsu.ui.navigation.MainTab

/**
 * Floating pill bottom navigation bar with 4 items: Home, Search, Library, Settings.
 *
 * Features a spring-animated active capsule, safe navigation bar insets, optional
 * compact (icon-only on scroll) mode, and Zetta's floating glass primitive.
 */
@Composable
fun ZettaBottomNavBar(
    selectedTab: MainTab,
    onTabSelected: (MainTab) -> Unit,
    modifier: Modifier = Modifier,
    tabs: List<MainTab> = MainTab.ordered,
    compact: Boolean = false,
    backdrop: ZettaGlassBackdrop? = null,
) {
    val safeTabs = remember(tabs) { tabs.ifEmpty { MainTab.ordered } }
    val selectedIndex = safeTabs.indexOf(selectedTab).coerceAtLeast(0)

    val containerHeight by animateDpAsState(
        targetValue = if (compact) 54.dp else ZettaTokens.Spacing.NavBarHeight,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = ZettaTokens.Motion.NavCapsuleStiffness,
        ),
        label = "zetta_nav_height",
    )

    val horizontalPadding = 4.dp
    val verticalPadding = 6.dp
    val activeWeight = 1.45f
    val inactiveWeight = 0.85f

    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(
                horizontal = ZettaTokens.Spacing.Md,
                vertical = ZettaTokens.Spacing.NavBarBottomPadding,
            ),
        contentAlignment = Alignment.Center,
    ) {
        ZettaGlassSurface(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .height(containerHeight),
            style = ZettaGlassStyle(
                shape = ZettaTokens.Shapes.Pill,
                fillAlpha = ZettaTokens.Glass.DefaultFillAlpha,
                borderWidth = ZettaTokens.Glass.BorderWidth,
                elevation = 10.dp,
            ),
            backdrop = backdrop,
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = horizontalPadding, vertical = verticalPadding),
            ) {
                val totalWeight = if (compact || safeTabs.size <= 1) {
                    safeTabs.size.toFloat()
                } else {
                    activeWeight + inactiveWeight * (safeTabs.size - 1)
                }
                val unitWidth = maxWidth / totalWeight
                val targetCapsuleWidth = if (compact) unitWidth else unitWidth * activeWeight
                val targetCapsuleOffset = if (compact) {
                    unitWidth * selectedIndex
                } else {
                    unitWidth * inactiveWeight * selectedIndex
                }
                val capsuleWidth by animateDpAsState(
                    targetValue = targetCapsuleWidth,
                    animationSpec = spring(
                        dampingRatio = ZettaTokens.Motion.NavCapsuleDampingRatio,
                        stiffness = ZettaTokens.Motion.NavCapsuleStiffness,
                    ),
                    label = "zetta_nav_capsule_width",
                )
                val capsuleOffset by animateDpAsState(
                    targetValue = targetCapsuleOffset,
                    animationSpec = spring(
                        dampingRatio = ZettaTokens.Motion.NavCapsuleDampingRatio,
                        stiffness = ZettaTokens.Motion.NavCapsuleStiffness,
                    ),
                    label = "zetta_nav_capsule_offset",
                )

                // Active sliding pill capsule
                Box(
                    modifier = Modifier
                        .offset(x = capsuleOffset)
                        .width(capsuleWidth)
                        .fillMaxHeight()
                        .clip(ZettaTokens.Shapes.Pill)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)),
                )

                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    safeTabs.forEach { tab ->
                        val isSelected = tab == selectedTab
                        val itemWeight = if (compact) 1f else if (isSelected) activeWeight else inactiveWeight
                        ZettaNavBarItem(
                            tab = tab,
                            selected = isSelected,
                            compact = compact,
                            onClick = { onTabSelected(tab) },
                            modifier = Modifier
                                .weight(itemWeight)
                                .fillMaxHeight(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ZettaNavBarItem(
    tab: MainTab,
    selected: Boolean,
    compact: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(durationMillis = ZettaTokens.Motion.FastMs),
        label = "zetta_nav_item_color",
    )

    val interactionSource = remember { MutableInteractionSource() }

    Row(
        modifier = modifier
            .clip(ZettaTokens.Shapes.Pill)
            .semantics {
                this.selected = selected
                this.contentDescription = tab.label
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(id = tab.iconRes),
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(20.dp),
        )
        AnimatedVisibility(
            visible = selected && !compact,
            enter = fadeIn(tween(ZettaTokens.Motion.FastMs)) +
                expandHorizontally(
                    animationSpec = spring(
                        dampingRatio = ZettaTokens.Motion.NavCapsuleDampingRatio,
                        stiffness = ZettaTokens.Motion.NavCapsuleStiffness,
                    ),
                ),
            exit = fadeOut(tween(100)) +
                shrinkHorizontally(tween(ZettaTokens.Motion.FastMs)),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = tab.label,
                    color = contentColor,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip,
                )
            }
        }
    }
}
