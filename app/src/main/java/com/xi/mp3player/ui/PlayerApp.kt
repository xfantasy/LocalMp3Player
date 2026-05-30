package com.xi.mp3player.ui

import android.Manifest
import android.content.res.Configuration
import android.content.pm.PackageManager
import android.os.Build
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.composed
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.LocalIndication
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.max
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.xi.mp3player.R
import com.xi.mp3player.model.PlayMode
import com.xi.mp3player.model.PlaylistFolder
import com.xi.mp3player.model.SortType
import com.xi.mp3player.model.Track
import com.xi.mp3player.util.TrackTextFormatter
import java.util.Date
import kotlin.math.roundToLong

@Composable
fun PlayerApp(viewModel: AppViewModel) {
    val navController = rememberNavController()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var hasAutoPrompted by remember { mutableStateOf(false) }
    var hasNotificationPrompted by remember { mutableStateOf(false) }

    val storagePermission = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
    }
    val notificationPermission = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.POST_NOTIFICATIONS
        } else {
            null
        }
    }

    fun hasStoragePermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            storagePermission
        ) == PackageManager.PERMISSION_GRANTED
    }
    fun hasNotificationPermission(): Boolean {
        val permission = notificationPermission ?: return true
        return ContextCompat.checkSelfPermission(
            context,
            permission
        ) == PackageManager.PERMISSION_GRANTED
    }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            viewModel.addRootFolder(uri)
        }
    }
    val openFolderPicker = rememberUpdatedState(newValue = { launcher.launch(null) })
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            openFolderPicker.value.invoke()
        }
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }

    fun requestPermissionThenOpenFolder() {
        if (hasStoragePermission()) {
            openFolderPicker.value.invoke()
        } else {
            permissionLauncher.launch(storagePermission)
        }
    }

    LaunchedEffect(uiState.areRootFoldersLoaded, uiState.rootFolders.size) {
        if (!hasAutoPrompted && uiState.areRootFoldersLoaded && uiState.rootFolders.isEmpty()) {
            hasAutoPrompted = true
            requestPermissionThenOpenFolder()
        }
    }
    LaunchedEffect(notificationPermission, hasNotificationPrompted) {
        if (!hasNotificationPrompted && notificationPermission != null && !hasNotificationPermission()) {
            hasNotificationPrompted = true
            notificationPermissionLauncher.launch(notificationPermission)
        }
    }

    NavHost(navController = navController, startDestination = "home") {
        composable(
            route = "home",
            enterTransition = { fadeIn(animationSpec = tween(120)) },
            exitTransition = {
                slideOutHorizontally(
                    targetOffsetX = { -it / 3 },
                    animationSpec = tween(280)
                ) + fadeOut(animationSpec = tween(180))
            },
            popEnterTransition = {
                slideInHorizontally(
                    initialOffsetX = { -it / 3 },
                    animationSpec = tween(280)
                ) + fadeIn(animationSpec = tween(180))
            },
            popExitTransition = { fadeOut(animationSpec = tween(120)) }
        ) {
            HomeScreen(
                viewModel = viewModel,
                onAddFolder = { requestPermissionThenOpenFolder() },
                onOpenPlaylist = { playlist ->
                    viewModel.openPlaylist(playlist.id)
                    navController.navigate("tracks")
                },
                onPlayPlaylist = { playlist ->
                    navController.navigate("player")
                    viewModel.startPlaylistAsync(playlist)
                }
            )
        }
        composable(
            route = "tracks",
            enterTransition = {
                slideInHorizontally(
                    initialOffsetX = { it / 2 },
                    animationSpec = tween(280)
                ) + fadeIn(animationSpec = tween(180))
            },
            exitTransition = {
                slideOutHorizontally(
                    targetOffsetX = { -it / 3 },
                    animationSpec = tween(280)
                ) + fadeOut(animationSpec = tween(180))
            },
            popEnterTransition = {
                slideInHorizontally(
                    initialOffsetX = { -it / 3 },
                    animationSpec = tween(280)
                ) + fadeIn(animationSpec = tween(180))
            },
            popExitTransition = {
                slideOutHorizontally(
                    targetOffsetX = { it / 2 },
                    animationSpec = tween(280)
                ) + fadeOut(animationSpec = tween(180))
            }
        ) {
            PlaylistDetailScreen(
                viewModel = viewModel,
                navController = navController,
                onPlayTrack = { playlist, track ->
                    navController.navigate("player")
                    viewModel.startPlaylistFromTrackAsync(playlist, track)
                }
            )
        }
        composable(
            route = "player",
            enterTransition = {
                slideInHorizontally(
                    initialOffsetX = { it / 2 },
                    animationSpec = tween(280)
                ) + fadeIn(animationSpec = tween(180))
            },
            exitTransition = {
                slideOutHorizontally(
                    targetOffsetX = { -it / 3 },
                    animationSpec = tween(280)
                ) + fadeOut(animationSpec = tween(180))
            },
            popEnterTransition = {
                slideInHorizontally(
                    initialOffsetX = { -it / 3 },
                    animationSpec = tween(280)
                ) + fadeIn(animationSpec = tween(180))
            },
            popExitTransition = {
                slideOutHorizontally(
                    targetOffsetX = { it / 2 },
                    animationSpec = tween(280)
                ) + fadeOut(animationSpec = tween(180))
            }
        ) {
            PlayerScreen(
                viewModel = viewModel,
                navController = navController
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeScreen(
    viewModel: AppViewModel,
    onAddFolder: () -> Unit,
    onOpenPlaylist: (PlaylistFolder) -> Unit,
    onPlayPlaylist: (PlaylistFolder) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val recentItems = remember(uiState.playlists) { buildRecentPlayItems(uiState.playlists) }
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val contentHorizontalPadding = if (isLandscape) 20.dp else 12.dp
    val cardMinHeight = if (isLandscape) 98.dp else 112.dp
    val actionButtonSize = if (isLandscape) 52.dp else UiTokens.listActionButtonSize

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            CenterAlignedTopAppBar(
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = Color.Transparent,
                    titleContentColor = Color(0xFFF2F3F5),
                    actionIconContentColor = Color(0xFFE8EAEE)
                ),
                title = { Text(stringResource(R.string.playlists_title), fontWeight = FontWeight.SemiBold) },
                actions = {
                    GlassTopIconButton(
                        onClick = { viewModel.manualRefresh() },
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.cd_refresh))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    GlassTopIconButton(
                        onClick = onAddFolder,
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = stringResource(R.string.cd_add_folder))
                    }
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(playerBackgroundBrush())
                .padding(padding)
        ) {
            if (uiState.isLoading && uiState.playlists.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = Color.White)
                }
                return@Box
            }

            if (uiState.playlists.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    GlassPanelCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = stringResource(R.string.no_audio_folder_title),
                                color = Color(0xFFEFF1F4),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(onClick = onAddFolder) {
                                Text(stringResource(R.string.add_folder))
                            }
                        }
                    }
                }
                return@Box
            }

            val listState = rememberLazyListState()
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        start = contentHorizontalPadding,
                        top = 10.dp,
                        end = contentHorizontalPadding + 16.dp,
                        bottom = 10.dp
                    ),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                if (uiState.isLoading) {
                    item {
                        GlassPanelCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                                Text(
                                    text = stringResource(R.string.scanning),
                                    color = UiTokens.secondaryText,
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Spacer(modifier = Modifier.height(5.dp))
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(3.dp),
                                    color = Color(0xFFA1F0B9),
                                    trackColor = Color(0x334B7C59)
                                )
                            }
                        }
                    }
                }
                if (!uiState.isLoading && uiState.isMetadataIndexing) {
                    item {
                        GlassPanelCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = stringResource(R.string.metadata_enriching_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = UiTokens.secondaryText,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
                item {
                    GlassPanelCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(R.string.car_mode_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = UiTokens.tertiaryText,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            maxLines = if (isLandscape) 1 else 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (recentItems.isNotEmpty()) {
                    item {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.recent_played),
                            style = MaterialTheme.typography.titleSmall,
                            color = UiTokens.secondaryText,
                            modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 2.dp)
                        )
                    }
                    items(recentItems) { item ->
                        GlassPanelCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                GlassRoundActionButton(
                                    onClick = { onPlayPlaylist(item.playlist) },
                                    size = 48.dp
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = stringResource(R.string.cd_play_recent),
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.trackName,
                                        color = UiTokens.primaryText,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "${item.playlist.name} · ${formatLastPlayed(item.lastPlayedAt, stringResource(R.string.never_played))}",
                                        color = UiTokens.tertiaryText,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
                items(uiState.playlists, key = { it.id }) { playlist ->
                    GlassPanelCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = cardMinHeight)
                            .clickable { onOpenPlaylist(playlist) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    horizontal = if (isLandscape) 22.dp else 20.dp,
                                    vertical = if (isLandscape) 13.dp else 16.dp
                                ),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = playlist.name,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = UiTokens.primaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(7.dp))
                                Text(
                                    text = stringResource(R.string.last_played_file, lastPlayedTrackName(playlist)),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = UiTokens.secondaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    lineHeight = 20.sp
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                val lastPlayedAt = playlist.state?.lastPlayedAt
                                Text(
                                    text = stringResource(
                                        R.string.last_played_time,
                                        formatLastPlayed(lastPlayedAt, stringResource(R.string.never_played))
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = UiTokens.tertiaryText,
                                    maxLines = 1,
                                    lineHeight = 18.sp
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                GlassRoundActionButton(
                                    onClick = { onPlayPlaylist(playlist) },
                                    size = actionButtonSize
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = stringResource(R.string.cd_play),
                                        modifier = Modifier.size(30.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            ScrollTrackIndicator(
                listState = listState,
                totalItems = uiState.playlists.size,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .padding(
                        end = if (isLandscape) 10.dp else 7.dp,
                        top = if (isLandscape) 78.dp else 92.dp,
                        bottom = 20.dp
                    )
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlaylistDetailScreen(
    viewModel: AppViewModel,
    navController: NavHostController,
    onPlayTrack: (PlaylistFolder, Track) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val playlist = viewModel.selectedPlaylist()
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            CenterAlignedTopAppBar(
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = Color.Transparent,
                    titleContentColor = Color(0xFFF2F3F5),
                    navigationIconContentColor = Color(0xFFE8EAEE)
                ),
                title = { Text(playlist?.name ?: stringResource(R.string.list_title_fallback)) },
                navigationIcon = {
                    GlassTopIconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(playerBackgroundBrush())
                .padding(padding)
        ) {
            if (playlist == null) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(stringResource(R.string.no_playlist_selected), color = Color(0xFFEFF1F4))
                }
                return@Box
            }

            val tracks = viewModel.sortedTracks(playlist)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = if (isLandscape) 20.dp else 12.dp)
            ) {
                val tracksListState = rememberLazyListState()
                Column(
                    modifier = Modifier.fillMaxSize()
                ) {
                    Spacer(modifier = Modifier.height(if (isLandscape) 6.dp else 10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SortType.entries.forEach { type ->
                            FilterChip(
                                selected = uiState.sortType == type,
                                onClick = { viewModel.updateSort(type) },
                                label = { Text(sortTypeLabel(type)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = UiTokens.glassSurface,
                                    labelColor = UiTokens.secondaryText,
                                    selectedContainerColor = Color(0x33FFFFFF),
                                    selectedLabelColor = UiTokens.primaryText
                                )
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(if (isLandscape) 8.dp else 10.dp))
                    LazyColumn(
                        state = tracksListState,
                        modifier = Modifier.padding(end = if (isLandscape) 16.dp else 12.dp)
                    ) {
                        items(
                            items = tracks,
                            key = { it.uri }
                        ) { track ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onPlayTrack(playlist, track)
                                    }
                                    .padding(horizontal = 4.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(if (isLandscape) 54.dp else 52.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = track.title ?: track.fileName,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = UiTokens.primaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                HorizontalDivider(
                                    color = Color(0x2BFFFFFF),
                                    thickness = 1.dp
                                )
                            }
                        }
                    }
                }

                ScrollTrackIndicator(
                    listState = tracksListState,
                    totalItems = tracks.size,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight()
                        .padding(
                            end = if (isLandscape) 10.dp else 7.dp,
                            top = if (isLandscape) 78.dp else 92.dp,
                            bottom = 20.dp
                        )
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayerScreen(
    viewModel: AppViewModel,
    navController: NavHostController
) {
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val currentPosition by viewModel.currentPosition.collectAsStateWithLifecycle()
    val duration by viewModel.duration.collectAsStateWithLifecycle()
    val playMode by viewModel.playMode.collectAsStateWithLifecycle()
    val currentTrack = viewModel.currentTrack()
    val currentPlaylist = viewModel.currentPlaylist()
    var sliderPosition by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    LaunchedEffect(currentPosition, duration, isDragging) {
        if (!isDragging) {
            sliderPosition = if (duration > 0L) {
                currentPosition.coerceIn(0L, duration).toFloat()
            } else {
                0f
            }
        }
    }
    val displaySliderValue = if (isDragging) {
        sliderPosition
    } else {
        if (duration > 0L) currentPosition.coerceIn(0L, duration).toFloat() else 0f
    }
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(playerBackgroundBrush())
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(
                    horizontal = if (isLandscape) 26.dp else 18.dp,
                    vertical = if (isLandscape) 8.dp else 10.dp
                )
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlassTopIconButton(onClick = { navController.popBackStack() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                }
                Text(
                    text = currentPlaylist?.name ?: stringResource(R.string.now_playing),
                    modifier = Modifier
                        .weight(1f)
                        .padding(
                            start = if (isLandscape) 12.dp else 10.dp,
                            end = if (isLandscape) 0.dp else 10.dp
                        ),
                    color = UiTokens.primaryText,
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = if (isLandscape) 18.sp else 17.sp),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = if (isLandscape) TextAlign.Start else TextAlign.Center
                )
                if (!isLandscape) {
                    Box(modifier = Modifier.size(UiTokens.topBarButtonSize))
                }
            }

            Spacer(modifier = Modifier.height(if (isLandscape) 6.dp else 10.dp))

            if (isLandscape) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(22.dp)
                ) {
                    PlayerTrackInfoAndProgress(
                        currentTrack = currentTrack,
                        currentPlaylist = currentPlaylist,
                        currentPosition = currentPosition,
                        duration = duration,
                        displaySliderValue = displaySliderValue,
                        onSliderChanged = {
                            isDragging = true
                            sliderPosition = it
                        },
                        onSliderFinished = {
                            viewModel.seekTo(sliderPosition.roundToLong())
                            isDragging = false
                        },
                        modifier = Modifier
                            .weight(0.46f)
                            .fillMaxHeight(),
                        compact = true
                    )

                    Box(
                        modifier = Modifier
                            .weight(0.54f)
                            .fillMaxHeight()
                    ) {
                        Column(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .offset(y = (-30).dp),
                            verticalArrangement = Arrangement.Center
                        ) {
                            PlayerSeekAndModeRow(
                                mode = playMode,
                                onModeSelected = { viewModel.setPlayMode(it) },
                                onSeekBackward = { viewModel.seekBy(-15_000L) },
                                onSeekForward = { viewModel.seekBy(15_000L) },
                                modeToggleHorizontalPadding = 10.dp,
                                useWideTouch = true
                            )
                            Spacer(modifier = Modifier.height(30.dp))
                            PlayerTransportControls(
                                isPlaying = isPlaying,
                                onPrevious = { viewModel.playPrevious() },
                                onTogglePlay = { viewModel.togglePlayPause() },
                                onNext = { viewModel.playNext() },
                                sideOffset = 152.dp
                            )
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    Spacer(modifier = Modifier.weight(0.24f))
                    PlayerTrackInfoAndProgress(
                        currentTrack = currentTrack,
                        currentPlaylist = currentPlaylist,
                        currentPosition = currentPosition,
                        duration = duration,
                        displaySliderValue = displaySliderValue,
                        onSliderChanged = {
                            isDragging = true
                            sliderPosition = it
                        },
                        onSliderFinished = {
                            viewModel.seekTo(sliderPosition.roundToLong())
                            isDragging = false
                        },
                        modifier = Modifier.fillMaxWidth(),
                        compact = false
                    )

                    Spacer(modifier = Modifier.height(22.dp))
                    PlayerSeekAndModeRow(
                        mode = playMode,
                        onModeSelected = { viewModel.setPlayMode(it) },
                        onSeekBackward = { viewModel.seekBy(-15_000L) },
                        onSeekForward = { viewModel.seekBy(15_000L) },
                        modeToggleHorizontalPadding = 8.dp,
                        useWideTouch = false
                    )

                    Spacer(modifier = Modifier.height(28.dp))
                    PlayerTransportControls(
                        isPlaying = isPlaying,
                        onPrevious = { viewModel.playPrevious() },
                        onTogglePlay = { viewModel.togglePlayPause() },
                        onNext = { viewModel.playNext() },
                        sideOffset = UiTokens.sideControlCenterOffset
                    )

                    Spacer(modifier = Modifier.weight(0.30f))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayerTrackInfoAndProgress(
    currentTrack: Track?,
    currentPlaylist: PlaylistFolder?,
    currentPosition: Long,
    duration: Long,
    displaySliderValue: Float,
    onSliderChanged: (Float) -> Unit,
    onSliderFinished: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean
) {
    if (compact) {
        Box(
            modifier = modifier.fillMaxHeight()
        ) {
            Column(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = currentTrack?.title ?: currentTrack?.fileName ?: stringResource(R.string.not_started),
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontSize = 36.sp,
                        lineHeight = 41.sp
                    ),
                    fontWeight = FontWeight.Bold,
                    color = UiTokens.primaryText,
                    minLines = 1,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = TrackTextFormatter.buildTrackSummaryLine(currentTrack, currentPlaylist),
                    color = UiTokens.secondaryText,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 18.sp,
                        lineHeight = 24.sp
                    ),
                    minLines = 1,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(28.dp))
                Slider(
                    value = displaySliderValue,
                    onValueChange = onSliderChanged,
                    onValueChangeFinished = onSliderFinished,
                    valueRange = 0f..duration.coerceAtLeast(1L).toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = Color.White,
                        inactiveTrackColor = Color(0x53FFFFFF)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(TrackTextFormatter.formatDuration(currentPosition), color = UiTokens.secondaryText)
                    Text(TrackTextFormatter.formatDuration(duration), color = UiTokens.secondaryText)
                }
            }
        }
    } else {
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.Top
        ) {
            Text(
                text = currentTrack?.title ?: currentTrack?.fileName ?: stringResource(R.string.not_started),
                style = MaterialTheme.typography.headlineLarge.copy(
                    fontSize = 35.sp,
                    lineHeight = 40.sp
                ),
                fontWeight = FontWeight.Bold,
                color = UiTokens.primaryText,
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = TrackTextFormatter.buildTrackSummaryLine(currentTrack, currentPlaylist),
                color = UiTokens.secondaryText,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 20.sp,
                    lineHeight = 26.sp
                ),
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(20.dp))
            Slider(
                value = displaySliderValue,
                onValueChange = onSliderChanged,
                onValueChangeFinished = onSliderFinished,
                valueRange = 0f..duration.coerceAtLeast(1L).toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = Color.White,
                    inactiveTrackColor = Color(0x53FFFFFF)
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(TrackTextFormatter.formatDuration(currentPosition), color = UiTokens.secondaryText)
                Text(TrackTextFormatter.formatDuration(duration), color = UiTokens.secondaryText)
            }
        }
    }
}

@Composable
private fun PlayerSeekAndModeRow(
    mode: PlayMode,
    onModeSelected: (PlayMode) -> Unit,
    onSeekBackward: () -> Unit,
    onSeekForward: () -> Unit,
    modeToggleHorizontalPadding: androidx.compose.ui.unit.Dp,
    useWideTouch: Boolean
) {
    val slotWidth = if (useWideTouch) UiTokens.controlButtonSlotWidthLandscape else UiTokens.controlButtonSlotWidth
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (useWideTouch) 84.dp else 88.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.Center),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.width(slotWidth),
                contentAlignment = Alignment.CenterStart
            ) {
                Seek15IconButton(
                    onClick = onSeekBackward,
                    isBackward = true,
                    wideTouch = useWideTouch
                )
            }
            GlassModeToggle(
                mode = mode,
                onModeSelected = onModeSelected,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = modeToggleHorizontalPadding)
            )
            Box(
                modifier = Modifier.width(slotWidth),
                contentAlignment = Alignment.CenterEnd
            ) {
                Seek15IconButton(
                    onClick = onSeekForward,
                    isBackward = false,
                    wideTouch = useWideTouch
                )
            }
        }
    }
}

@Composable
private fun PlayerTransportControls(
    isPlaying: Boolean,
    onPrevious: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    sideOffset: androidx.compose.ui.unit.Dp
) {
    val previousInteraction = remember { MutableInteractionSource() }
    val previousPressed by previousInteraction.collectIsPressedAsState()
    val previousScale by animateFloatAsState(
        targetValue = if (previousPressed) 0.92f else 1f,
        animationSpec = tween(durationMillis = 110),
        label = "prev_btn_scale"
    )

    val playInteraction = remember { MutableInteractionSource() }
    val playPressed by playInteraction.collectIsPressedAsState()
    val playScale by animateFloatAsState(
        targetValue = if (playPressed) 0.95f else 1f,
        animationSpec = tween(durationMillis = 110),
        label = "play_btn_scale"
    )
    val playOverlayAlpha by animateFloatAsState(
        targetValue = if (playPressed) 0.34f else 0.16f,
        animationSpec = tween(durationMillis = 140),
        label = "play_btn_overlay_alpha"
    )

    val nextInteraction = remember { MutableInteractionSource() }
    val nextPressed by nextInteraction.collectIsPressedAsState()
    val nextScale by animateFloatAsState(
        targetValue = if (nextPressed) 0.92f else 1f,
        animationSpec = tween(durationMillis = 110),
        label = "next_btn_scale"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(170.dp),
        contentAlignment = Alignment.Center
    ) {
        IconButton(
            onClick = onPrevious,
            modifier = Modifier
                .align(Alignment.Center)
                .offset(x = -sideOffset)
                .size(UiTokens.sideControlButtonTouchSize)
                .graphicsLayer {
                    scaleX = previousScale
                    scaleY = previousScale
                },
            interactionSource = previousInteraction,
            colors = IconButtonDefaults.iconButtonColors(
                containerColor = Color.Transparent,
                contentColor = UiTokens.primaryText
            )
        ) {
            Icon(
                Icons.Rounded.SkipPrevious,
                contentDescription = stringResource(R.string.cd_previous),
                modifier = Modifier.size(58.dp)
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(156.dp)
                .background(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0x45FFFFFF),
                            Color(0x12FFFFFF),
                            Color.Transparent
                        )
                    ),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            IconButton(
                onClick = onTogglePlay,
                modifier = Modifier
                    .size(142.dp)
                    .graphicsLayer {
                        scaleX = playScale
                        scaleY = playScale
                    }
                    .clip(CircleShape)
                    .border(2.dp, UiTokens.glassStrokeStrong, CircleShape),
                interactionSource = playInteraction,
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = Color.Transparent,
                    contentColor = UiTokens.primaryText
                )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            color = UiTokens.glassSurface.copy(alpha = playOverlayAlpha),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) {
                            stringResource(R.string.cd_pause)
                        } else {
                            stringResource(R.string.cd_play)
                        },
                        modifier = Modifier.size(68.dp)
                    )
                }
            }
        }

        IconButton(
            onClick = onNext,
            modifier = Modifier
                .align(Alignment.Center)
                .offset(x = sideOffset)
                .size(UiTokens.sideControlButtonTouchSize)
                .graphicsLayer {
                    scaleX = nextScale
                    scaleY = nextScale
                },
            interactionSource = nextInteraction,
            colors = IconButtonDefaults.iconButtonColors(
                containerColor = Color.Transparent,
                contentColor = UiTokens.primaryText
            )
        ) {
            Icon(
                Icons.Rounded.SkipNext,
                contentDescription = stringResource(R.string.cd_next),
                modifier = Modifier.size(58.dp)
            )
        }
    }
}

@Composable
private fun sortTypeLabel(type: SortType): String = when (type) {
    SortType.FILE_NAME -> stringResource(R.string.sort_file_name)
    SortType.ALBUM -> stringResource(R.string.sort_album)
    SortType.TITLE -> stringResource(R.string.sort_title)
}

private fun formatLastPlayed(timestamp: Long?, notPlayedLabel: String): String {
    if (timestamp == null) return notPlayedLabel
    return DateFormat.format("yyyy-MM-dd HH:mm", Date(timestamp)).toString()
}

private fun lastPlayedTrackName(playlist: PlaylistFolder): String {
    val uri = playlist.state?.lastTrackUri ?: return "-"
    val track = playlist.tracks.firstOrNull { it.uri == uri } ?: return "-"
    return track.title?.takeIf { it.isNotBlank() } ?: track.fileName
}

@Composable
private fun GlassPanelCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Card(
        modifier = modifier
            .border(
                width = 1.dp,
                color = Color(0x30FFFFFF),
                shape = RoundedCornerShape(22.dp)
            ),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color(0x1FFFFFFF)
        ),
        content = { content() }
    )
}

