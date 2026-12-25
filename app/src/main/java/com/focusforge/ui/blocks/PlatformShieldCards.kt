package com.focusforge.ui.blocks

import com.focusforge.ui.components.tactile
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.rotate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.focusforge.domain.model.ChallengeDifficulty
import com.focusforge.domain.model.MathOperation
import com.focusforge.domain.model.UnlockChallenge

internal val PlatformPackages = setOf(
    "com.instagram.android",
    "com.google.android.youtube",
    "com.snapchat.android",
    "com.facebook.katana",
    "com.twitter.android",
    "com.reddit.frontpage"
)

@Composable
internal fun PlatformCustomWallLink(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        horizontalArrangement = Arrangement.End
    ) {
        TextButton(onClick = onClick) {
            Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Custom Challenge / Time Budget")
        }
    }
}

@Composable
internal fun PlatformShieldCard(
    title: String,
    badgeText: String,
    badgeColor: Color,
    activeCount: Int,
    initiallyExpanded: Boolean,
    packageId: String,
    targets: Set<com.focusforge.domain.model.FeatureTarget>,
    full: Boolean,
    content: @Composable ColumnScope.() -> Unit
) {
    var expanded by remember { mutableStateOf(initiallyExpanded) }

    val turn by animateFloatAsState(if (expanded) 180f else 0f, label = "Expand")
    Surface(color = if (activeCount > 0) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.background, shape = MaterialTheme.shapes.large) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .tactile().clickable { expanded = !expanded }
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppMark(packageId, badgeText, badgeColor)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = if (activeCount == 0) when (title) {
                            "Instagram" -> "Reels, Stories, Explore or home feed"
                            "YouTube" -> "Shorts, trending videos or comments"
                            "Snapchat" -> "Spotlight and Discover"
                            "Facebook" -> "Reels, Stories or news feed"
                            "X (Twitter)" -> "For You, trending and Explore"
                            "Reddit" -> "Popular and Watch"
                            else -> "Choose features to block"
                        }
                        else when {
                            full -> "Whole app"
                            targets.isEmpty() -> "Custom controls"
                            else -> targets.joinToString("  ·  ") { it.name.lowercase().replaceFirstChar { c -> c.uppercase() } }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (activeCount > 0) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = Icons.Default.ExpandMore, modifier = Modifier.rotate(turn),
                    contentDescription = null
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    content = content
                )
            }
        }
    }
}

@Composable
internal fun FeatureToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    isDanger: Boolean = false,
    onCheckedChange: (Boolean) -> Unit
) {
    val indicator by animateColorAsState(
        if (checked && enabled) MaterialTheme.colorScheme.primary.copy(.11f) else Color.Transparent, label = "Rule")
    Row(
        modifier = Modifier.fillMaxWidth().tactile().clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
            .background(indicator).toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(vertical = 10.dp, horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = when {
                !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                isDanger && checked -> MaterialTheme.colorScheme.error
                checked -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontWeight = FontWeight.Medium,
                color = if (enabled) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.45f)
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(checked = checked, enabled = enabled, onCheckedChange = null)
    }
}

internal fun describeChallenge(
    challenge: UnlockChallenge,
    holdSec: Int,
    targetSteps: Int,
    mathOp: MathOperation,
    mathDiff: ChallengeDifficulty
): String = when (challenge) {
    UnlockChallenge.HOLD -> "Hold ${holdSec}s"
    UnlockChallenge.STEPS -> "Walk $targetSteps steps"
    UnlockChallenge.TYPE_SENTENCE -> "Type prompt"
    UnlockChallenge.NONE -> "No unlock"
    UnlockChallenge.MATH -> {
        val op = when (mathOp) {
            MathOperation.ADDITION -> "+"
            MathOperation.SUBTRACTION -> "-"
            MathOperation.MULTIPLICATION -> "x"
            MathOperation.MIXED -> "Mixed"
        }
        val diff = mathDiff.name.lowercase().replaceFirstChar { it.uppercase() }
        "Math ($op · $diff)"
    }
}

@Composable
internal fun AppMark(packageId: String, badgeText: String, badgeColor: Color) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val icon by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, packageId) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { context.packageManager.getApplicationIcon(packageId).toBitmap(108, 108).asImageBitmap() }.getOrNull()
        }
    }
    val bitmap = icon
    if (bitmap != null) androidx.compose.foundation.Image(bitmap, null, Modifier.size(40.dp))
    else Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(badgeColor),
        contentAlignment = Alignment.Center
    ) {
        Text(text = badgeText, color = Color.White, fontWeight = FontWeight.Bold)
    }
}
