package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.outlined.Chat
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.School
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.learnova.academic.R

@Composable
fun LearnovaTopBar(
    isAmharic: Boolean,
    aiStatusText: String = "On-device",
    studentName: String = "Student",
    onToggleLanguage: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenModelManager: () -> Unit,
    onOpenProfile: (() -> Unit)? = null
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Dilla University Logo
            Image(
                painter = painterResource(id = R.drawable.du_logo),
                contentDescription = "Dilla University Logo",
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(8.dp)),
                contentScale = ContentScale.Fit
            )

            Spacer(modifier = Modifier.width(10.dp))

            Column {
                Text(
                    text = if (isAmharic) "ዲላ ዩኒቨርሲቲ • አካዳሚክ" else "DILLA UNIVERSITY",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    letterSpacing = 1.sp
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Learnova",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Verified Academic App",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            // AI Status Pill
            LearnovaStatusChip(
                text = aiStatusText,
                backgroundColor = MaterialTheme.colorScheme.primaryContainer,
                textColor = MaterialTheme.colorScheme.primary,
                onClick = onOpenModelManager,
                modifier = Modifier.testTag("on_device_pill")
            )

            Spacer(modifier = Modifier.width(8.dp))

            // Language Switcher Chip (EN / አማ)
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .clickable { onToggleLanguage() }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "EN",
                    fontSize = 11.sp,
                    fontWeight = if (!isAmharic) FontWeight.Bold else FontWeight.Normal,
                    color = if (!isAmharic) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = " | ",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "አማ",
                    fontSize = 11.sp,
                    fontWeight = if (isAmharic) FontWeight.Bold else FontWeight.Normal,
                    color = if (isAmharic) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Profile Avatar
            LearnovaProfileAvatar(
                name = studentName,
                size = 34.dp,
                onClick = { onOpenProfile?.invoke() ?: onOpenSettings() },
                modifier = Modifier.testTag("profile_avatar")
            )
        }
    }
}

enum class NavDestination(val label: String, val amharicLabel: String) {
    HOME("Home", "መነሻ"),
    COURSES("Courses", "ትምህርቶች"),
    AI_TUTOR("AI Tutor", "ሞግዚት"),
    STUDY_TOOLS("Study Tools", "የጥናት መሣሪያዎች"),
    PROFILE("Profile", "መገለጫ")
}

@Composable
fun LearnovaBottomBar(
    currentDestination: NavDestination,
    isAmharic: Boolean,
    onNavigate: (NavDestination) -> Unit
) {
    NavigationBar(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 6.dp,
        windowInsets = NavigationBarDefaults.windowInsets
    ) {
        val items = listOf(
            Triple(NavDestination.HOME, Icons.Filled.Home, Icons.Outlined.Home),
            Triple(NavDestination.COURSES, Icons.Filled.Folder, Icons.Outlined.Folder),
            Triple(NavDestination.AI_TUTOR, Icons.Filled.Chat, Icons.Outlined.Chat),
            Triple(NavDestination.STUDY_TOOLS, Icons.Filled.School, Icons.Outlined.School),
            Triple(NavDestination.PROFILE, Icons.Filled.Person, Icons.Outlined.Person)
        )

        items.forEach { (dest, filledIcon, outlinedIcon) ->
            val isSelected = currentDestination == dest
            NavigationBarItem(
                selected = isSelected,
                onClick = { onNavigate(dest) },
                icon = {
                    Icon(
                        imageVector = if (isSelected) filledIcon else outlinedIcon,
                        contentDescription = if (isAmharic) dest.amharicLabel else dest.label,
                        modifier = Modifier.size(22.dp)
                    )
                },
                label = {
                    Text(
                        text = if (isAmharic) dest.amharicLabel else dest.label,
                        fontSize = 10.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1
                    )
                },
                alwaysShowLabel = true,
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            )
        }
    }
}