@Composable
private fun GlassTopIconButton(
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.93f else 1f,
        animationSpec = tween(durationMillis = 110),
        label = "glass_top_btn_scale"
    )
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(UiTokens.topBarButtonSize)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .border(1.2.dp, UiTokens.glassStroke, CircleShape),
        interactionSource = interactionSource,
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = UiTokens.glassSurface,
            contentColor = UiTokens.primaryText
        ),
        content = content
    )
}

@Composable
private fun GlassRoundActionButton(
    onClick: () -> Unit,
    size: androidx.compose.ui.unit.Dp,
    content: @Composable () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.93f else 1f,
        animationSpec = tween(durationMillis = 110),
        label = "glass_round_btn_scale"
    )
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .border(1.4.dp, UiTokens.glassStrokeStrong, CircleShape),
        interactionSource = interactionSource,
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = UiTokens.glassSurface,
            contentColor = UiTokens.primaryText
        ),
        content = content
    )
}

private fun playerBackgroundBrush(): Brush {
    return Brush.verticalGradient(
        colors = listOf(
            Color(0xFF2A313E),
            Color(0xFF3A434B),
            Color(0xFF5B5149),
            Color(0xFF8A624D),
            Color(0xFF2D333E)
        )
    )
}

@Composable
private fun Seek15IconButton(
    onClick: () -> Unit,
    isBackward: Boolean,
    wideTouch: Boolean = false
) {
    val drawableId = if (isBackward) R.drawable.ic_seek_back_15_user else R.drawable.ic_seek_forward_15_user
    val contentDescription = if (isBackward) {
        stringResource(R.string.cd_seek_back_15)
    } else {
        stringResource(R.string.cd_seek_forward_15)
    }

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.9f else 1f,
        animationSpec = tween(durationMillis = 110),
        label = "seek_btn_scale"
    )
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(if (wideTouch) UiTokens.controlButtonTouchSizeLandscape else UiTokens.controlButtonTouchSize)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        interactionSource = interactionSource,
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = Color.Transparent,
            contentColor = UiTokens.primaryText
        )
    ) {
        Box(
            modifier = Modifier.size(UiTokens.controlButtonIconBoxSize),
            contentAlignment = Alignment.Center
        ) {
            androidx.compose.foundation.Image(
                painter = painterResource(id = drawableId),
                contentDescription = contentDescription,
                modifier = Modifier
                    .size(UiTokens.controlButtonIconSize)
                    .graphicsLayer {
                        alpha = 0.96f
                    }
            )
        }
    }
}

