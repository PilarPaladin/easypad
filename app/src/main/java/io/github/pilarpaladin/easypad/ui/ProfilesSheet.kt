package io.github.pilarpaladin.easypad.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pilarpaladin.easypad.data.GamepadProfile
import io.github.pilarpaladin.easypad.data.ProfileManager
import io.github.pilarpaladin.easypad.data.ProfileStarterTemplates
import io.github.pilarpaladin.easypad.data.ProfileStoreState

data class ProfileActions(
    val resolveLayoutName: (GamepadProfile) -> String,
    val onSwitchProfile: (GamepadProfile) -> Unit,
    val onSaveCurrentAsNew: (String) -> Unit,
    val onRenameProfile: (GamepadProfile, String) -> Unit,
    val onDuplicateProfile: (GamepadProfile) -> Unit,
    val onDeleteProfile: (GamepadProfile) -> Unit,
    val onLoadStarterTemplate: (GamepadProfile) -> Unit,
    val onCloneStarterTemplate: (GamepadProfile) -> Unit,
    val onExportProfile: (GamepadProfile) -> Unit,
    val onExportAllProfiles: () -> Unit,
    val onImportProfileOrLayout: () -> Unit
)

@Composable
fun ProfilesSheet(
    profileStore: ProfileStoreState,
    activeLayoutName: String,
    actions: ProfileActions,
    onDismiss: () -> Unit
) {
    ProfilesSheetContent(
        profileStore = profileStore,
        activeLayoutName = activeLayoutName,
        resolveLayoutName = actions.resolveLayoutName,
        onSwitchProfile = actions.onSwitchProfile,
        onSaveCurrentAsNew = actions.onSaveCurrentAsNew,
        onRenameProfile = actions.onRenameProfile,
        onDuplicateProfile = actions.onDuplicateProfile,
        onDeleteProfile = actions.onDeleteProfile,
        onLoadStarterTemplate = actions.onLoadStarterTemplate,
        onCloneStarterTemplate = actions.onCloneStarterTemplate,
        onExportProfile = actions.onExportProfile,
        onExportAllProfiles = actions.onExportAllProfiles,
        onImportProfileOrLayout = actions.onImportProfileOrLayout,
        onDismiss = onDismiss
    )
}

