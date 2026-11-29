package com.shsakib.miu.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.SentimentSatisfied
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Umbrella
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbCloudy
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Premium icon set for Miu (no emojis). */
object MiuIcons {
    val mosque: ImageVector by lazy {
        ImageVector.Builder("mosque", 24.dp, 24.dp, 24f, 24f).addPath(
            pathData = addPathNodes(
                "M12,1.5C12.7,2.9 14.2,3.3 14.3,4.9C17.2,5.8 19.2,8.3 19.2,11.2V12H4.8V11.2C4.8,8.3 6.8,5.8 9.7,4.9C9.8,3.3 11.3,2.9 12,1.5Z" +
                    "M5,13.3H19V21.5H14.4V17.6A2.4,2.4 0 0 0 9.6,17.6V21.5H5Z" +
                    "M1.6,8.5L2.6,6.8L3.6,8.5V21.5H1.6Z M20.4,8.5L21.4,6.8L22.4,8.5V21.5H20.4Z"
            ),
            fill = SolidColor(Color.Black),
        ).build()
    }

    fun habit(key: String): ImageVector = when (key) {
        "water", "💧" -> Icons.Rounded.WaterDrop
        "book", "📚" -> Icons.AutoMirrored.Rounded.MenuBook
        "prayer", "🕌" -> mosque
        "run", "🏃" -> Icons.AutoMirrored.Rounded.DirectionsRun
        "calm" -> Icons.Rounded.SelfImprovement
        "heart" -> Icons.Rounded.Favorite
        "idea" -> Icons.Rounded.Lightbulb
        else -> Icons.Rounded.Star
    }

    fun weather(code: Int): ImageVector = when (code) {
        0 -> Icons.Rounded.WbSunny
        1, 2 -> Icons.Rounded.WbCloudy
        3, 45, 48 -> Icons.Rounded.Cloud
        in 95..99 -> Icons.Rounded.Bolt
        in 51..67, in 80..82 -> Icons.Rounded.Umbrella
        else -> Icons.Rounded.WbCloudy
    }

    /** For the little action notes in the chat ("note::…"). */
    fun action(key: String): ImageVector = when (key) {
        "note" -> Icons.Rounded.EditNote
        "task", "done" -> Icons.Rounded.TaskAlt
        "habit" -> Icons.Rounded.LocalFireDepartment
        "countdown" -> Icons.Rounded.HourglassTop
        "focus" -> Icons.Rounded.Timer
        "memory" -> Icons.Rounded.Lightbulb
        "alarm" -> Icons.Rounded.Alarm
        "open" -> Icons.Rounded.Apps
        "call" -> Icons.Rounded.Call
        "chat" -> Icons.Rounded.Forum
        "music" -> Icons.Rounded.MusicNote
        "torch" -> Icons.Rounded.FlashlightOn
        "volume" -> Icons.AutoMirrored.Rounded.VolumeUp
        "money" -> Icons.Rounded.Payments
        "cake" -> Icons.Rounded.Cake
        "project" -> Icons.Rounded.Movie
        "routine" -> Icons.Rounded.School
        "mood" -> Icons.Rounded.SentimentSatisfied
        else -> Icons.Rounded.Notifications
    }
}

/** A rounded, softly-glowing tile with an icon — used everywhere instead of emojis. */
@Composable
fun IconTile(icon: ImageVector, tint: Color = C.cyan, size: Dp = 42.dp, iconSize: Dp = 22.dp, radius: Dp = 14.dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(radius))
            .background(Brush.linearGradient(listOf(tint.copy(alpha = 0.26f), tint.copy(alpha = 0.08f))))
            .border(1.dp, tint.copy(alpha = 0.28f), RoundedCornerShape(radius)),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = tint, modifier = Modifier.size(iconSize)) }
}