@Composable
private fun GlassModeToggle(
    mode: PlayMode,
    onModeSelected: (PlayMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val labels = listOf(
        stringResource(R.string.play_mode_loop),
        stringResource(R.string.play_mode_shuffle),
        stringResource(R.string.play_mode_single)
    )
    val modes = listOf(PlayMode.LOOP, PlayMode.SHUFFLE, PlayMode.SINGLE)
    val icons = listOf(Icons.Default.Repeat, Icons.Default.Shuffle, Icons.Default.RepeatOne)
    val selected = modes.indexOf(mode).coerceAtLeast(0)
    val slotSpacing = 5.dp
    val slotInnerPadding = 5.dp

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(UiTokens.modeToggleHeight)
            .clip(CircleShape)
            .border(1.4.dp, UiTokens.glassStroke, CircleShape)
            .background(UiTokens.glassSurface)
    ) {
        val slotWidth = remember(maxWidth) {
            ((maxWidth - (slotInnerPadding * 2) - (slotSpacing * 2)) / 3f).coerceAtLeast(0.dp)
        }
        val selectedOffset by animateDpAsState(
            targetValue = slotInnerPadding + (slotWidth + slotSpacing) * selected,
            animationSpec = tween(durationMillis = 220),
            label = "mode_selected_offset"
        )
        val selectedWidth by animateDpAsState(
            targetValue = slotWidth,
            animationSpec = tween(durationMillis = 220),
            label = "mode_selected_width"
        )

        Box(
            modifier = Modifier
                .padding(vertical = slotInnerPadding)
                .offset(x = selectedOffset)
                .width(max(selectedWidth, 0.dp))
                .fillMaxHeight()
                .clip(CircleShape)
                .background(Color(0x40FFFFFF))
        )

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = slotInnerPadding, vertical = slotInnerPadding),
            horizontalArrangement = Arrangement.spacedBy(slotSpacing),
            verticalAlignment = Alignment.CenterVertically
        ) {
            labels.forEachIndexed { index, label ->
                val selectedThis = index == selected
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clip(CircleShape)
                        .then(
                            Modifier.pressScaleClickable(
                                pressedScale = 0.96f,
                                onClick = { onModeSelected(modes[index]) }
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = icons[index],
                            contentDescription = null,
                            tint = if (selectedThis) UiTokens.primaryText else Color(0xCFE2EBF5),
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = label,
                            color = if (selectedThis) UiTokens.primaryText else Color(0xCFE2EBF5),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }
    }
}

private fun Modifier.pressScaleClickable(
    pressedScale: Float = 0.94f,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = tween(durationMillis = 110),
        label = "press_scale_clickable"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interactionSource,
            indication = LocalIndication.current,
            onClick = onClick
        )
}

