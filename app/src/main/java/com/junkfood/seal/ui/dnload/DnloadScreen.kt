package com.junkfood.seal.ui.dnload

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material.icons.outlined.VolumeOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.junkfood.seal.download.Task
import com.junkfood.seal.ui.theme.DnloadPalette
import com.junkfood.seal.ui.theme.LocalDnloadPalette
import com.junkfood.seal.util.AudioFormatOption
import com.junkfood.seal.util.AudioQualityOption
import com.junkfood.seal.util.DnloadHistoryEntry
import com.junkfood.seal.util.DnloadHistoryState
import com.junkfood.seal.util.FileUtil
import com.junkfood.seal.util.FolderAccessManager
import com.junkfood.seal.util.MediaMode
import com.junkfood.seal.util.StreamCatalogBuilder
import com.junkfood.seal.util.VideoContainerOption
import com.junkfood.seal.util.VideoQualityOption
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DnloadRootScreen(
    viewModel: DnloadViewModel,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val historyList by viewModel.historyFlow.collectAsStateWithLifecycle()
    val taskStateMap = viewModel.taskStateMap
    val palette = LocalDnloadPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val snackbarHostState = remember { SnackbarHostState() }

    val folderPickerLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            viewModel.onFolderPicked(context, uri)
        }

    var notificationPermRequested by rememberSaveable {
        mutableStateOf(FolderAccessManager.wasNotificationPermissionPrompted())
    }
    var hasNotificationPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }

    val notificationPermissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            hasNotificationPermission = granted
            notificationPermRequested = true
            FolderAccessManager.markNotificationPermissionPrompted()
        }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeTransientMessage()
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                modifier = Modifier.fillMaxWidth(0.80f).fillMaxHeight(),
                drawerContainerColor = palette.menuSurface,
                drawerContentColor = palette.mainText,
            ) {
                DnloadDrawerContent(
                    uiState = uiState,
                    palette = palette,
                    onSelectDestination = { dest ->
                        viewModel.setDestination(dest)
                        scope.launch { drawerState.close() }
                    },
                    onPickDownloadFolder = {
                        scope.launch { drawerState.close() }
                        folderPickerLauncher.launch(null)
                    },
                    onUpdateEngine = { viewModel.updateDownloadEngine() },
                )
            }
        },
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize().background(palette.pageBackground),
            containerColor = palette.pageBackground,
            contentColor = palette.mainText,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        ) { innerPadding ->
            Column(
                modifier =
                    Modifier.fillMaxSize()
                        .padding(innerPadding)
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .imePadding(),
            ) {
                when (uiState.destination) {
                    DnloadDestination.DOWNLOADS -> {
                        DnloadTopBar(
                            palette = palette,
                            themeMode = uiState.themeMode,
                            onOpenDrawer = { scope.launch { drawerState.open() } },
                            onSelectThemeMode = { mode -> viewModel.setThemeMode(mode) },
                        )

                        DnloadMainContent(
                            uiState = uiState,
                            palette = palette,
                            taskEntries =
                                taskStateMap.entries
                                    .sortedByDescending { it.key.timeCreated }
                                    .toList(),
                            showNotificationSetupRow =
                                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    !hasNotificationPermission &&
                                    !notificationPermRequested,
                            onChooseFolder = { folderPickerLauncher.launch(null) },
                            onRequestNotifications = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    FolderAccessManager.markNotificationPermissionPrompted()
                                    notificationPermRequested = true
                                    notificationPermissionLauncher.launch(
                                        Manifest.permission.POST_NOTIFICATIONS
                                    )
                                }
                            },
                            onLinkInputChanged = viewModel::onLinkInputChanged,
                            onPasteClicked = {
                                val clipboard =
                                    context.getSystemService(Context.CLIPBOARD_SERVICE)
                                        as? ClipboardManager
                                val clipText =
                                    clipboard
                                        ?.primaryClip
                                        ?.takeIf { it.itemCount > 0 }
                                        ?.getItemAt(0)
                                        ?.coerceToText(context)
                                        ?.toString()
                                viewModel.onPasteClicked(clipText)
                            },
                            onClearLink = viewModel::onClearLinkInput,
                            onFetchClicked = viewModel::onFetchClicked,
                            onMediaModeSelected = viewModel::onMediaModeSelected,
                            onToggleSelectorPanel = viewModel::onToggleSelectorPanel,
                            onSelectVideoQuality = viewModel::onSelectVideoQuality,
                            onSelectVideoContainer = viewModel::onSelectVideoContainer,
                            onSelectAudioQuality = viewModel::onSelectAudioQuality,
                            onSelectAudioFormat = viewModel::onSelectAudioFormat,
                            onCustomFileNameChanged = viewModel::onCustomFileNameChanged,
                            onDownloadClicked = viewModel::onDownloadClicked,
                            onClearFetchedMedia = viewModel::onClearFetchedMedia,
                            onCancelTask = viewModel::cancelTask,
                            onRetryTask = viewModel::retryTask,
                            onRemoveTask = viewModel::removeTask,
                        )
                    }

                    DnloadDestination.HISTORY -> {
                        BackHandler { viewModel.setDestination(DnloadDestination.DOWNLOADS) }
                        DnloadHistoryScreen(
                            entries = historyList,
                            palette = palette,
                            onBack = { viewModel.setDestination(DnloadDestination.DOWNLOADS) },
                            onOpenEntry = { entry ->
                                val path = entry.filePathOrUri
                                val available = FileUtil.existsAndNonEmpty(path)
                                if (!available) {
                                    viewModel.showTransientMessage("File unavailable")
                                } else {
                                    val openIntent = FileUtil.createIntentForOpeningFile(path)
                                    if (openIntent != null) {
                                        runCatching { context.startActivity(openIntent) }
                                            .onFailure {
                                                viewModel.showTransientMessage(
                                                    "No app found to open this file."
                                                )
                                            }
                                    } else {
                                        viewModel.showTransientMessage("File unavailable")
                                    }
                                }
                            },
                            onRetryEntry = viewModel::retryHistoryEntry,
                            onRemoveEntry = viewModel::removeHistoryEntry,
                        )
                    }

                    DnloadDestination.LICENCES -> {
                        BackHandler { viewModel.setDestination(DnloadDestination.DOWNLOADS) }
                        DnloadLicencesScreen(
                            palette = palette,
                            onBack = { viewModel.setDestination(DnloadDestination.DOWNLOADS) },
                        )
                    }
                }
            }
        }
    }

    // Conditional Playlist Selection Bottom Sheet
    val playlistState = uiState.playlistSelection
    if (playlistState != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = viewModel::onDismissPlaylistSheet,
            sheetState = sheetState,
            containerColor = palette.menuSurface,
            contentColor = palette.mainText,
        ) {
            PlaylistSelectionSheetContent(
                state = playlistState,
                palette = palette,
                onToggleItem = viewModel::onTogglePlaylistItem,
                onSelectAll = viewModel::onSelectAllPlaylistItems,
                onModeChanged = viewModel::onPlaylistModeChanged,
                onConfirm = viewModel::onConfirmPlaylistSelection,
                onCancel = viewModel::onDismissPlaylistSheet,
            )
        }
    }
}