@Composable
private fun ProfilesSheetContent(
    profileStore: ProfileStoreState,
    activeLayoutName: String,
    resolveLayoutName: (GamepadProfile) -> String,
    onSwitchProfile: (GamepadProfile) -> Unit,
    onSaveCurrentAsNew: (String) -> Unit,
    onRenameProfile: (GamepadProfile, String) -> Unit,
    onDuplicateProfile: (GamepadProfile) -> Unit,
    onDeleteProfile: (GamepadProfile) -> Unit,
    onLoadStarterTemplate: (GamepadProfile) -> Unit,
    onCloneStarterTemplate: (GamepadProfile) -> Unit,
    onExportProfile: (GamepadProfile) -> Unit,
    onExportAllProfiles: () -> Unit,
    onImportProfileOrLayout: () -> Unit,
    onDismiss: () -> Unit
) {
    var showSaveNewDialog by remember { mutableStateOf(false) }
    var renamingTarget by remember { mutableStateOf<GamepadProfile?>(null) }
    var deletingTarget by remember { mutableStateOf<GamepadProfile?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF14161D))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {}
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ProfilesSheetHeader(
                activeProfileName = profileStore.activeProfile()?.name ?: GamepadProfile.DEFAULT_PROFILE_NAME,
                activeLayoutName = activeLayoutName,
                onDismiss = onDismiss
            )

            ProfileActionToolbar(
                onSaveCurrent = { showSaveNewDialog = true },
                onImport = onImportProfileOrLayout,
                onExportAll = onExportAllProfiles
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                contentAlignment = Alignment.TopCenter
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .widthIn(max = 820.dp)
                        .fillMaxWidth()
                ) {
                    if (maxWidth >= 620.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            SavedProfilesSection(
                                modifier = Modifier.weight(1.35f),
                                profileStore = profileStore,
                                resolveLayoutName = resolveLayoutName,
                                onSwitchProfile = onSwitchProfile,
                                onRename = { renamingTarget = it },
                                onDuplicate = onDuplicateProfile,
                                onExport = onExportProfile,
                                onDelete = { deletingTarget = it }
                            )
                            StarterTemplatesSection(
                                modifier = Modifier.weight(1f),
                                onLoadTemplate = onLoadStarterTemplate,
                                onCloneTemplate = onCloneStarterTemplate
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            SavedProfilesSection(
                                modifier = Modifier.fillMaxWidth(),
                                profileStore = profileStore,
                                resolveLayoutName = resolveLayoutName,
                                onSwitchProfile = onSwitchProfile,
                                onRename = { renamingTarget = it },
                                onDuplicate = onDuplicateProfile,
                                onExport = onExportProfile,
                                onDelete = { deletingTarget = it }
                            )
                            StarterTemplatesSection(
                                modifier = Modifier.fillMaxWidth(),
                                onLoadTemplate = onLoadStarterTemplate,
                                onCloneTemplate = onCloneStarterTemplate
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSaveNewDialog) {
        SaveNewProfileDialog(
            onConfirm = { name ->
                showSaveNewDialog = false
                onSaveCurrentAsNew(name)
            },
            onDismiss = { showSaveNewDialog = false }
        )
    }

    renamingTarget?.let { target ->
        RenameProfileDialog(
            profile = target,
            onConfirm = { newName ->
                renamingTarget = null
                onRenameProfile(target, newName)
            },
            onDismiss = { renamingTarget = null }
        )
    }

    deletingTarget?.let { target ->
        DeleteProfileDialog(
            profile = target,
            onConfirm = {
                deletingTarget = null
                onDeleteProfile(target)
            },
            onDismiss = { deletingTarget = null }
        )
    }
}

@Composable
private fun ProfilesSheetHeader(
    activeProfileName: String,
    activeLayoutName: String,
    onDismiss: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
            Text(
                text = "Profiles",
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Active: $activeProfileName · Layout: $activeLayoutName",
                color = Color(0xFF9AA0B0),
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF2D3548))
                .border(1.dp, Color(0xFF425270), RoundedCornerShape(8.dp))
                .clickable(onClick = onDismiss)
                .padding(horizontal = 14.dp, vertical = 7.dp)
        ) {
            Text(
                text = "Done",
                color = Color(0xFF8AB4F8),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun ProfileActionToolbar(
    onSaveCurrent: () -> Unit,
    onImport: () -> Unit,
    onExportAll: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ProfileToolbarButton(
            label = "+ Save Current as New",
            accent = true,
            modifier = Modifier.weight(1.3f),
            onClick = onSaveCurrent
        )
        ProfileToolbarButton(
            label = "Import Profile / Layout",
            accent = false,
            modifier = Modifier.weight(1.1f),
            onClick = onImport
        )
        ProfileToolbarButton(
            label = "Export All",
            accent = false,
            modifier = Modifier.weight(0.8f),
            onClick = onExportAll
        )
    }
}

@Composable
private fun ProfileToolbarButton(
    label: String,
    accent: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(if (accent) Color(0xFF2B4162) else Color(0xFF1F222A))
            .border(
                width = 1.dp,
                color = if (accent) Color(0xFF4C6899) else Color(0xFF313542),
                shape = RoundedCornerShape(9.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (accent) Color.White else Color(0xFF8AB4F8),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SavedProfilesSection(
    modifier: Modifier = Modifier,
    profileStore: ProfileStoreState,
    resolveLayoutName: (GamepadProfile) -> String,
    onSwitchProfile: (GamepadProfile) -> Unit,
    onRename: (GamepadProfile) -> Unit,
    onDuplicate: (GamepadProfile) -> Unit,
    onExport: (GamepadProfile) -> Unit,
    onDelete: (GamepadProfile) -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF1A1C22))
            .border(1.dp, Color(0xFF2E323D), RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Saved Profiles (${profileStore.profiles.size})",
            color = Color(0xFF9AA0B0),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
        profileStore.profiles.forEach { profile ->
            val isActive = profile.id == profileStore.activeProfileId
            val canDelete = ProfileManager.canDeleteProfile(profileStore, profile.id)
            SavedProfileCard(
                profile = profile,
                layoutName = resolveLayoutName(profile),
                isActive = isActive,
                canDelete = canDelete,
                onSelect = { onSwitchProfile(profile) },
                onRename = { onRename(profile) },
                onDuplicate = { onDuplicate(profile) },
                onExport = { onExport(profile) },
                onDelete = { onDelete(profile) }
            )
        }
    }
}

@Composable
private fun SavedProfileCard(
    profile: GamepadProfile,
    layoutName: String,
    isActive: Boolean,
    canDelete: Boolean,
    onSelect: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (isActive) Color(0xFF283247) else Color(0xFF23262F))
            .border(
                width = 1.dp,
                color = if (isActive) Color(0xFF4C6899) else Color(0xFF313542),
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onSelect)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = profile.name,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (profile.isDefaultProfile()) {
                    ProfileBadge("Default", Color(0xFF2A2D38), Color(0xFF9AA0B0))
                }
            }
            if (isActive) {
                ProfileBadge("Active", Color(0xFF1E3A5F), Color(0xFF93C5FD))
            }
        }

        Text(
            text = "$layoutName · ${profile.featureSummary()}",
            color = Color(0xFF9AA0B0),
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            ProfileChipAction("Rename", Modifier.weight(1f), onClick = onRename)
            ProfileChipAction("Duplicate", Modifier.weight(1f), onClick = onDuplicate)
            ProfileChipAction("Export", Modifier.weight(1f), onClick = onExport)
            if (canDelete) {
                ProfileChipAction(
                    label = "Delete",
                    modifier = Modifier.weight(1f),
                    textColor = Color(0xFFFCA5A5),
                    onClick = onDelete
                )
            }
        }
    }
}

