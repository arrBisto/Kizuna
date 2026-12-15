package com.kizuna.agent.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderSpecial
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kizuna.agent.state.KizunaUiState
import com.kizuna.agent.state.ProjectItem
import com.kizuna.agent.ui.theme.FrostedNeonCard
import com.kizuna.agent.ui.theme.KizunaDisplayFont
import com.kizuna.agent.ui.theme.KizunaOledBackdrop
import com.kizuna.agent.ui.theme.KizunaTopBar
import com.kizuna.agent.ui.theme.NeonCyan
import com.kizuna.agent.ui.theme.NeonEmerald
import com.kizuna.agent.ui.theme.NeonGold
import com.kizuna.agent.ui.theme.NeonPillBadge
import com.kizuna.agent.ui.theme.OledDangerRed
import com.kizuna.agent.ui.theme.OledPureBlack
import com.kizuna.agent.ui.theme.OledTextPrimary
import com.kizuna.agent.ui.theme.OledTextSecondary

private val projectKinds = listOf("Android", "Godot", "Blender", "C++", "Python", "Web")
private val projectFilters = listOf("All", "Local", "GitHub")

private enum class ProjectPanel { NONE, LOCAL, GITHUB }

@Composable
fun ProjectsScreen(
    state: KizunaUiState,
    onCreateLocal: (name: String, kind: String, description: String) -> Unit,
    onCloneGitHub: (repoUrl: String, branch: String, description: String) -> Unit,
    onSyncProject: (String) -> Unit,
    onOpenTerminal: (ProjectItem) -> Unit,
    onOpenChat: (ProjectItem) -> Unit,
    onDeleteProject: (String) -> Unit,
    onDismissStatus: () -> Unit,
    onHomeClick: () -> Unit
) {
    var activeFilter by remember { mutableStateOf("All") }
    var openPanel by remember { mutableStateOf(ProjectPanel.NONE) }

    var localName by remember { mutableStateOf("") }
    var localKind by remember { mutableStateOf("Android") }
    var localDesc by remember { mutableStateOf("") }

    var repoUrl by remember { mutableStateOf("") }
    var repoBranch by remember { mutableStateOf("main") }
    var repoDesc by remember { mutableStateOf("") }

    val filtered = remember(state.projects, activeFilter) {
        when (activeFilter) {
            "Local" -> state.projects.filter { it.source == "local" }
            "GitHub" -> state.projects.filter { it.source == "github" }
            else -> state.projects
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = NeonGold,
        unfocusedBorderColor = NeonGold.copy(alpha = 0.35f),
        focusedLabelColor = NeonGold,
        unfocusedLabelColor = OledTextSecondary,
        focusedTextColor = OledTextPrimary,
        unfocusedTextColor = OledTextPrimary,
        cursorColor = NeonGold,
        focusedContainerColor = Color(0x660B111A),
        unfocusedContainerColor = Color(0x440B111A)
    )

    KizunaOledBackdrop(ambientIntensity = 0.22f, showSubtleGrid = true) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
        ) {
            KizunaTopBar(
                title = "PROJECTS",
                subtitle = "${state.projects.size} Saved • Local & GitHub",
                onHomeClick = onHomeClick
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 620.dp)
                    .align(Alignment.CenterHorizontally)
                    .padding(horizontal = 14.dp),
                contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Quick Action Bar: New Local + Pull GitHub
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FrostedNeonCard(
                            modifier = Modifier
                                .weight(1f)
                                .height(54.dp)
                                .testTag("projects_new_local_button"),
                            borderColor = NeonGold.copy(alpha = if (openPanel == ProjectPanel.LOCAL) 0.95f else 0.58f),
                            tintColor = NeonGold,
                            tintStrength = if (openPanel == ProjectPanel.LOCAL) 0.24f else 0.14f,
                            shape = RoundedCornerShape(16.dp),
                            onClick = {
                                openPanel = if (openPanel == ProjectPanel.LOCAL) ProjectPanel.NONE else ProjectPanel.LOCAL
                            }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "New local project", tint = NeonGold, modifier = Modifier.size(19.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "NEW LOCAL",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = OledTextPrimary
                                )
                            }
                        }

                        FrostedNeonCard(
                            modifier = Modifier
                                .weight(1f)
                                .height(54.dp)
                                .testTag("projects_pull_github_button"),
                            borderColor = NeonCyan.copy(alpha = if (openPanel == ProjectPanel.GITHUB) 0.95f else 0.58f),
                            tintColor = NeonCyan,
                            tintStrength = if (openPanel == ProjectPanel.GITHUB) 0.24f else 0.14f,
                            shape = RoundedCornerShape(16.dp),
                            onClick = {
                                openPanel = if (openPanel == ProjectPanel.GITHUB) ProjectPanel.NONE else ProjectPanel.GITHUB
                            }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(Icons.Rounded.CloudDownload, contentDescription = "Pull GitHub repository", tint = NeonCyan, modifier = Modifier.size(19.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "PULL GITHUB",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = OledTextPrimary
                                )
                            }
                        }
                    }
                }

                // Status Feedback Banner
                if (state.projectStatusMessage != null) {
                    item {
                        FrostedNeonCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("projects_status_banner"),
                            borderColor = NeonEmerald.copy(alpha = 0.65f),
                            tintColor = NeonEmerald,
                            tintStrength = 0.14f,
                            shape = RoundedCornerShape(14.dp),
                            onClick = onDismissStatus
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (state.projectBusy) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = NeonEmerald
                                    )
                                }
                                Text(
                                    text = state.projectStatusMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = OledTextPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "OK",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NeonEmerald
                                )
                            }
                        }
                    }
                }

                // Collapsible New Local Project Form
                item {
                    AnimatedVisibility(visible = openPanel == ProjectPanel.LOCAL) {
                        FrostedNeonCard(
                            modifier = Modifier.fillMaxWidth(),
                            borderColor = NeonGold.copy(alpha = 0.78f),
                            tintColor = NeonGold,
                            tintStrength = 0.15f,
                            shape = RoundedCornerShape(20.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "CREATE LOCAL PROJECT",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = KizunaDisplayFont,
                                        letterSpacing = 1.6.sp
                                    ),
                                    color = NeonGold
                                )
                                OutlinedTextField(
                                    value = localName,
                                    onValueChange = { localName = it },
                                    label = { Text("Project Name") },
                                    placeholder = { Text("e.g. CyberRunner") },
                                    singleLine = true,
                                    colors = fieldColors,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("project_local_name_input")
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    projectKinds.forEach { k ->
                                        val selected = k == localKind
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .background(if (selected) NeonGold.copy(alpha = 0.28f) else Color(0x28FFFFFF))
                                                .border(
                                                    1.dp,
                                                    if (selected) NeonGold else Color(0x33FFFFFF),
                                                    RoundedCornerShape(50)
                                                )
                                                .clickable { localKind = k }
                                                .padding(horizontal = 12.dp, vertical = 7.dp)
                                        ) {
                                            Text(
                                                text = k,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (selected) OledTextPrimary else OledTextSecondary
                                            )
                                        }
                                    }
                                }
                                OutlinedTextField(
                                    value = localDesc,
                                    onValueChange = { localDesc = it },
                                    label = { Text("Notes / Description") },
                                    placeholder = { Text("Optional summary of this workspace") },
                                    maxLines = 3,
                                    colors = fieldColors,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(
                                    onClick = {
                                        if (localName.isNotBlank()) {
                                            onCreateLocal(localName, localKind, localDesc)
                                            localName = ""
                                            localDesc = ""
                                            openPanel = ProjectPanel.NONE
                                        }
                                    },
                                    enabled = localName.isNotBlank(),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = NeonGold,
                                        contentColor = OledPureBlack
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("project_local_create_submit")
                                ) {
                                    Text(
                                        text = "CREATE PROJECT",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                            }
                        }
                    }
                }

                // Collapsible Clone / Pull from GitHub Form
                item {
                    AnimatedVisibility(visible = openPanel == ProjectPanel.GITHUB) {
                        FrostedNeonCard(
                            modifier = Modifier.fillMaxWidth(),
                            borderColor = NeonCyan.copy(alpha = 0.78f),
                            tintColor = NeonCyan,
                            tintStrength = 0.15f,
                            shape = RoundedCornerShape(20.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "CLONE / PULL GITHUB",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = KizunaDisplayFont,
                                        letterSpacing = 1.6.sp
                                    ),
                                    color = NeonCyan
                                )
                                OutlinedTextField(
                                    value = repoUrl,
                                    onValueChange = { repoUrl = it },
                                    label = { Text("Repository URL") },
                                    placeholder = { Text("https://github.com/user/repo.git") },
                                    singleLine = true,
                                    colors = fieldColors,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("project_github_url_input")
                                )
                                OutlinedTextField(
                                    value = repoBranch,
                                    onValueChange = { repoBranch = it },
                                    label = { Text("Branch") },
                                    singleLine = true,
                                    colors = fieldColors,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = repoDesc,
                                    onValueChange = { repoDesc = it },
                                    label = { Text("Notes (optional)") },
                                    maxLines = 2,
                                    colors = fieldColors,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(
                                    onClick = {
                                        if (repoUrl.isNotBlank()) {
                                            onCloneGitHub(repoUrl, repoBranch, repoDesc)
                                            repoUrl = ""
                                            repoDesc = ""
                                            openPanel = ProjectPanel.NONE
                                        }
                                    },
                                    enabled = repoUrl.isNotBlank() && !state.projectBusy,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = NeonCyan,
                                        contentColor = OledPureBlack
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("project_github_clone_submit")
                                ) {
                                    Text(
                                        text = if (state.projectBusy) "PULLING…" else "CLONE / PULL REPO",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                            }
                        }
                    }
                }

                // Filter pills: All / Local / GitHub
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        projectFilters.forEach { f ->
                            val selected = f == activeFilter
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (selected) NeonGold.copy(alpha = 0.28f) else Color(0x28FFFFFF))
                                    .border(
                                        1.dp,
                                        if (selected) NeonGold else Color(0x33FFFFFF),
                                        RoundedCornerShape(50)
                                    )
                                    .clickable { activeFilter = f }
                                    .padding(horizontal = 16.dp, vertical = 9.dp)
                                    .testTag("projects_filter_${f.lowercase()}")
                            ) {
                                Text(
                                    text = f.uppercase(),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (selected) OledTextPrimary else OledTextSecondary
                                )
                            }
                        }
                    }
                }

                // Empty State or Project Cards
                if (filtered.isEmpty()) {
                    item {
                        FrostedNeonCard(
                            modifier = Modifier.fillMaxWidth(),
                            borderColor = NeonGold.copy(alpha = 0.38f),
                            tintColor = NeonGold,
                            tintStrength = 0.08f,
                            shape = RoundedCornerShape(22.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 34.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FolderSpecial,
                                    contentDescription = null,
                                    tint = NeonGold.copy(alpha = 0.85f),
                                    modifier = Modifier.size(44.dp)
                                )
                                Text(
                                    text = if (state.projects.isEmpty()) "No projects yet" else "No $activeFilter projects",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = OledTextPrimary
                                )
                                Text(
                                    text = "Create a local workspace or clone a repository from GitHub to keep everything in one hub.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = OledTextSecondary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    items(filtered, key = { it.id }) { project ->
                        ProjectCard(
                            project = project,
                            onTerminal = { onOpenTerminal(project) },
                            onChat = { onOpenChat(project) },
                            onSync = { onSyncProject(project.id) },
                            onDelete = { onDeleteProject(project.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProjectCard(
    project: ProjectItem,
    onTerminal: () -> Unit,
    onChat: () -> Unit,
    onSync: () -> Unit,
    onDelete: () -> Unit
) {
    val isGitHub = project.source == "github"
    val tint = if (isGitHub) NeonCyan else NeonGold

    FrostedNeonCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("project_card_${project.id}"),
        borderColor = tint.copy(alpha = 0.65f),
        tintColor = tint,
        tintStrength = 0.14f,
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(tint.copy(alpha = 0.22f))
                            .border(1.dp, tint.copy(alpha = 0.72f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isGitHub) Icons.Rounded.CloudDownload else Icons.Rounded.FolderSpecial,
                            contentDescription = project.name,
                            tint = tint,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = project.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = OledTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${project.branch} • ${project.lastSyncLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = OledTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                NeonPillBadge(
                    text = if (isGitHub) "GITHUB" else "LOCAL",
                    color = tint
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NeonPillBadge(text = project.kind, color = NeonEmerald)
            }

            if (project.description.isNotBlank()) {
                Text(
                    text = project.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = OledTextPrimary.copy(alpha = 0.85f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SmallProjectAction(
                    icon = Icons.Rounded.Terminal,
                    label = "Terminal",
                    tint = NeonEmerald,
                    modifier = Modifier.weight(1f),
                    onClick = onTerminal
                )
                SmallProjectAction(
                    icon = Icons.Rounded.Forum,
                    label = "Chat",
                    tint = NeonCyan,
                    modifier = Modifier.weight(1f),
                    onClick = onChat
                )
                if (isGitHub) {
                    IconButton(
                        onClick = onSync,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(NeonGold.copy(alpha = 0.14f))
                            .border(1.dp, NeonGold.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                            .testTag("project_sync_${project.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Sync,
                            contentDescription = "Sync ${project.name}",
                            tint = NeonGold
                        )
                    }
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(OledDangerRed.copy(alpha = 0.14f))
                        .border(1.dp, OledDangerRed.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                        .testTag("project_delete_${project.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete ${project.name}",
                        tint = OledDangerRed
                    )
                }
            }
        }
    }
}

@Composable
private fun SmallProjectAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(tint.copy(alpha = 0.14f))
            .border(1.dp, tint.copy(alpha = 0.58f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(17.dp))
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = tint
            )
        }
    }
}
