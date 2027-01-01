package top.yukonga.miuix.kmp.icon

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.ui.graphics.vector.ImageVector

object MiuixIcons {
    object Useful {
        val Back: ImageVector get() = Icons.AutoMirrored.Outlined.ArrowBack
        val Confirm: ImageVector get() = Icons.Outlined.Check
        val Cancel: ImageVector get() = Icons.Outlined.Close
        val Info: ImageVector get() = Icons.Outlined.Info
        val More: ImageVector get() = Icons.Outlined.MoreVert
        val Refresh: ImageVector get() = Icons.Outlined.Refresh
        val Search: ImageVector get() = Icons.Outlined.Search
        val SelectAll: ImageVector get() = Icons.Outlined.SelectAll
        val Settings: ImageVector get() = Icons.Outlined.Settings
        val Pause: ImageVector get() = Icons.Outlined.Pause
        val Play: ImageVector get() = Icons.Outlined.PlayArrow
        val Order: ImageVector get() = Icons.Outlined.SwapVert
    }

    object Basic {
        val ArrowRight: ImageVector get() = Icons.AutoMirrored.Outlined.ArrowForward
        val ArrowUpDown: ImageVector get() = Icons.Outlined.SwapVert
    }
}