@Composable
private fun StarterTemplatesSection(
    modifier: Modifier = Modifier,
    onLoadTemplate: (GamepadProfile) -> Unit,
    onCloneTemplate: (GamepadProfile) -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF1A1C22))
            .border(1.dp, Color(0xFF2E323D), RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Starter Templates",
            color = Color(0xFF9AA0B0),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = "Load onto the active profile or clone as a new saved profile.",
            color = Color(0xFF7B8190),
            fontSize = 11.sp
        )
        ProfileStarterTemplates.ALL.forEach { template ->
            StarterTemplateCard(
                template = template,
                onLoad = { onLoadTemplate(template) },
                onClone = { onCloneTemplate(template) }
            )
        }
    }
}

@Composable
private fun StarterTemplateCard(
    template: GamepadProfile,
    onLoad: () -> Unit,
    onClone: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF1F222A))
            .border(1.dp, Color(0xFF2C303C), RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = template.name,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = template.featureSummary(),
            color = Color(0xFF9AA0B0),
            fontSize = 11.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ProfileChipAction("Load", Modifier.weight(1f), onClick = onLoad)
            ProfileChipAction("Clone as New", Modifier.weight(1f), onClick = onClone)
        }
    }
}

@Composable
private fun ProfileBadge(text: String, bg: Color, fg: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(bg)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(text, color = fg, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ProfileChipAction(
    label: String,
    modifier: Modifier = Modifier,
    textColor: Color = Color(0xFFC7D2FE),
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xFF1B1E26))
            .border(1.dp, Color(0xFF343948), RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 5.dp, horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SaveNewProfileDialog(
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var draftName by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save Current as New Profile") },
        text = {
            OutlinedTextField(
                value = draftName,
                onValueChange = { draftName = it.take(GamepadProfile.MAX_NAME_LENGTH) },
                singleLine = true,
                label = { Text("Profile Name") },
                placeholder = { Text("e.g., Forza, CoD Mobile") }
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(draftName.trim()) }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun RenameProfileDialog(
    profile: GamepadProfile,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var draftName by remember(profile.id, profile.name) { mutableStateOf(profile.name) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename Profile") },
        text = {
            OutlinedTextField(
                value = draftName,
                onValueChange = { draftName = it.take(GamepadProfile.MAX_NAME_LENGTH) },
                singleLine = true,
                label = { Text("Profile Name") }
            )
        },
        confirmButton = {
            TextButton(onClick = {
                val trimmed = draftName.trim()
                if (trimmed.isNotEmpty()) {
                    onConfirm(trimmed)
                } else {
                    onDismiss()
                }
            }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun DeleteProfileDialog(
    profile: GamepadProfile,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete \"${profile.name}\"?") },
        text = { Text("This permanently deletes this saved profile. Your layouts remain untouched.") },
        confirmButton = {
            Button(
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC62828)),
                onClick = onConfirm
            ) {
                Text("Delete")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
