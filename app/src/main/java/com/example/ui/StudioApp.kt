package com.example.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.ai.GeminiStudioViewModel
import com.example.core.GoogleAuthHelper
import com.example.core.SignInCancelledException
import com.example.data.AnimationPresetRecord
import com.example.data.CloudProjectRecord
import com.example.ui.components.ExportProgressDialog
import com.example.ui.screens.BuilderScreen
import com.example.ui.screens.ExplorerScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.HubScreen
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import java.io.File
import kotlinx.coroutines.launch

const val ROUTE_HOME = "home"
const val ROUTE_EXPLORER = "explorer"
const val ROUTE_BUILDER = "builder"
const val ROUTE_HISTORY = "history"
const val ROUTE_HUB = "hub"

private data class StudioTab(
  val route: String,
  val labelRes: Int,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
)

private val studioTabs =
  listOf(
    StudioTab(ROUTE_HOME, R.string.nav_home, Icons.Rounded.Home, Icons.Outlined.Home),
    StudioTab(ROUTE_EXPLORER, R.string.nav_explorer, Icons.Rounded.FolderOpen, Icons.Outlined.FolderOpen),
    StudioTab(ROUTE_BUILDER, R.string.nav_builder, Icons.Rounded.Build, Icons.Outlined.Build),
    StudioTab(ROUTE_HUB, R.string.nav_hub, Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome),
    StudioTab(ROUTE_HISTORY, R.string.nav_history, Icons.Rounded.History, Icons.Outlined.History),
  )

@Composable
fun StudioApp(studioViewModel: StudioViewModel = viewModel()) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  // Never crash at launch if FirebaseApp failed to initialize (e.g., offline or missing google-services.json)
  val isFirebaseReady = remember {
    runCatching { FirebaseApp.getApps(context).isNotEmpty() }.getOrDefault(false)
  }
  val auth = remember(isFirebaseReady) {
    if (isFirebaseReady) runCatching { Firebase.auth }.getOrNull() else null
  }

  var currentUser by remember { mutableStateOf<FirebaseUser?>(runCatching { auth?.currentUser }.getOrNull()) }
  var isAuthLoading by remember { mutableStateOf(false) }
  var authError by remember { mutableStateOf<String?>(null) }

  DisposableEffect(auth) {
    if (auth == null) {
      onDispose {}
    } else {
      val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        currentUser = firebaseAuth.currentUser
      }
      runCatching { auth.addAuthStateListener(listener) }
      onDispose { runCatching { auth.removeAuthStateListener(listener) } }
    }
  }

  LaunchedEffect(auth) {
    if (auth != null && auth.currentUser == null) {
      runCatching { GoogleAuthHelper.attemptAutoSignIn(context) }.getOrNull()?.let { user ->
        currentUser = user
      }
    }
  }

  val onSignInClick: () -> Unit = {
    if (!isFirebaseReady || auth == null) {
      authError = "Firebase is not initialized in this build."
    } else {
      scope.launch {
        isAuthLoading = true
        authError = null
        GoogleAuthHelper.signInWithGoogle(context)
          .onSuccess { user -> currentUser = user }
          .onFailure { ex ->
            if (ex !is SignInCancelledException) {
              authError = ex.message ?: "Google Sign-In failed. Check SHA-1 & network."
            }
          }
        isAuthLoading = false
      }
    }
  }

  val onSignOutClick: () -> Unit = {
    scope.launch {
      GoogleAuthHelper.signOut(context)
      currentUser = null
    }
  }

  StudioShell(
    isFirebaseReady = isFirebaseReady,
    user = currentUser,
    isAuthLoading = isAuthLoading,
    authError = authError,
    studioViewModel = studioViewModel,
    onSignInClick = onSignInClick,
    onSignOut = onSignOutClick,
  )
}

