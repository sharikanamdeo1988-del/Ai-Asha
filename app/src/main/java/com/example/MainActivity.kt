package com.example

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.HighQuality
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.AiProductionService
import com.example.core.configureAppCheck
import com.example.data.StudioRepository
import com.example.data.authStateFlow
import com.example.data.signOutUser
import com.example.model.UiState
import com.example.ui.StudioViewModel
import com.example.ui.screens.AudioLabScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ExportsScreen
import com.example.ui.screens.LocalStudioScreen
import com.example.ui.screens.ProjectsScreen
import com.example.ui.screens.StudioComposerScreen
import com.example.ui.screens.TimelineEditorScreen
import com.example.ui.theme.CineForgeTheme
import com.example.ui.theme.CyanPrism
import com.example.ui.theme.CyanPrismContainer
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.StudioSurface
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Must execute BEFORE setContent, ViewModels, or any Firebase operation.
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        setContent {
            CineForgeTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    CineForgeRoot()
                }
            }
        }
    }
}

private data class StudioNavTab(
    val route: String,
    val labelRes: Int,
    val activeIcon: ImageVector,
    val inactiveIcon: ImageVector,
)

private val STUDIO_TABS = listOf(
    StudioNavTab("studio", R.string.nav_studio, Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome),
    StudioNavTab("projects", R.string.nav_projects, Icons.Rounded.VideoLibrary, Icons.Outlined.VideoLibrary),
    StudioNavTab("audio", R.string.nav_audio, Icons.Rounded.GraphicEq, Icons.Outlined.GraphicEq),
    StudioNavTab("exports", R.string.nav_exports, Icons.Rounded.HighQuality, Icons.Outlined.HighQuality),
)

@Composable
private fun CineForgeRoot() {
    val context = LocalContext.current
    val isFirebaseReady = remember(context) {
        try {
            FirebaseApp.getApps(context).isNotEmpty()
        } catch (_: Exception) {
            false
        }
    }

    if (!isFirebaseReady) {
        var showLocalStudio by remember { mutableStateOf(true) }
        if (showLocalStudio) {
            LocalStudioScreen(onBack = { showLocalStudio = false })
        } else {
            AuthScreen(
                onAuthSuccess = {},
                isFirebaseConfigured = false,
                onOpenLocalStudio = { showLocalStudio = true },
            )
        }
        return
    }

    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            AuthenticatedStudioShell(
                currentUserId = user.uid,
                userEmail = user.displayName?.takeIf { it.isNotBlank() } ?: user.email ?: user.phoneNumber,
            )
        }
    }
}

