package com.lightweight.xueer.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lightweight.xueer.ui.theme.BrandConfig
import com.lightweight.xueer.ui.theme.SeriesDimens
import com.lightweight.xueer.ui.theme.SeriesShapes
import com.lightweight.xueer.ui.theme.SeriesTheme
import kotlinx.coroutines.delay

/**
 * 無印印章風啟動畫面覆蓋層（與再題 ZAITI 同款動畫節奏）。
 */
@Composable
fun SeriesSplashOverlay(
    visible: Boolean,
    stampChar: String = BrandConfig.STAMP_CHAR,
    appNameZh: String = BrandConfig.APP_NAME_ZH,
    tagline: String = BrandConfig.TAGLINE,
    onFinished: () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        exit = fadeOut(animationSpec = tween(380))
    ) {
        val colors = SeriesTheme.colors
        val borderProgress = remember { Animatable(0f) }
        val contentAlpha = remember { Animatable(0f) }

        LaunchedEffect(Unit) {
            borderProgress.animateTo(1f, tween(480, easing = FastOutSlowInEasing))
            contentAlpha.animateTo(1f, tween(340))
            delay(550)
            onFinished()
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.paperBg),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(modifier = Modifier.size(72.dp), contentAlignment = Alignment.Center) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val r = 12.dp.toPx()
                        drawRoundRect(
                            color = colors.accent.copy(alpha = borderProgress.value),
                            cornerRadius = CornerRadius(r, r),
                            style = Stroke(width = 2.5.dp.toPx())
                        )
                    }
                    Text(
                        text = stampChar,
                        color = colors.accent,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.alpha(contentAlpha.value)
                    )
                }
                Spacer(modifier = Modifier.height(18.dp))
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.alpha(contentAlpha.value)
                ) {
                    Text(
                        text = appNameZh,
                        color = colors.inkPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 4.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = tagline,
                        color = colors.inkMuted,
                        fontSize = 11.sp,
                        letterSpacing = 1.4.sp
                    )
                }
            }
        }
    }
}

/**
 * 頂部品牌標頭：左側方形印章 + 中文名 + 英文副標；右側可放入自訂膠囊與狀態標籤。
 */
@Composable
fun SeriesHeader(
    stampChar: String = BrandConfig.STAMP_CHAR,
    appNameZh: String = BrandConfig.APP_NAME_ZH,
    appNameEn: String = BrandConfig.APP_NAME_EN,
    trailing: @Composable RowScope.() -> Unit = {}
) {
    val colors = SeriesTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .border(1.5.dp, colors.accent, SeriesShapes.HeaderStamp)
                    .background(colors.paperBg, SeriesShapes.HeaderStamp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stampChar,
                    color = colors.accent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = appNameZh,
                color = colors.inkPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 1.sp
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = appNameEn,
                color = colors.inkMuted,
                fontSize = 10.sp,
                letterSpacing = 1.5.sp
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            content = trailing
        )
    }
}

/**
 * 標頭右側可點擊小按鈕（例如設定、AI、主題切換）。
 */
@Composable
fun SeriesHeaderPill(
    label: String,
    icon: ImageVector? = null,
    active: Boolean = false,
    onClick: () -> Unit
) {
    val colors = SeriesTheme.colors
    Row(
        modifier = Modifier
            .background(
                if (active) colors.accentSoft else colors.softSurface,
                SeriesShapes.Badge
            )
            .border(
                SeriesDimens.HairlineWidth,
                if (active) colors.accent.copy(alpha = 0.25f) else colors.hairline,
                SeriesShapes.Badge
            )
            .clickable { onClick() }
            .padding(horizontal = 7.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) colors.accent else colors.inkSecondary,
                modifier = Modifier.size(13.dp)
            )
            Spacer(modifier = Modifier.width(3.dp))
        }
        Text(
            text = label,
            color = if (active) colors.accent else colors.inkSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

/**
 * 標頭右側狀態數字徽章（例如「待處理 3」/「已清空」）。
 */
@Composable
fun SeriesStatusBadge(
    text: String,
    highlighted: Boolean = false
) {
    val colors = SeriesTheme.colors
    Box(
        modifier = Modifier
            .background(
                if (highlighted) colors.accentSoft else colors.softSurface,
                SeriesShapes.Badge
            )
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            color = if (highlighted) colors.accent else colors.inkSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

/**
 * 細線格狀分頁切換列（2~4 個分頁皆適用）。
 */
@Composable
fun SeriesTabSwitcher(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    val colors = SeriesTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .border(SeriesDimens.HairlineWidth, colors.hairline, SeriesShapes.TabContainer)
            .background(colors.cardBg, SeriesShapes.TabContainer)
    ) {
        tabs.forEachIndexed { idx, label ->
            val selected = selectedIndex == idx
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(SeriesDimens.TabHeight)
                    .background(if (selected) colors.paperBg else colors.cardBg)
                    .clickable { onSelect(idx) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    color = if (selected) colors.accent else colors.inkSecondary,
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (selected) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(colors.accent)
                    )
                }
            }
            if (idx < tabs.lastIndex) {
                Box(
                    modifier = Modifier
                        .width(SeriesDimens.HairlineWidth)
                        .height(SeriesDimens.TabHeight)
                        .background(colors.hairline)
                )
            }
        }
    }
}

