package moe.shizuku.manager.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import moe.shizuku.manager.ui.theme.LocalAmoledTheme
import moe.shizuku.manager.ui.theme.LocalIsDarkTheme
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Translucent liquid-glass single-choice row used inside [CenteredAppDialog] choice lists.
 */
@Composable
fun ChoiceRow(
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
    supporting: String? = null,
    leading: (@Composable () -> Unit)? = null
) {
    val effectiveDark = LocalIsDarkTheme.current || LocalAmoledTheme.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(14.dp)
    val bgColor = if (selected) {
        primaryColor.copy(alpha = if (effectiveDark) 0.20f else 0.12f)
    } else {
        Color.Transparent
    }
    val borderColor = if (selected) {
        primaryColor.copy(alpha = if (effectiveDark) 0.45f else 0.28f)
    } else {
        Color.Transparent
    }
    val contentColor = if (selected) primaryColor else MiuixTheme.colorScheme.onSurface
    val subColor = if (selected) primaryColor.copy(alpha = 0.85f) else MiuixTheme.colorScheme.onSurfaceVariantSummary

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .background(bgColor)
            .border(1.dp, borderColor, shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
            colors = RadioButtonDefaults.colors(
                selectedColor = primaryColor,
                unselectedColor = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
        )
        Spacer(modifier = Modifier.width(12.dp))
        if (leading != null) {
            leading()
            Spacer(modifier = Modifier.width(12.dp))
        }
        Column {
            Text(
                text = label,
                fontSize = 14.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = contentColor
            )
            if (supporting != null) {
                Text(
                    text = supporting,
                    fontSize = 12.sp,
                    color = subColor
                )
            }
        }
    }
}
