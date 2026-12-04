package com.agentshelf.app.ui

import android.animation.ValueAnimator
import android.app.Activity
import android.app.KeyguardManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.agentshelf.app.data.AppearancePreference
import com.agentshelf.app.ui.theme.AgentShelfTheme

@Suppress("DEPRECATION")
@Composable
fun AgentShelfApp(viewModel: AgentShelfViewModel) {
    val state = viewModel.uiState
    val systemDark = isSystemInDarkTheme()
    val animationsEnabled = remember { ValueAnimator.areAnimatorsEnabled() }
    val transitionMillis = if (animationsEnabled) 180 else 0
    val darkTheme = when (state.appearance) {
        AppearancePreference.SYSTEM -> systemDark
        AppearancePreference.LIGHT -> false
        AppearancePreference.DARK -> true
    }
    val context = LocalContext.current
    val keyguardManager = remember(context) { context.getSystemService(KeyguardManager::class.java) }
    val deviceCredentialsAvailable = keyguardManager?.isDeviceSecure == true
    val credentialLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            viewModel.completeDeviceSignIn()
        }
    }

    AgentShelfTheme(darkTheme = darkTheme) {
        BackHandler(
            enabled = state.destination == HostDestination.READER ||
                state.destination == HostDestination.CREATE ||
                state.destination == HostDestination.SETTINGS,
        ) {
            viewModel.navigateBack()
        }
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
        ) {
            AnimatedContent(
                targetState = state.destination,
                transitionSpec = {
                    fadeIn(tween(transitionMillis)) togetherWith fadeOut(tween(if (animationsEnabled) 140 else 0))
                },
                label = "AgentShelf destination",
            ) { destination ->
                when (destination) {
                    HostDestination.WELCOME -> WelcomeScreen(
                        deviceCredentialsAvailable = deviceCredentialsAvailable,
                        onDeviceCredentials = {
                            keyguardManager
                                ?.createConfirmDeviceCredentialIntent(
                                    "Open AgentShelf",
                                    "Confirm your screen lock to keep this session on this device.",
                                )
                                ?.let(credentialLauncher::launch)
                        },
                        onContinueAsGuest = viewModel::continueAsGuest,
                    )

                    HostDestination.SHELF -> HostFrame(
                        destination = destination,
                        onNavigate = viewModel::navigateTo,
                    ) {
                        ShelfScreen(
                            state = state,
                            onCreate = viewModel::openCreate,
                            onOpen = viewModel::selectApp,
                            onDismissError = viewModel::dismissError,
                        )
                    }

                    HostDestination.CREATE -> HostFrame(
                        destination = destination,
                        onNavigate = viewModel::navigateTo,
                    ) {
                        CreateScreen(
                            state = state,
                            onBriefChange = viewModel::updateBrief,
                            onCreate = viewModel::createMiniApp,
                            onDismissError = viewModel::dismissError,
                            onOpenSettings = viewModel::openSettings,
                        )
                    }

                    HostDestination.SETTINGS -> HostFrame(
                        destination = destination,
                        onNavigate = viewModel::navigateTo,
                    ) {
                        SettingsScreen(
                            state = state,
                            onAppearanceChange = viewModel::setAppearance,
                            onModelChange = viewModel::updateModelName,
                            onSignOut = viewModel::signOut,
                            onDismissError = viewModel::dismissError,
                        )
                    }

                    HostDestination.READER -> {
                        val app = viewModel.selectedApp
                        if (app == null) {
                            ShelfScreen(
                                state = state,
                                onCreate = viewModel::openCreate,
                                onOpen = viewModel::selectApp,
                                onDismissError = viewModel::dismissError,
                            )
                        } else {
                            MiniAppReader(
                                app = app,
                                error = state.error,
                                editInstruction = state.editInstruction,
                                isEditDialogOpen = state.isEditDialogOpen,
                                isEditing = state.isEditing,
                                isApplyingEdit = state.isApplyingEdit,
                                editPreview = state.editPreview,
                                editError = state.editError,
                                revisionHistory = state.revisionHistory,
                                showRevisionHistory = state.showRevisionHistory,
                                onBack = viewModel::closeApp,
                                onDismissError = viewModel::dismissError,
                                readValue = viewModel::readValue,
                                writeValue = viewModel::writeValue,
                                onOpenEdit = viewModel::openEditWithAi,
                                onEditInstructionChange = viewModel::updateEditInstruction,
                                onRequestEdit = viewModel::requestEdit,
                                onApplyEdit = viewModel::applyEditPreview,
                                onDiscardEdit = viewModel::discardEditPreview,
                                onCancelEdit = viewModel::cancelEdit,
                                onOpenHistory = viewModel::openRevisionHistory,
                                onCloseHistory = viewModel::closeRevisionHistory,
                                newsRepository = viewModel.newsRepository,
                                reminderScheduler = viewModel.reminderScheduler,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun AgentShelfViewModel.navigateTo(destination: HostDestination) {
    when (destination) {
        HostDestination.SHELF -> openShelf()
        HostDestination.CREATE -> openCreate()
        HostDestination.SETTINGS -> openSettings()
        HostDestination.READER,
        HostDestination.WELCOME,
        -> Unit
    }
}

@Composable
private fun HostFrame(
    destination: HostDestination,
    onNavigate: (HostDestination) -> Unit,
    content: @Composable () -> Unit,
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding(),
    ) {
        val wide = maxWidth >= 760.dp
        if (wide) {
            Row(Modifier.fillMaxSize()) {
                DesktopNavigation(destination, onNavigate)
                Box(Modifier.weight(1f).fillMaxHeight()) { content() }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f)) { content() }
                MobileNavigation(destination, onNavigate)
            }
        }
    }
}

@Composable
private fun DesktopNavigation(
    selected: HostDestination,
    onNavigate: (HostDestination) -> Unit,
) {
    Column(
        modifier = Modifier
            .width(124.dp)
            .fillMaxHeight()
            .padding(horizontal = 18.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ShelfMonogram(size = 46.dp)
        Spacer(Modifier.height(38.dp))
        NavigationItems(selected, onNavigate, vertical = true)
    }
}

@Composable
private fun MobileNavigation(
    selected: HostDestination,
    onNavigate: (HostDestination) -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
        Column {
            EditorialDivider()
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                NavigationItems(selected, onNavigate, vertical = false, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun NavigationItems(
    selected: HostDestination,
    onNavigate: (HostDestination) -> Unit,
    vertical: Boolean,
    modifier: Modifier = Modifier,
) {
    val items = listOf(
        HostDestination.SHELF to "Shelf",
        HostDestination.CREATE to "Create",
        HostDestination.SETTINGS to "Settings",
    )
    if (vertical) {
        Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items.forEach { (destination, label) ->
                NavigationItem(destination, label, destination == selected, onNavigate, vertical = true)
            }
        }
    } else {
        Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            items.forEach { (destination, label) ->
                NavigationItem(
                    destination,
                    label,
                    destination == selected,
                    onNavigate,
                    vertical = false,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun NavigationItem(
    destination: HostDestination,
    label: String,
    selected: Boolean,
    onNavigate: (HostDestination) -> Unit,
    vertical: Boolean,
    modifier: Modifier = Modifier,
) {
    val foreground = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    val accent = if (selected) MaterialTheme.colorScheme.secondary else Color.Transparent
    if (vertical) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .clickable { onNavigate(destination) }
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(3.dp).height(22.dp).background(accent))
            Spacer(Modifier.width(12.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = foreground)
        }
    } else {
        Column(
            modifier = modifier
                .clickable { onNavigate(destination) }
                .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.width(22.dp).height(2.dp).background(accent))
            Spacer(Modifier.height(7.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = foreground,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            )
        }
    }
}
