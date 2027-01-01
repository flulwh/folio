package top.yukonga.miuix.kmp.extra

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.DropdownMenuHost
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TitleTint
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun SuperArrow(
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    rightText: String? = null,
    titleColor: TitleTint? = null,
    summaryColor: TitleTint? = null,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    BasicComponent(
        title = title,
        modifier = modifier,
        summary = summary,
        titleColor = titleColor ?: top.yukonga.miuix.kmp.basic.BasicComponentDefaults.titleColor(),
        summaryColor = summaryColor ?: top.yukonga.miuix.kmp.basic.BasicComponentDefaults.summaryColor(),
        enabled = enabled,
        onClick = onClick,
        rightActions = {
            if (!rightText.isNullOrBlank()) {
                Text(
                    text = rightText,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    style = MiuixTheme.textStyles.body2,
                )
            }
            Icon(
                imageVector = MiuixIcons.Basic.ArrowRight,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
            )
        },
    )
}

@Composable
fun SuperSwitch(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    enabled: Boolean = true,
) {
    BasicComponent(
        title = title,
        modifier = modifier,
        summary = summary,
        enabled = enabled,
        onClick = { if (enabled) onCheckedChange(!checked) },
        rightActions = {
            Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
        },
    )
}

@Composable
fun SuperDropdown(
    items: List<String>,
    selectedIndex: Int,
    title: String,
    onSelectedIndexChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        BasicComponent(
            title = title,
            summary = summary ?: items.getOrNull(selectedIndex),
            onClick = { open = true },
            rightActions = {
                Text(
                    text = items.getOrNull(selectedIndex).orEmpty(),
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    style = MiuixTheme.textStyles.body2,
                )
            },
        )
        DropdownMenuHost(
            expanded = open,
            onDismiss = { open = false },
            items = items,
            selectedIndex = selectedIndex,
            onSelect = {
                onSelectedIndexChange(it)
                open = false
            },
        )
    }
}