@Composable
private fun AuthenticatedStudioShell(
    currentUserId: String,
    userEmail: String?,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: StudioViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                } as Application
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                StudioViewModel(
                    appContext = app,
                    repository = StudioRepository(db),
                    aiService = AiProductionService(),
                    currentUserId = currentUserId,
                )
            }
        }
    )

    val projectsState by viewModel.projectsState.collectAsStateWithLifecycle()
    val exportsState by viewModel.exportsState.collectAsStateWithLifecycle()
    val activeProjectId by viewModel.activeProjectId.collectAsStateWithLifecycle()
    val activeScenes by viewModel.activeScenes.collectAsStateWithLifecycle()
    val pickedImages by viewModel.pickedImageUris.collectAsStateWithLifecycle()
    val pipelineSteps by viewModel.pipelineSteps.collectAsStateWithLifecycle()
    val pipelineRunning by viewModel.pipelineRunning.collectAsStateWithLifecycle()
    val pipelineError by viewModel.pipelineError.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val exportProgress by viewModel.exportProgress.collectAsStateWithLifecycle()
    val musicWaveform by viewModel.musicWaveform.collectAsStateWithLifecycle()
    val voiceWaveform by viewModel.voiceWaveform.collectAsStateWithLifecycle()
    val busySceneId by viewModel.busySceneId.collectAsStateWithLifecycle()
    val busyAudio by viewModel.busyAudioAction.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) }
    var showingEditor by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    val activeProject = remember(projectsState, activeProjectId) {
        (projectsState as? UiState.Success)?.data?.firstOrNull { it.id == activeProjectId }
    }

    if (showingEditor && activeProject != null) {
        Scaffold(
            containerColor = ObsidianVoid,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets.statusBars,
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .windowInsetsPadding(WindowInsets.navigationBars),
            ) {
                TimelineEditorScreen(
                    project = activeProject,
                    scenes = activeScenes,
                    busySceneId = busySceneId,
                    exportProgress = exportProgress,
                    onBack = { showingEditor = false },
                    onSelectColorPreset = { viewModel.updateColorGrade(activeProject.id, it) },
                    onUpdateSliders = { c, s, w, e -> viewModel.updateGradeSliders(activeProject.id, c, s, w, e) },
                    onUpdateTransitionSubtitle = { tr, sub -> viewModel.updateTransitionAndSubtitle(activeProject.id, tr, sub) },
                    onUpdateSubtitleText = { sid, text -> viewModel.updateSceneSubtitle(activeProject.id, sid, text) },
                    onRegenerateScene = { scene -> viewModel.regenerateSceneWithAi(activeProject, scene) },
                    onAttachScenePhoto = { sid, uri -> viewModel.attachScenePhoto(activeProject.id, sid, uri) },
                    onStartExport = { res -> viewModel.exportProject(activeProject, res) },
                )
            }
        }
    } else {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = ObsidianVoid,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                contentWindowInsets = WindowInsets.statusBars,
                bottomBar = {
                    if (!useRail) {
                        NavigationBar(
                            containerColor = StudioSurface,
                            windowInsets = WindowInsets.navigationBars,
                        ) {
                            STUDIO_TABS.forEachIndexed { idx, tab ->
                                val selected = selectedTab == idx
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { selectedTab = idx },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.activeIcon else tab.inactiveIcon,
                                            contentDescription = stringResource(tab.labelRes),
                                        )
                                    },
                                    label = { Text(stringResource(tab.labelRes)) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = CyanPrism,
                                        selectedTextColor = CyanPrism,
                                        indicatorColor = CyanPrismContainer,
                                        unselectedIconColor = InkSecondary,
                                        unselectedTextColor = InkSecondary,
                                    ),
                                )
                            }
                        }
                    }
                },
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    if (useRail) {
                        NavigationRail(
                            containerColor = StudioSurface,
                            windowInsets = WindowInsets.navigationBars,
                        ) {
                            STUDIO_TABS.forEachIndexed { idx, tab ->
                                val selected = selectedTab == idx
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { selectedTab = idx },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.activeIcon else tab.inactiveIcon,
                                            contentDescription = stringResource(tab.labelRes),
                                        )
                                    },
                                    label = { Text(stringResource(tab.labelRes)) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = CyanPrism,
                                        selectedTextColor = CyanPrism,
                                        indicatorColor = CyanPrismContainer,
                                        unselectedIconColor = InkSecondary,
                                        unselectedTextColor = InkSecondary,
                                    ),
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        when (selectedTab) {
                            0 -> StudioComposerScreen(
                                userEmail = userEmail,
                                pickedImageUris = pickedImages,
                                pipelineSteps = pipelineSteps,
                                pipelineRunning = pipelineRunning,
                                pipelineError = pipelineError,
                                onAddImages = viewModel::addPickedImages,
                                onRemoveImage = viewModel::removePickedImage,
                                onLaunchPipeline = { prompt, ar, res, grade, mood, voice, genFrames, genVoice ->
                                    viewModel.launchAutonomousProduction(
                                        prompt = prompt,
                                        aspectRatio = ar,
                                        resolution = res,
                                        preferredGrade = grade,
                                        preferredMood = mood,
                                        preferredVoice = voice,
                                        generateAiFrames = genFrames,
                                        generateAiVoice = genVoice,
                                        onProjectReady = { _ -> showingEditor = true },
                                    )
                                },
                                onDismissError = viewModel::clearPipelineError,
                                onSignOut = {
                                    signOutUser(credentialManager, scope)
                                },
                            )
                            1 -> ProjectsScreen(
                                projectsState = projectsState,
                                onOpenProject = { proj ->
                                    viewModel.selectProject(proj.id)
                                    showingEditor = true
                                },
                                onDeleteProject = viewModel::deleteProject,
                                onCreateNew = { selectedTab = 0 },
                            )
                            2 -> AudioLabScreen(
                                projectsState = projectsState,
                                selectedProject = activeProject,
                                musicWaveform = musicWaveform,
                                voiceWaveform = voiceWaveform,
                                busyAudio = busyAudio,
                                onSelectProject = { proj -> viewModel.selectProject(proj.id) },
                                onRewriteScript = { proj, vs, cb -> viewModel.rewriteScriptWithAi(proj, vs, cb) },
                                onSynthesizeVoice = { proj, script, vs -> viewModel.synthesizeVoiceForProject(proj, script, vs) },
                                onGenerateMusic = { proj, mood, bpm -> viewModel.regenerateMusicBed(proj, mood, bpm) },
                                onGoToStudio = { selectedTab = 0 },
                            )
                            3 -> ExportsScreen(
                                exportsState = exportsState,
                                onDeleteExport = viewModel::deleteExport,
                            )
                        }
                    }
                }
            }
        }
    }
}