@Composable
private fun StudioShell(
  isFirebaseReady: Boolean,
  user: FirebaseUser?,
  isAuthLoading: Boolean,
  authError: String?,
  studioViewModel: StudioViewModel,
  onSignInClick: () -> Unit,
  onSignOut: () -> Unit,
) {
  val context = LocalContext.current
  val cloudHubViewModel: CloudHubViewModel? =
    if (isFirebaseReady && user != null) {
      viewModel(
        key = user.uid,
        factory = CloudHubViewModel.factory(context, user.uid),
      )
    } else {
      null
    }
  val geminiViewModel: GeminiStudioViewModel = viewModel(key = "gemini_${user?.uid ?: "guest"}")

  val navController = rememberNavController()
  val navBackStackEntry by navController.currentBackStackEntryAsState()
  val currentDestination = navBackStackEntry?.destination
  val snackbarHostState = remember { SnackbarHostState() }

  val activeProject by studioViewModel.activeProject.collectAsStateWithLifecycle()
  val isAnalyzing by studioViewModel.isAnalyzing.collectAsStateWithLifecycle()
  val analysisError by studioViewModel.analysisError.collectAsStateWithLifecycle()
  val currentFolder by studioViewModel.currentFolder.collectAsStateWithLifecycle()
  val searchQuery by studioViewModel.searchQuery.collectAsStateWithLifecycle()
  val visibleEntries by studioViewModel.visibleEntries.collectAsStateWithLifecycle()
  val filePreview by studioViewModel.filePreview.collectAsStateWithLifecycle()
  val buildOverride by studioViewModel.buildOverride.collectAsStateWithLifecycle()
  val exportState by studioViewModel.exportState.collectAsStateWithLifecycle()
  val history by studioViewModel.history.collectAsStateWithLifecycle()
  val snackbarMessage by studioViewModel.snackbarMessage.collectAsStateWithLifecycle()
  val isGitHubConnected by studioViewModel.isGitHubConnected.collectAsStateWithLifecycle()
  val githubUsername by studioViewModel.githubUsername.collectAsStateWithLifecycle()
  val isPrivateRepo by studioViewModel.isPrivateRepo.collectAsStateWithLifecycle()
  val cloudBuildState by studioViewModel.cloudBuildState.collectAsStateWithLifecycle()

  val cloudProjects: List<CloudProjectRecord> =
    if (cloudHubViewModel != null) {
      cloudHubViewModel.cloudProjects.collectAsStateWithLifecycle().value
    } else emptyList()
  val savedPresets: List<AnimationPresetRecord> =
    if (cloudHubViewModel != null) {
      cloudHubViewModel.savedPresets.collectAsStateWithLifecycle().value
    } else emptyList()
  val isSyncing: Boolean =
    if (cloudHubViewModel != null) {
      cloudHubViewModel.isSyncing.collectAsStateWithLifecycle().value
    } else false
  val cloudStatusEvent: String? =
    if (cloudHubViewModel != null) {
      cloudHubViewModel.statusEvent.collectAsStateWithLifecycle().value
    } else null
  val geminiState by geminiViewModel.uiState.collectAsStateWithLifecycle()

  var pendingBuilderOutputName by remember { mutableStateOf("project-apk-builder.zip") }
  var pendingApkOutputName by remember { mutableStateOf("repackaged-unsigned.apk") }
  var pendingBuiltApkPath by remember { mutableStateOf("") }
  var pendingBuiltApkName by remember { mutableStateOf("built-app.apk") }

  LaunchedEffect(snackbarMessage) {
    val msg = snackbarMessage ?: return@LaunchedEffect
    snackbarHostState.showSnackbar(msg)
    studioViewModel.consumeSnackbar()
  }

  LaunchedEffect(cloudStatusEvent) {
    val msg = cloudStatusEvent ?: return@LaunchedEffect
    snackbarHostState.showSnackbar(msg)
    cloudHubViewModel?.consumeStatusEvent()
  }

  // Zero-permission Storage Access Framework launchers
  val pickZipLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
      if (uri != null) studioViewModel.analyzeZip(uri)
    }

  val exportBuilderZipLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) {
      destUri: Uri? ->
      if (destUri != null) {
        studioViewModel.exportCloudBuilderZip(destUri, pendingBuilderOutputName)
      }
    }

  val repackageApkLauncher =
    rememberLauncherForActivityResult(
      ActivityResultContracts.CreateDocument("application/vnd.android.package-archive")
    ) { destUri: Uri? ->
      if (destUri != null) {
        studioViewModel.repackageCompiledApk(destUri, pendingApkOutputName)
      }
    }

  val extractFolderLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri: Uri? ->
      if (treeUri != null) studioViewModel.extractArchiveToFolder(treeUri)
    }

  val saveBuiltApkLauncher =
    rememberLauncherForActivityResult(
      ActivityResultContracts.CreateDocument("application/vnd.android.package-archive")
    ) { destUri: Uri? ->
      if (destUri != null && pendingBuiltApkPath.isNotBlank()) {
        studioViewModel.saveBuiltApkToUri(pendingBuiltApkPath, destUri, pendingBuiltApkName)
      }
    }

  val shareBuiltApk: (String, String) -> Unit = { path, fileName ->
    runCatching {
      val file = File(path)
      val contentUri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
      val sendIntent =
        Intent(Intent.ACTION_SEND).apply {
          type = "application/vnd.android.package-archive"
          putExtra(Intent.EXTRA_STREAM, contentUri)
          putExtra(Intent.EXTRA_SUBJECT, fileName)
          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
      context.startActivity(Intent.createChooser(sendIntent, "Share or Install $fileName"))
    }.onFailure { ex ->
      studioViewModel.showMessage(ex.message ?: "Could not share APK file.")
    }
  }

  val launchPickZip = {
    pickZipLauncher.launch(
      arrayOf(
        "application/zip",
        "application/x-zip-compressed",
        "application/octet-stream",
        "*/*",
      )
    )
  }

  val launchExportBuilderZip = {
    val baseName =
      (activeProject?.metadata?.appName?.ifBlank { null }
          ?: activeProject?.displayName?.removeSuffix(".zip")
          ?: "android-project")
        .replace(Regex("[^a-zA-Z0-9_-]+"), "-")
        .trim('-')
        .ifBlank { "android-project" }
    pendingBuilderOutputName = "$baseName-apk-builder.zip"
    exportBuilderZipLauncher.launch(pendingBuilderOutputName)
  }

  val launchRepackageApk = {
    val baseName =
      (activeProject?.displayName?.removeSuffix(".zip") ?: "app")
        .replace(Regex("[^a-zA-Z0-9_-]+"), "-")
        .trim('-')
        .ifBlank { "app" }
    pendingApkOutputName = "$baseName-unsigned.apk"
    repackageApkLauncher.launch(pendingApkOutputName)
  }

  val launchExtract = { extractFolderLauncher.launch(null) }

  val navigateToTab: (String) -> Unit = { route ->
    navController.navigate(route) {
      popUpTo(navController.graph.findStartDestination().id) { saveState = true }
      launchSingleTop = true
      restoreState = true
    }
  }

  ExportProgressDialog(
    state = exportState,
    onDismiss = { studioViewModel.dismissExportState() },
  )

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useNavRail = maxWidth >= 600.dp

    Scaffold(
      containerColor = MaterialTheme.colorScheme.background,
      contentWindowInsets = WindowInsets.safeDrawing,
      snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
      bottomBar = {
        if (!useNavRail) {
          NavigationBar(
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
          ) {
            studioTabs.forEach { tab ->
              val selected =
                currentDestination?.hierarchy?.any { it.route == tab.route } == true
              NavigationBarItem(
                selected = selected,
                onClick = { navigateToTab(tab.route) },
                icon = {
                  Icon(
                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                    contentDescription = stringResource(tab.labelRes),
                  )
                },
                label = { Text(stringResource(tab.labelRes)) },
                colors =
                  NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                  ),
              )
            }
          }
        }
      },
    ) { innerPadding ->
      Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
        if (useNavRail) {
          NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
            studioTabs.forEach { tab ->
              val selected =
                currentDestination?.hierarchy?.any { it.route == tab.route } == true
              NavigationRailItem(
                selected = selected,
                onClick = { navigateToTab(tab.route) },
                icon = {
                  Icon(
                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                    contentDescription = stringResource(tab.labelRes),
                  )
                },
                label = { Text(stringResource(tab.labelRes)) },
                colors =
                  NavigationRailItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                  ),
              )
            }
          }
        }

        NavHost(
          navController = navController,
          startDestination = ROUTE_HOME,
          modifier = Modifier.weight(1f),
        ) {
          composable(ROUTE_HOME) {
            HomeScreen(
              activeProject = activeProject,
              isAnalyzing = isAnalyzing,
              analysisError = analysisError,
              onPickZip = launchPickZip,
              onLoadDemo = { studioViewModel.loadDemoProject() },
              onOpenExplorer = { navigateToTab(ROUTE_EXPLORER) },
              onOpenBuilder = { navigateToTab(ROUTE_BUILDER) },
              onExtractZip = launchExtract,
              onDismissError = { studioViewModel.dismissAnalysisError() },
              isGitHubConnected = isGitHubConnected,
              githubUsername = githubUsername,
              onNotify = { studioViewModel.showMessage(it) },
            )
          }

          composable(ROUTE_EXPLORER) {
            ExplorerScreen(
              project = activeProject,
              currentFolder = currentFolder,
              searchQuery = searchQuery,
              visibleEntries = visibleEntries,
              filePreview = filePreview,
              onPickZip = launchPickZip,
              onNavigateFolder = { studioViewModel.navigateToFolder(it) },
              onNavigateUp = { studioViewModel.navigateUpFolder() },
              onSearchChange = { studioViewModel.updateSearchQuery(it) },
              onEntryClick = { studioViewModel.openFilePreview(it) },
              onClosePreview = { studioViewModel.closeFilePreview() },
              onExtractZip = launchExtract,
              onNotify = { studioViewModel.showMessage(it) },
            )
          }

          composable(ROUTE_BUILDER) {
            BuilderScreen(
              project = activeProject,
              buildOverride = buildOverride,
              isGitHubConnected = isGitHubConnected,
              githubUsername = githubUsername,
              isPrivateRepo = isPrivateRepo,
              cloudBuildState = cloudBuildState,
              onPickZip = launchPickZip,
              onUpdateOverride = { studioViewModel.updateBuildOverride(it) },
              onConnectGitHub = { studioViewModel.connectGitHubToken(it) },
              onDisconnectGitHub = { studioViewModel.disconnectGitHub() },
              onPrivateRepoChange = { studioViewModel.setPrivateRepo(it) },
              onStartCloudBuild = { studioViewModel.startCloudApkBuild() },
              onCancelCloudBuild = { studioViewModel.cancelCloudBuild() },
              onDismissCloudBuild = { studioViewModel.dismissCloudBuildState() },
              onSaveBuiltApk = { path, fileName ->
                pendingBuiltApkPath = path
                pendingBuiltApkName = fileName
                saveBuiltApkLauncher.launch(fileName)
              },
              onShareBuiltApk = shareBuiltApk,
              onExportCloudBuilderZip = launchExportBuilderZip,
              onRepackageApk = launchRepackageApk,
              onExtractZip = launchExtract,
              onNotify = { studioViewModel.showMessage(it) },
            )
          }

          composable(ROUTE_HUB) {
            HubScreen(
              isFirebaseReady = isFirebaseReady,
              isSignedIn = user != null,
              isAuthLoading = isAuthLoading,
              authError = authError,
              userEmail = user?.email.orEmpty(),
              userDisplayName = user?.displayName.orEmpty(),
              activeProject = activeProject,
              isGitHubConnected = isGitHubConnected,
              githubUsername = githubUsername,
              cloudProjects = cloudProjects,
              savedPresets = savedPresets,
              isSyncing = isSyncing,
              geminiState = geminiState,
              onSignInClick = onSignInClick,
              onSyncActiveProject = {
                val vm = cloudHubViewModel
                val proj = activeProject
                if (vm == null) {
                  studioViewModel.showMessage("Sign in with Google first to sync to Firestore.")
                } else if (proj != null) {
                  vm.syncProject(proj, "Manual Cloud Sync")
                }
              },
              onDeleteCloudProject = { cloudHubViewModel?.deleteCloudProject(it) },
              onSavePreset = { name, type, dur, damp, stiff, code ->
                val vm = cloudHubViewModel
                if (vm == null) {
                  studioViewModel.showMessage("Sign in with Google first to save presets to cloud.")
                } else {
                  vm.saveAnimationPreset(name, type, dur, damp, stiff, code)
                }
              },
              onDeletePreset = { cloudHubViewModel?.deleteAnimationPreset(it) },
              onSendGeminiPrompt = { prompt ->
                if (!isFirebaseReady) {
                  studioViewModel.showMessage("Firebase AI Logic is not initialized in this build.")
                } else {
                  geminiViewModel.sendPrompt(prompt, activeProject)
                }
              },
              onGenerateAnimWithGemini = { desc ->
                if (!isFirebaseReady) {
                  Result.failure(IllegalStateException("Firebase AI Logic is not initialized."))
                } else {
                  geminiViewModel.generateAnimationSnippet(desc)
                }
              },
              onClearGeminiChat = { geminiViewModel.clearConversation() },
              onSignOut = onSignOut,
              onNotify = { studioViewModel.showMessage(it) },
            )
          }

          composable(ROUTE_HISTORY) {
            HistoryScreen(
              history = history,
              onReopen = { entity ->
                studioViewModel.reopenHistoryItem(entity)
                navigateToTab(ROUTE_HOME)
              },
              onDeleteItem = { studioViewModel.deleteHistoryItem(it) },
              onClearAll = { studioViewModel.clearHistory() },
            )
          }
        }
      }
    }
  }
}