@Composable
private fun DnloadTopBar(
    palette: DnloadPalette,
    themeMode: Int,
    onOpenDrawer: () -> Unit,
    onSelectThemeMode: (Int) -> Unit,
) {
    var themeMenuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier =
            Modifier.fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Top-left menu icon made of three rounded lines of uneven length
        Surface(
            onClick = onOpenDrawer,
            modifier = Modifier.size(48.dp).testTag("menu_button"),
            shape = CircleShape,
            color = palette.frostedPill,
            border = BorderStroke(1.dp, palette.pillBorder),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.size(20.dp)) {
                    val strokeHeight = 2.4.dp.toPx()
                    val corner = CornerRadius(strokeHeight / 2f, strokeHeight / 2f)
                    val color = palette.mainText
                    // Line 1: 100% width
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(0f, size.height * 0.18f),
                        size = Size(size.width, strokeHeight),
                        cornerRadius = corner,
                    )
                    // Line 2: 72% width
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(0f, size.height * 0.48f),
                        size = Size(size.width * 0.72f, strokeHeight),
                        cornerRadius = corner,
                    )
                    // Line 3: 86% width
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(0f, size.height * 0.78f),
                        size = Size(size.width * 0.86f, strokeHeight),
                        cornerRadius = corner,
                    )
                }
            }
        }

        // Top-right circular frosted theme icon + floating frosted menu directly beneath it
        Box {
            Surface(
                onClick = { themeMenuExpanded = true },
                modifier = Modifier.size(48.dp).testTag("theme_button"),
                shape = CircleShape,
                color = if (palette.isDark) palette.menuSurface else palette.frostedPill,
                border = BorderStroke(1.dp, palette.pillBorder),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    val icon =
                        when (themeMode) {
                            2 -> Icons.Outlined.DarkMode // Moon for Dark
                            1 -> Icons.Outlined.LightMode // Sun for Light
                            else -> Icons.Outlined.PhoneAndroid // Phone for System
                        }
                    Icon(
                        imageVector = icon,
                        contentDescription = "Theme mode",
                        tint = palette.mainText,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            DropdownMenu(
                expanded = themeMenuExpanded,
                onDismissRequest = { themeMenuExpanded = false },
                offset = DpOffset(0.dp, 8.dp),
                shape = RoundedCornerShape(18.dp),
                containerColor = palette.menuSurface,
                border = BorderStroke(1.dp, palette.pillBorder),
            ) {
                val options =
                    listOf(
                        Triple(2, "Dark", Icons.Outlined.DarkMode),
                        Triple(0, "System", Icons.Outlined.PhoneAndroid),
                        Triple(1, "Light", Icons.Outlined.LightMode),
                    )
                options.forEach { (modeValue, label, iconVector) ->
                    val isSelected = themeMode == modeValue
                    Row(
                        modifier =
                            Modifier.width(168.dp)
                                .clickable {
                                    onSelectThemeMode(modeValue)
                                    themeMenuExpanded = false
                                }
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                                .testTag("theme_option_${label.lowercase()}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = iconVector,
                                contentDescription = label,
                                tint = if (isSelected) palette.accent else palette.mainText,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight =
                                    if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isSelected) palette.accent else palette.mainText,
                            )
                        }
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Outlined.Check,
                                contentDescription = "Active theme",
                                tint = palette.accent,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DnloadMainContent(
    uiState: DnloadUiState,
    palette: DnloadPalette,
    taskEntries: List<Map.Entry<Task, Task.State>>,
    showNotificationSetupRow: Boolean,
    onChooseFolder: () -> Unit,
    onRequestNotifications: () -> Unit,
    onLinkInputChanged: (String) -> Unit,
    onPasteClicked: () -> Unit,
    onClearLink: () -> Unit,
    onFetchClicked: () -> Unit,
    onMediaModeSelected: (MediaMode) -> Unit,
    onToggleSelectorPanel: (ActiveSelectorPanel) -> Unit,
    onSelectVideoQuality: (VideoQualityOption) -> Unit,
    onSelectVideoContainer: (VideoContainerOption) -> Unit,
    onSelectAudioQuality: (AudioQualityOption) -> Unit,
    onSelectAudioFormat: (AudioFormatOption) -> Unit,
    onCustomFileNameChanged: (String) -> Unit,
    onDownloadClicked: () -> Unit,
    onClearFetchedMedia: () -> Unit,
    onCancelTask: (Task) -> Unit,
    onRetryTask: (Task) -> Unit,
    onRemoveTask: (Task) -> Unit,
) {
    val focusManager = LocalFocusManager.current
    val scrollState = rememberScrollState()

    Column(
        modifier =
            Modifier.fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 1. First-launch setup card OR missing-folder prompt
            if (uiState.showFirstLaunchSetup || uiState.promptFolderBeforeDownload || !uiState.hasValidFolder) {
                FirstLaunchFolderSetupCard(
                    palette = palette,
                    hasValidFolder = uiState.hasValidFolder,
                    selectedFolderName = uiState.selectedFolderName,
                    showNotificationRow = showNotificationSetupRow,
                    onChooseFolder = onChooseFolder,
                    onRequestNotifications = onRequestNotifications,
                )
            }

            // 2. Main frosted link input card
            FrostedCard(palette = palette) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(
                        modifier =
                            Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(palette.frostedPill)
                                .border(1.dp, palette.pillBorder, RoundedCornerShape(16.dp))
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier.weight(1f).heightIn(min = 42.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (uiState.linkInput.isEmpty()) {
                                Text(
                                    text = "Paste a video link…",
                                    color = palette.secondaryText,
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                            }
                            BasicTextField(
                                value = uiState.linkInput,
                                onValueChange = onLinkInputChanged,
                                singleLine = true,
                                textStyle =
                                    TextStyle(
                                        color = palette.mainText,
                                        fontSize = 15.sp,
                                    ),
                                cursorBrush = SolidColor(palette.accent),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                keyboardActions =
                                    KeyboardActions(
                                        onGo = {
                                            focusManager.clearFocus()
                                            if (!uiState.isFetching) onFetchClicked()
                                        }
                                    ),
                                modifier =
                                    Modifier.fillMaxWidth()
                                        .padding(vertical = 8.dp)
                                        .testTag("link_input"),
                            )
                        }

                        if (uiState.linkInput.isNotEmpty()) {
                            IconButton(
                                onClick = onClearLink,
                                modifier = Modifier.size(48.dp).testTag("clear_link_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Clear link",
                                    tint = palette.secondaryText,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }

                        Surface(
                            onClick = onPasteClicked,
                            shape = RoundedCornerShape(12.dp),
                            color = palette.menuSurface,
                            border = BorderStroke(1.dp, palette.pillBorder),
                            modifier = Modifier.heightIn(min = 38.dp).testTag("paste_button"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ContentPaste,
                                    contentDescription = "Paste link",
                                    tint = palette.accent,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = "Paste",
                                    color = palette.mainText,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }

                    // Inline status or error message inside the card
                    if (!uiState.inlineMessage.isNullOrBlank()) {
                        Row(
                            modifier =
                                Modifier.fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (uiState.isInlineError) palette.errorSurface
                                        else palette.frostedPill
                                    )
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint =
                                    if (uiState.isInlineError) palette.errorColor
                                    else palette.accent,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = uiState.inlineMessage,
                                color =
                                    if (uiState.isInlineError) palette.errorColor
                                    else palette.mainText,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }

                    // Full-width primary button: Fetch
                    ScaleButton(
                        text = if (uiState.isFetching) "Fetching…" else "Fetch",
                        enabled = !uiState.isFetching,
                        isLoading = uiState.isFetching,
                        palette = palette,
                        testTag = "fetch_button",
                        onClick = {
                            focusManager.clearFocus()
                            onFetchClicked()
                        },
                    )
                }
            }

            // 3. Fetched Result Card (appears only after Fetch succeeds)
            val enterTransition =
                if (palette.reducedMotion) fadeIn(snap())
                else
                    fadeIn(tween(220)) +
                        slideInVertically(tween(220)) { it / 6 } +
                        expandVertically(tween(220))
            val exitTransition =
                if (palette.reducedMotion) fadeOut(snap())
                else fadeOut(tween(180)) + shrinkVertically(tween(180))

            AnimatedVisibility(
                visible = uiState.fetchedMedia != null,
                enter = enterTransition,
                exit = exitTransition,
            ) {
                val media = uiState.fetchedMedia
                if (media != null) {
                    FetchedMediaCard(
                        media = media,
                        palette = palette,
                        onMediaModeSelected = onMediaModeSelected,
                        onToggleSelectorPanel = onToggleSelectorPanel,
                        onSelectVideoQuality = onSelectVideoQuality,
                        onSelectVideoContainer = onSelectVideoContainer,
                        onSelectAudioQuality = onSelectAudioQuality,
                        onSelectAudioFormat = onSelectAudioFormat,
                        onCustomFileNameChanged = onCustomFileNameChanged,
                        onDownloadClicked = {
                            focusManager.clearFocus()
                            onDownloadClicked()
                        },
                        onClearFetchedMedia = onClearFetchedMedia,
                    )
                }
            }

            // 4. Active Downloads Area below main content
            val visibleTasks =
                taskEntries.filter { (_, state) ->
                    state.downloadState !is Task.DownloadState.Completed
                }
            if (visibleTasks.isNotEmpty()) {
                ActiveDownloadsSection(
                    tasks = visibleTasks,
                    palette = palette,
                    onCancelTask = onCancelTask,
                    onRetryTask = onRetryTask,
                    onRemoveTask = onRemoveTask,
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun FirstLaunchFolderSetupCard(
    palette: DnloadPalette,
    hasValidFolder: Boolean,
    selectedFolderName: String,
    showNotificationRow: Boolean,
    onChooseFolder: () -> Unit,
    onRequestNotifications: () -> Unit,
) {
    FrostedCard(palette = palette) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.FolderOpen,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(22.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text =
                            if (hasValidFolder) "Download folder: $selectedFolderName"
                            else "Choose a download folder",
                        color = palette.mainText,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text =
                            if (hasValidFolder) "Files will be saved directly to this folder."
                            else "Select where your downloaded videos and audio will be saved.",
                        color = palette.secondaryText,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            ScaleButton(
                text = "Choose download folder",
                enabled = true,
                isLoading = false,
                palette = palette,
                testTag = "choose_folder_button",
                onClick = onChooseFolder,
            )

            if (showNotificationRow) {
                HorizontalDivider(color = palette.pillBorder.copy(alpha = 0.6f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.NotificationsNone,
                            contentDescription = null,
                            tint = palette.secondaryText,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "Show download progress and completion.",
                            color = palette.secondaryText,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    TextButton(
                        onClick = onRequestNotifications,
                        modifier = Modifier.testTag("allow_notifications_button"),
                    ) {
                        Text(
                            text = "Allow",
                            color = palette.accent,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FetchedMediaCard(
    media: FetchedMediaState,
    palette: DnloadPalette,
    onMediaModeSelected: (MediaMode) -> Unit,
    onToggleSelectorPanel: (ActiveSelectorPanel) -> Unit,
    onSelectVideoQuality: (VideoQualityOption) -> Unit,
    onSelectVideoContainer: (VideoContainerOption) -> Unit,
    onSelectAudioQuality: (AudioQualityOption) -> Unit,
    onSelectAudioFormat: (AudioFormatOption) -> Unit,
    onCustomFileNameChanged: (String) -> Unit,
    onDownloadClicked: () -> Unit,
    onClearFetchedMedia: () -> Unit,
) {
    FrostedCard(palette = palette) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Top preview row: Thumbnail, Title (max 2 lines), Duration & Source domain, Clear action
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Box(
                    modifier =
                        Modifier.size(width = 96.dp, height = 64.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.frostedPill)
                            .border(1.dp, palette.pillBorder, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!media.thumbnailUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = media.thumbnailUrl,
                            contentDescription = media.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.VideoFile,
                            contentDescription = null,
                            tint = palette.secondaryText,
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = media.title,
                        color = palette.mainText,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val metaParts = buildList {
                        if (media.durationSeconds > 0) {
                            add(formatDuration(media.durationSeconds))
                        }
                        if (media.domain.isNotBlank()) {
                            add(media.domain)
                        }
                    }
                    if (metaParts.isNotEmpty()) {
                        Text(
                            text = metaParts.joinToString(" • "),
                            color = palette.secondaryText,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }

                TextButton(
                    onClick = onClearFetchedMedia,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.heightIn(min = 36.dp).testTag("clear_result_button"),
                ) {
                    Text(
                        text = "Clear",
                        color = palette.secondaryText,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }

            // Two-option segmented selector: Video | Audio
            Row(
                modifier =
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.inactiveControl)
                        .border(1.dp, palette.pillBorder, RoundedCornerShape(14.dp))
                        .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val modes =
                    listOf(
                        MediaMode.VIDEO to "Video",
                        MediaMode.AUDIO to "Audio",
                    )
                modes.forEach { (mode, label) ->
                    val selected = media.selectedMode == mode
                    val available =
                        if (mode == MediaMode.VIDEO) media.catalog.videoContainers.isNotEmpty()
                        else media.catalog.audioFormats.isNotEmpty()
                    Surface(
                        onClick = { if (available) onMediaModeSelected(mode) },
                        enabled = available,
                        modifier =
                            Modifier.weight(1f)
                                .heightIn(min = 42.dp)
                                .testTag("mode_${label.lowercase()}"),
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) palette.accent else Color.Transparent,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = label,
                                color =
                                    if (selected) palette.onAccent
                                    else if (available) palette.mainText
                                    else palette.secondaryText.copy(alpha = 0.5f),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight =
                                    if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            )
                        }
                    }
                }
            }

            // Quality & Format compact 2-control row
            val isAudio = media.selectedMode == MediaMode.AUDIO
            val currentQualityLabel =
                if (isAudio) {
                    media.selectedAudioQuality?.label ?: "Best available"
                } else {
                    media.selectedVideoQuality?.label ?: "Best available"
                }
            val currentFormatLabel =
                if (isAudio) {
                    media.selectedAudioFormat?.label ?: "M4A"
                } else {
                    media.selectedVideoContainer?.label ?: "MP4"
                }
            val currentSizeBytes =
                if (isAudio) {
                    media.selectedAudioQuality?.estimatedSizeBytes
                } else {
                    media.selectedVideoQuality?.estimatedSizeBytes
                }
            val currentSizeText =
                currentSizeBytes?.takeIf { it > 0L }?.let { StreamCatalogBuilder.formatFileSize(it) }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SelectorTriggerPill(
                    label = "Quality",
                    value = currentQualityLabel,
                    subValue = currentSizeText,
                    isActive = media.activePanel == ActiveSelectorPanel.QUALITY,
                    palette = palette,
                    modifier = Modifier.weight(1f).testTag("quality_selector"),
                    onClick = { onToggleSelectorPanel(ActiveSelectorPanel.QUALITY) },
                )

                SelectorTriggerPill(
                    label = "Format",
                    value = currentFormatLabel,
                    subValue = null,
                    isActive = media.activePanel == ActiveSelectorPanel.FORMAT,
                    palette = palette,
                    modifier = Modifier.weight(1f).testTag("format_selector"),
                    onClick = { onToggleSelectorPanel(ActiveSelectorPanel.FORMAT) },
                )
            }

            // Single Active Panel: either QUALITY or FORMAT (never both)
            if (media.activePanel == ActiveSelectorPanel.QUALITY) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = palette.menuSurface,
                    border = BorderStroke(1.dp, palette.pillBorder),
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                        if (isAudio) {
                            val activeAudioExt = media.selectedAudioFormat?.ext ?: "m4a"
                            val audioQualityOptions =
                                media.catalog.audioQualitiesByFormat[activeAudioExt].orEmpty()
                            audioQualityOptions.forEach { option ->
                                val isSelected = media.selectedAudioQuality?.id == option.id
                                val sizeStr =
                                    option.estimatedSizeBytes
                                        ?.takeIf { it > 0L }
                                        ?.let { StreamCatalogBuilder.formatFileSize(it) }
                                SelectorOptionRow(
                                    title = option.label,
                                    badge = sizeStr,
                                    warning = null,
                                    isSelected = isSelected,
                                    palette = palette,
                                    onClick = { onSelectAudioQuality(option) },
                                )
                            }
                        } else {
                            val activeVideoExt = media.selectedVideoContainer?.ext ?: "mp4"
                            val videoQualityOptions =
                                media.catalog.videoQualitiesByContainer[activeVideoExt].orEmpty()
                            videoQualityOptions.forEach { option ->
                                val isSelected = media.selectedVideoQuality?.id == option.id
                                val sizeStr =
                                    option.estimatedSizeBytes
                                        ?.takeIf { it > 0L }
                                        ?.let { StreamCatalogBuilder.formatFileSize(it) }
                                val noAudioWarning =
                                    if (!option.hasEmbeddedAudio && !media.catalog.hasAnyAudioTrack)
                                        "No audio track"
                                    else null
                                SelectorOptionRow(
                                    title = option.label,
                                    badge = sizeStr,
                                    warning = noAudioWarning,
                                    isSelected = isSelected,
                                    palette = palette,
                                    onClick = { onSelectVideoQuality(option) },
                                )
                            }
                        }
                    }
                }
            } else if (media.activePanel == ActiveSelectorPanel.FORMAT) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = palette.menuSurface,
                    border = BorderStroke(1.dp, palette.pillBorder),
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                        if (isAudio) {
                            media.catalog.audioFormats.forEach { formatOpt ->
                                val isSelected = media.selectedAudioFormat?.ext == formatOpt.ext
                                SelectorOptionRow(
                                    title = formatOpt.label,
                                    badge = if (formatOpt.isNativeStream) "Native" else "Convert",
                                    warning = formatOpt.note,
                                    isSelected = isSelected,
                                    palette = palette,
                                    onClick = { onSelectAudioFormat(formatOpt) },
                                )
                            }
                        } else {
                            media.catalog.videoContainers.forEach { containerOpt ->
                                val isSelected =
                                    media.selectedVideoContainer?.ext == containerOpt.ext
                                SelectorOptionRow(
                                    title = containerOpt.label,
                                    badge = null,
                                    warning = null,
                                    isSelected = isSelected,
                                    palette = palette,
                                    onClick = { onSelectVideoContainer(containerOpt) },
                                )
                            }
                        }
                    }
                }
            }

            // Explicit note if selected video stream has no audio track
            if (!isAudio && media.selectedVideoQuality?.hasEmbeddedAudio == false && !media.catalog.hasAnyAudioTrack) {
                Row(
                    modifier =
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.frostedPill)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.VolumeOff,
                        contentDescription = null,
                        tint = palette.secondaryText,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "No audio track in this stream.",
                        color = palette.secondaryText,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            // Custom filename (optional) field without extension
            val activeExt =
                if (isAudio) media.selectedAudioFormat?.ext ?: "m4a"
                else media.selectedVideoContainer?.ext ?: "mp4"

            Row(
                modifier =
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.frostedPill)
                        .border(1.dp, palette.pillBorder, RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (media.customFileName.isEmpty()) {
                        Text(
                            text = "File name (optional)",
                            color = palette.secondaryText,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    BasicTextField(
                        value = media.customFileName,
                        onValueChange = onCustomFileNameChanged,
                        singleLine = true,
                        textStyle =
                            TextStyle(
                                color = palette.mainText,
                                fontSize = 14.sp,
                            ),
                        cursorBrush = SolidColor(palette.accent),
                        modifier = Modifier.fillMaxWidth().testTag("filename_input"),
                    )
                }

                Text(
                    text = ".${activeExt.lowercase()}",
                    color = palette.secondaryText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                )
            }

            // Primary action: Download
            ScaleButton(
                text = "Download",
                enabled = true,
                isLoading = false,
                palette = palette,
                testTag = "download_button",
                onClick = onDownloadClicked,
            )
        }
    }
}

@Composable
private fun SelectorTriggerPill(
    label: String,
    value: String,
    subValue: String?,
    isActive: Boolean,
    palette: DnloadPalette,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 52.dp),
        shape = RoundedCornerShape(14.dp),
        color = palette.frostedPill,
        border =
            BorderStroke(
                width = if (isActive) 1.5.dp else 1.dp,
                color = if (isActive) palette.accent else palette.pillBorder,
            ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    color = palette.secondaryText,
                    style = MaterialTheme.typography.labelSmall,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = value,
                        color = palette.mainText,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!subValue.isNullOrBlank()) {
                        Text(
                            text = subValue,
                            color = palette.secondaryText,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                        )
                    }
                }
            }
            Icon(
                imageVector = Icons.Outlined.ExpandMore,
                contentDescription = label,
                tint = if (isActive) palette.accent else palette.secondaryText,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun SelectorOptionRow(
    title: String,
    badge: String?,
    warning: String?,
    isSelected: Boolean,
    palette: DnloadPalette,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = if (isSelected) palette.accent else palette.mainText,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
            )
            if (!warning.isNullOrBlank()) {
                Text(
                    text = warning,
                    color = palette.secondaryText,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!badge.isNullOrBlank()) {
                Text(
                    text = badge,
                    color = palette.secondaryText,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
            if (isSelected) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = "Selected",
                    tint = palette.accent,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun ActiveDownloadsSection(
    tasks: List<Map.Entry<Task, Task.State>>,
    palette: DnloadPalette,
    onCancelTask: (Task) -> Unit,
    onRetryTask: (Task) -> Unit,
    onRemoveTask: (Task) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = "Active downloads",
            color = palette.secondaryText,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 4.dp),
        )

        tasks.forEach { (task, state) ->
            val dlState = state.downloadState
            val stageLabel =
                when (dlState) {
                    is Task.DownloadState.Idle,
                    is Task.DownloadState.ReadyWithInfo,
                    is Task.DownloadState.FetchingInfo -> "Queued"
                    is Task.DownloadState.Running -> dlState.stage
                    is Task.DownloadState.Completed -> "Complete"
                    is Task.DownloadState.Error -> "Failed"
                    is Task.DownloadState.Canceled -> "Canceled"
                }

            val rawProgress =
                when (dlState) {
                    is Task.DownloadState.Running -> dlState.progress.coerceIn(0f, 1f)
                    is Task.DownloadState.Completed -> 1f
                    is Task.DownloadState.Canceled -> (dlState.progress ?: 0f).coerceIn(0f, 1f)
                    else -> 0f
                }

            val animatedProgress by
                animateFloatAsState(
                    targetValue = rawProgress,
                    animationSpec =
                        if (palette.reducedMotion) snap() else tween(durationMillis = 250),
                    label = "downloadProgress",
                )

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = if (palette.isDark) palette.cardGradientStart else palette.frostedPill,
                border = BorderStroke(1.dp, palette.pillBorder),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text =
                                    task.preferences.newTitle.ifBlank {
                                        state.viewState.title.ifBlank { task.url }
                                    },
                                color = palette.mainText,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val subText =
                                when (dlState) {
                                    is Task.DownloadState.Error ->
                                        dlState.errorMessage.ifBlank { "Download failed." }
                                    is Task.DownloadState.Running -> {
                                        val pct = (rawProgress * 100).toInt()
                                        if (pct > 0) "$stageLabel • $pct%" else stageLabel
                                    }
                                    else -> stageLabel
                                }
                            Text(
                                text = subText,
                                color =
                                    if (dlState is Task.DownloadState.Error) palette.errorColor
                                    else palette.secondaryText,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (
                                dlState is Task.DownloadState.Error ||
                                    dlState is Task.DownloadState.Canceled
                            ) {
                                IconButton(
                                    onClick = { onRetryTask(task) },
                                    modifier = Modifier.size(40.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Refresh,
                                        contentDescription = "Retry download",
                                        tint = palette.accent,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                IconButton(
                                    onClick = { onRemoveTask(task) },
                                    modifier = Modifier.size(40.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = "Remove task",
                                        tint = palette.secondaryText,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            } else {
                                TextButton(
                                    onClick = { onCancelTask(task) },
                                    modifier = Modifier.heightIn(min = 36.dp),
                                ) {
                                    Text(
                                        text = "Cancel",
                                        color = palette.secondaryText,
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                }
                            }
                        }
                    }

                    if (
                        dlState is Task.DownloadState.Running ||
                            dlState is Task.DownloadState.Idle ||
                            dlState is Task.DownloadState.ReadyWithInfo ||
                            dlState is Task.DownloadState.FetchingInfo
                    ) {
                        LinearProgressIndicator(
                            progress = { animatedProgress },
                            modifier =
                                Modifier.fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                            color = palette.accent,
                            trackColor = palette.pillBorder.copy(alpha = 0.45f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DnloadDrawerContent(
    uiState: DnloadUiState,
    palette: DnloadPalette,
    onSelectDestination: (DnloadDestination) -> Unit,
    onPickDownloadFolder: () -> Unit,
    onUpdateEngine: () -> Unit,
) {
    Column(
        modifier =
            Modifier.fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Dnload",
                color = palette.mainText,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            )

            DrawerNavItem(
                icon = Icons.Outlined.Download,
                label = "Downloads",
                subtitle = null,
                selected = uiState.destination == DnloadDestination.DOWNLOADS,
                palette = palette,
                testTag = "drawer_downloads",
                onClick = { onSelectDestination(DnloadDestination.DOWNLOADS) },
            )

            DrawerNavItem(
                icon = Icons.Outlined.History,
                label = "History",
                subtitle = null,
                selected = uiState.destination == DnloadDestination.HISTORY,
                palette = palette,
                testTag = "drawer_history",
                onClick = { onSelectDestination(DnloadDestination.HISTORY) },
            )

            DrawerNavItem(
                icon = Icons.Outlined.FolderOpen,
                label = "Download folder",
                subtitle = uiState.selectedFolderName,
                selected = false,
                palette = palette,
                testTag = "drawer_folder",
                onClick = onPickDownloadFolder,
            )

            DrawerNavItem(
                icon = Icons.Outlined.Description,
                label = "Open-source licences",
                subtitle = null,
                selected = uiState.destination == DnloadDestination.LICENCES,
                palette = palette,
                testTag = "drawer_licences",
                onClick = { onSelectDestination(DnloadDestination.LICENCES) },
            )
        }

        // Small engine-update maintenance item at bottom of drawer
        Surface(
            onClick = onUpdateEngine,
            enabled = !uiState.isUpdatingEngine,
            shape = RoundedCornerShape(14.dp),
            color = palette.frostedPill,
            border = BorderStroke(1.dp, palette.pillBorder),
            modifier = Modifier.fillMaxWidth().testTag("drawer_update_engine"),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (uiState.isUpdatingEngine) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = palette.accent,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.Sync,
                        contentDescription = "Update engine",
                        tint = palette.accent,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Update download engine",
                        color = palette.mainText,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text =
                            uiState.engineUpdateMessage
                                ?: "yt-dlp: ${uiState.engineVersion}",
                        color = palette.secondaryText,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun DrawerNavItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    subtitle: String?,
    selected: Boolean,
    palette: DnloadPalette,
    testTag: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) palette.frostedPill else Color.Transparent,
        border = if (selected) BorderStroke(1.dp, palette.pillBorder) else null,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(testTag),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) palette.accent else palette.mainText,
                modifier = Modifier.size(20.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    color = if (selected) palette.accent else palette.mainText,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        color = palette.secondaryText,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun DnloadHistoryScreen(
    entries: List<DnloadHistoryEntry>,
    palette: DnloadPalette,
    onBack: () -> Unit,
    onOpenEntry: (DnloadHistoryEntry) -> Unit,
    onRetryEntry: (DnloadHistoryEntry) -> Unit,
    onRemoveEntry: (String) -> Unit,
) {
    val dateFormat = remember { SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(48.dp).testTag("history_back_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "Back",
                    tint = palette.mainText,
                )
            }
            Text(
                text = "History",
                color = palette.mainText,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }

        if (entries.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "No downloads yet.",
                    color = palette.secondaryText,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(entries, key = { it.id }) { item ->
                    val fileExists =
                        remember(item.filePathOrUri) {
                            item.state == DnloadHistoryState.COMPLETED &&
                                FileUtil.existsAndNonEmpty(item.filePathOrUri)
                        }
                    Surface(
                        onClick = {
                            if (item.state == DnloadHistoryState.COMPLETED) {
                                onOpenEntry(item)
                            }
                        },
                        shape = RoundedCornerShape(18.dp),
                        color =
                            if (palette.isDark) palette.cardGradientStart else palette.frostedPill,
                        border = BorderStroke(1.dp, palette.pillBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier =
                                    Modifier.size(52.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(palette.menuSurface)
                                        .border(1.dp, palette.pillBorder, RoundedCornerShape(12.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (item.thumbnailUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = item.thumbnailUrl,
                                        contentDescription = item.filename,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Icon(
                                        imageVector =
                                            if (item.isAudio) Icons.Outlined.AudioFile
                                            else Icons.Outlined.VideoFile,
                                        contentDescription = null,
                                        tint = palette.accent,
                                    )
                                }
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = item.filename,
                                    color = palette.mainText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )

                                val typeAndFormat =
                                    "${if (item.isAudio) "Audio" else "Video"} • ${item.formatLabel}"
                                val sizeStr =
                                    if (item.sizeBytes > 0L)
                                        StreamCatalogBuilder.formatFileSize(item.sizeBytes)
                                    else ""
                                val dateStr = dateFormat.format(Date(item.timestamp))
                                val statusStr =
                                    when (item.state) {
                                        DnloadHistoryState.COMPLETED ->
                                            if (fileExists) "Complete" else "File unavailable"
                                        DnloadHistoryState.FAILED -> "Failed"
                                        DnloadHistoryState.INTERRUPTED -> "Interrupted"
                                    }

                                val metaText =
                                    listOf(typeAndFormat, sizeStr, dateStr, statusStr)
                                        .filter { it.isNotBlank() }
                                        .joinToString(" • ")

                                Text(
                                    text = metaText,
                                    color =
                                        if (item.state == DnloadHistoryState.FAILED)
                                            palette.errorColor
                                        else palette.secondaryText,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                if (
                                    item.state == DnloadHistoryState.FAILED ||
                                        item.state == DnloadHistoryState.INTERRUPTED ||
                                        !fileExists
                                ) {
                                    IconButton(
                                        onClick = { onRetryEntry(item) },
                                        modifier = Modifier.size(40.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Refresh,
                                            contentDescription = "Retry",
                                            tint = palette.accent,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { onRemoveEntry(item.id) },
                                    modifier = Modifier.size(40.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "Remove from history",
                                        tint = palette.secondaryText,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DnloadLicencesScreen(
    palette: DnloadPalette,
    onBack: () -> Unit,
) {
    val licences =
        remember {
            listOf(
                Triple(
                    "Seal (Upstream Base Project)",
                    "Copyright © 2022–2024 JunkFood02 and contributors",
                    "Licensed under the GNU General Public License v3.0 (GPLv3). Dnload is a minimal modified fork preserving the upstream extraction and media engine.",
                ),
                Triple(
                    "yt-dlp",
                    "yt-dlp contributors",
                    "The Unlicense / Public Domain.",
                ),
                Triple(
                    "youtubedl-android",
                    "Copyright © yausername",
                    "GNU General Public License v3.0 (GPLv3).",
                ),
                Triple(
                    "FFmpeg",
                    "FFmpeg developers",
                    "GNU Lesser General Public License (LGPL) v2.1+ / GPLv3.",
                ),
                Triple(
                    "aria2",
                    "Copyright © Tatsuhiro Tsujikawa",
                    "GNU General Public License v2.0+.",
                ),
                Triple(
                    "AndroidX & Jetpack Compose",
                    "Copyright © The Android Open Source Project",
                    "Apache License 2.0.",
                ),
                Triple(
                    "MMKV",
                    "Copyright © Tencent",
                    "BSD 3-Clause License.",
                ),
                Triple(
                    "Koin, Coil, OkHttp & Kotlinx",
                    "InsertKoinIO, Coil Contributors, Square Inc., JetBrains",
                    "Apache License 2.0.",
                ),
            )
        }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(48.dp).testTag("licences_back_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "Back",
                    tint = palette.mainText,
                )
            }
            Text(
                text = "Open-source licences",
                color = palette.mainText,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(licences) { (name, author, licenseText) ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (palette.isDark) palette.cardGradientStart else palette.frostedPill,
                    border = BorderStroke(1.dp, palette.pillBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = name,
                            color = palette.mainText,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = author,
                            color = palette.accent,
                            style = MaterialTheme.typography.labelMedium,
                        )
                        Text(
                            text = licenseText,
                            color = palette.secondaryText,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaylistSelectionSheetContent(
    state: PlaylistSelectionState,
    palette: DnloadPalette,
    onToggleItem: (Int) -> Unit,
    onSelectAll: () -> Unit,
    onModeChanged: (MediaMode) -> Unit,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    Column(
        modifier =
            Modifier.fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = state.playlistTitle,
                    color = palette.mainText,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${state.selectedIndices.size} of ${state.entries.size} selected",
                    color = palette.secondaryText,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            TextButton(onClick = onSelectAll) {
                Text(
                    text = "Select all",
                    color = palette.accent,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        // Video / Audio selector for multi-item download
        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.inactiveControl)
                    .border(1.dp, palette.pillBorder, RoundedCornerShape(12.dp))
                    .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf(MediaMode.VIDEO to "Video", MediaMode.AUDIO to "Audio").forEach { (mode, label) ->
                val selected = state.selectedMode == mode
                Surface(
                    onClick = { onModeChanged(mode) },
                    modifier = Modifier.weight(1f).heightIn(min = 38.dp),
                    shape = RoundedCornerShape(8.dp),
                    color = if (selected) palette.accent else Color.Transparent,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = label,
                            color = if (selected) palette.onAccent else palette.mainText,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(state.entries.size) { idx ->
                val index1Based = idx + 1
                val entry = state.entries[idx]
                val checked = state.selectedIndices.contains(index1Based)
                Surface(
                    onClick = { onToggleItem(index1Based) },
                    shape = RoundedCornerShape(12.dp),
                    color = palette.frostedPill,
                    border = BorderStroke(1.dp, palette.pillBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { onToggleItem(index1Based) },
                            colors =
                                CheckboxDefaults.colors(
                                    checkedColor = palette.accent,
                                    checkmarkColor = palette.onAccent,
                                ),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.title ?: "Item $index1Based",
                                color = palette.mainText,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val dur = entry.duration?.toInt() ?: 0
                            if (dur > 0) {
                                Text(
                                    text = formatDuration(dur),
                                    color = palette.secondaryText,
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TextButton(
                onClick = onCancel,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            ) {
                Text("Cancel", color = palette.secondaryText)
            }
            ScaleButton(
                text =
                    if (state.selectedIndices.size == 1) "Inspect item"
                    else "Download (${state.selectedIndices.size})",
                enabled = state.selectedIndices.isNotEmpty(),
                isLoading = false,
                palette = palette,
                testTag = "confirm_playlist_button",
                modifier = Modifier.weight(2f),
                onClick = onConfirm,
            )
        }
    }
}

@Composable
private fun FrostedCard(
    palette: DnloadPalette,
    content: @Composable () -> Unit,
) {
    val brush =
        Brush.verticalGradient(
            colors = listOf(palette.cardGradientStart, palette.cardGradientEnd)
        )
    Box(
        modifier =
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(brush)
                .border(1.dp, palette.cardBorder, RoundedCornerShape(24.dp)),
    ) {
        content()
    }
}

@Composable
private fun ScaleButton(
    text: String,
    enabled: Boolean,
    isLoading: Boolean,
    palette: DnloadPalette,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by
        animateFloatAsState(
            targetValue = if (isPressed && !palette.reducedMotion) 0.98f else 1f,
            animationSpec = if (palette.reducedMotion) snap() else tween(100),
            label = "buttonScale",
        )

    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(16.dp),
        colors =
            ButtonDefaults.buttonColors(
                containerColor = palette.accent,
                contentColor = palette.onAccent,
                disabledContainerColor = palette.accent.copy(alpha = 0.55f),
                disabledContentColor = palette.onAccent.copy(alpha = 0.8f),
            ),
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .scale(scale)
                .testTag(testTag),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = palette.onAccent,
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

private fun formatDuration(totalSeconds: Int): String {
    if (totalSeconds <= 0) return ""
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}