/**
 * 輕量提示橫幅（位於分頁下方）。
 */
@Composable
fun SeriesStatusBanner(
    message: String,
    modifier: Modifier = Modifier
) {
    val colors = SeriesTheme.colors
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.accentSoft, SeriesShapes.Badge)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(text = message, color = colors.accent, fontSize = 12.sp)
    }
}

/**
 * 搜尋輸入欄。
 */
@Composable
fun SeriesSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String = "搜尋關鍵字…",
    modifier: Modifier = Modifier
) {
    val colors = SeriesTheme.colors
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(placeholder, fontSize = 13.sp) },
        leadingIcon = {
            Icon(Icons.Outlined.Search, contentDescription = null, tint = colors.inkMuted)
        },
        singleLine = true,
        modifier = modifier.fillMaxWidth()
    )
}

/**
 * 橫向捲動分類篩選列。
 */
@Composable
fun <T> SeriesFilterChipRow(
    items: List<T>,
    selectedItem: T?,
    labelOf: (T) -> String,
    onSelect: (T?) -> Unit,
    allLabel: String? = "全部"
) {
    val colors = SeriesTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (allLabel != null) {
            FilterChip(
                selected = selectedItem == null,
                onClick = { onSelect(null) },
                label = { Text(allLabel, fontSize = 11.sp) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = colors.accentSoft,
                    selectedLabelColor = colors.accent
                )
            )
        }
        items.forEach { item ->
            FilterChip(
                selected = selectedItem == item,
                onClick = { onSelect(if (selectedItem == item && allLabel != null) null else item) },
                label = { Text(labelOf(item), fontSize = 11.sp) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = colors.accentSoft,
                    selectedLabelColor = colors.accent
                )
            )
        }
    }
}

/**
 * 微型分類標籤（2dp 圓角、淡色底 + 主色字）。
 */
@Composable
fun SeriesTag(
    text: String,
    modifier: Modifier = Modifier
) {
    val colors = SeriesTheme.colors
    Box(
        modifier = modifier
            .background(colors.accentSoft, SeriesShapes.MicroTag)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            color = colors.accent,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

/**
 * 細線列表卡片（左方支援縮圖/圖示框，右方顯示標籤、狀態文字、標題與副標）。
 */
@Composable
fun SeriesListCard(
    title: String,
    tag: String,
    metaText: String,
    subtitle: String = "",
    highlightMeta: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    val colors = SeriesTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.cardBg, SeriesShapes.Card)
            .border(SeriesDimens.HairlineWidth, colors.hairline, SeriesShapes.Card)
            .clickable { onClick() }
            .padding(SeriesDimens.CompactCardPadding),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leading != null) {
            leading()
            Spacer(modifier = Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SeriesTag(text = tag)
                Text(
                    text = metaText,
                    color = if (highlightMeta) colors.accent else colors.inkMuted,
                    fontSize = 10.sp
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = title,
                color = colors.inkPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = colors.inkSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * 段落內容卡片（詳情頁、設定區塊或資訊模組專用）。
 */
@Composable
fun SeriesSectionCard(
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = SeriesTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.cardBg, SeriesShapes.Card)
            .border(SeriesDimens.HairlineWidth, colors.hairline, SeriesShapes.Card)
            .padding(SeriesDimens.CardPadding),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                }
                Text(
                    text = title,
                    color = colors.accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.5.sp
                )
            }
            trailing?.invoke()
        }
        content()
    }
}