@Composable
private fun ScrollTrackIndicator(
    listState: LazyListState,
    totalItems: Int,
    modifier: Modifier = Modifier
) {
    if (totalItems <= 8) return

    val visibleAlpha by animateFloatAsState(
        targetValue = if (listState.isScrollInProgress) 0.92f else 0.42f,
        label = "scroll_indicator_alpha"
    )

    Box(
        modifier = modifier.width(14.dp),
        contentAlignment = Alignment.CenterEnd
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize()
        ) {
            val fraction = if (totalItems <= 1) {
                0f
            } else {
                (listState.firstVisibleItemIndex.toFloat() / (totalItems - 1).toFloat()).coerceIn(0f, 1f)
            }
            val thumbHeight = 72.dp
            val topOffset = (maxHeight - thumbHeight) * fraction

            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .width(2.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0x50FFFFFF).copy(alpha = visibleAlpha * 0.65f))
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = topOffset)
                    .width(4.dp)
                    .height(thumbHeight)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xD9FFFFFF).copy(alpha = visibleAlpha))
            )
        }
    }
}

private data class RecentPlayItem(
    val playlist: PlaylistFolder,
    val trackName: String,
    val lastPlayedAt: Long
)

private fun buildRecentPlayItems(playlists: List<PlaylistFolder>): List<RecentPlayItem> {
    return playlists.mapNotNull { playlist ->
        val ts = playlist.state?.lastPlayedAt ?: return@mapNotNull null
        val trackName = lastPlayedTrackName(playlist)
        if (trackName == "-") return@mapNotNull null
        RecentPlayItem(playlist = playlist, trackName = trackName, lastPlayedAt = ts)
    }.sortedByDescending { it.lastPlayedAt }.take(3)
}

private object UiTokens {
    val glassSurface = Color(0x1EFFFFFF)
    val glassStroke = Color(0x34FFFFFF)
    val glassStrokeStrong = Color(0xA3FFFFFF)
    val primaryText = Color(0xFFF3F6FA)
    val secondaryText = Color(0xD2E2EAF4)
    val tertiaryText = Color(0xBCD2DCE8)
    val topBarButtonSize = 56.dp
    val listActionButtonSize = 56.dp
    val controlButtonSlotWidth = 62.dp
    val controlButtonSlotWidthLandscape = 92.dp
    val controlButtonTouchSize = 68.dp
    val controlButtonTouchSizeLandscape = 82.dp
    val controlButtonIconBoxSize = 39.dp
    val controlButtonIconSize = 29.dp
    val sideControlButtonTouchSize = 120.dp
    val sideControlCenterOffset = 158.dp
    val landscapeProgressCenterOffset = 14.dp
    val modeToggleHeight = 40.dp
}