/**
 * 卡片內的重點提示區塊（淡主色底或紙張底）。
 */
@Composable
fun SeriesCalloutBox(
    text: String,
    emphasized: Boolean = true,
    modifier: Modifier = Modifier
) {
    val colors = SeriesTheme.colors
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                if (emphasized) colors.accentSoft else colors.paperBg,
                SeriesShapes.Badge
            )
            .padding(10.dp)
    ) {
        Text(
            text = text,
            color = if (emphasized) colors.accent else colors.inkSecondary,
            fontSize = 13.sp,
            lineHeight = 20.sp
        )
    }
}

/**
 * 可折疊卡片（例如詳情頁底部的進階資訊或附圖區）。
 */
@Composable
fun SeriesCollapsibleCard(
    collapsedTitle: String,
    expandedTitle: String,
    icon: ImageVector? = null,
    initiallyExpanded: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = SeriesTheme.colors
    var expanded by remember { mutableStateOf(initiallyExpanded) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.cardBg, SeriesShapes.Card)
            .border(SeriesDimens.HairlineWidth, colors.hairline, SeriesShapes.Card)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = colors.inkSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = if (expanded) expandedTitle else collapsedTitle,
                    color = colors.inkPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            Icon(
                imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = null,
                tint = colors.inkSecondary
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(),
            exit = shrinkVertically()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                content = content
            )
        }
    }
}

/**
 * 細線參數調整卡片（放一至多個 Slider）。
 */
@Composable
fun SeriesSliderCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = SeriesTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.cardBg, SeriesShapes.Card)
            .border(SeriesDimens.HairlineWidth, colors.hairline, SeriesShapes.Card)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        content = content
    )
}

@Composable
fun SeriesSliderItem(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit
) {
    val colors = SeriesTheme.colors
    Text(
        text = "$label (${(value * 100).toInt()}%)",
        color = colors.inkSecondary,
        fontSize = 11.sp
    )
    Slider(
        value = value,
        onValueChange = onValueChange,
        colors = SliderDefaults.colors(
            thumbColor = colors.accent,
            activeTrackColor = colors.accent
        )
    )
}

/**
 * 主按鈕（實心主色、4dp 圓角、48dp 高）。
 */
@Composable
fun SeriesPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true
) {
    val colors = SeriesTheme.colors
    Button(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
        shape = SeriesShapes.Button,
        modifier = modifier
            .fillMaxWidth()
            .height(SeriesDimens.ButtonHeight)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(text = text, color = Color.White, fontSize = 14.sp)
    }
}

/**
 * 次按鈕（細線框、白底或透明底、可切換主色框或中性細線框）。
 */
@Composable
fun SeriesOutlinedButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    accentBorder: Boolean = false,
    enabled: Boolean = true
) {
    val colors = SeriesTheme.colors
    val contentColor = if (accentBorder) colors.accent else colors.inkPrimary
    val borderColor = if (accentBorder) colors.accent else colors.hairline

    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = SeriesShapes.Button,
        border = BorderStroke(SeriesDimens.HairlineWidth, borderColor),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        modifier = modifier
            .fillMaxWidth()
            .height(SeriesDimens.ButtonHeight)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            color = contentColor,
            fontSize = 14.sp,
            fontWeight = if (accentBorder) FontWeight.Medium else FontWeight.Normal
        )
    }
}

/**
 * 極簡空狀態／完成狀態。
 */
@Composable
fun SeriesEmptyState(
    title: String,
    subtitle: String,
    icon: ImageVector? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val colors = SeriesTheme.colors
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(48.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))
            }
            Text(
                text = title,
                color = colors.inkPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subtitle,
                color = colors.inkMuted,
                fontSize = 12.sp
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    onClick = onAction,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                    shape = SeriesShapes.CompactButton
                ) {
                    Text(actionLabel, color = Color.White, fontSize = 13.sp)
                }
            }
        }
    }
}

