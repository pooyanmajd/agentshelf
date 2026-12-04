package com.agentshelf.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.agentshelf.app.data.HttpAgentShelfRepository
import com.agentshelf.app.data.LocalCache
import com.agentshelf.app.install.ApkInstaller
import com.agentshelf.app.ui.screens.CreateScreen
import com.agentshelf.app.ui.screens.DiscoverScreen
import com.agentshelf.app.ui.screens.LibraryScreen
import com.agentshelf.app.ui.screens.ReviewScreen
import com.agentshelf.app.ui.theme.AgentShelfTheme
import com.agentshelf.app.viewmodel.CreateViewModel
import com.agentshelf.app.viewmodel.DiscoverViewModel
import com.agentshelf.app.viewmodel.LibraryViewModel
import com.agentshelf.app.viewmodel.ReviewViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AgentShelfTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    AgentShelfApp()
                }
            }
        }
    }
}

private enum class Destination(val label: String, val symbol: String) {
    DISCOVER("Discover", "◈"),
    CREATE("Create", "＋"),
    LIBRARY("Library", "▤"),
    REVIEW("Review", "✓"),
}

@Composable
private fun AgentShelfApp() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val repository = remember { HttpAgentShelfRepository(LocalCache(context.applicationContext)) }
    val installer = remember { ApkInstaller(context.applicationContext) }
    val discoverFactory = remember { viewModelFactory { initializer { DiscoverViewModel(repository) } } }
    val createFactory = remember { viewModelFactory { initializer { CreateViewModel(repository) } } }
    val libraryFactory = remember {
        viewModelFactory { initializer { LibraryViewModel(repository, installer, context.applicationContext) } }
    }
    val reviewFactory = remember { viewModelFactory { initializer { ReviewViewModel(repository) } } }
    val discoverVm: DiscoverViewModel = viewModel(factory = discoverFactory)
    val createVm: CreateViewModel = viewModel(factory = createFactory)
    val libraryVm: LibraryViewModel = viewModel(factory = libraryFactory)
    val reviewVm: ReviewViewModel = viewModel(factory = reviewFactory)
    val discoverState by discoverVm.uiState.collectAsStateWithLifecycle()
    val createState by createVm.uiState.collectAsStateWithLifecycle()
    val libraryState by libraryVm.uiState.collectAsStateWithLifecycle()
    val reviewState by reviewVm.uiState.collectAsStateWithLifecycle()
    var destination by rememberSaveable { mutableStateOf(Destination.DISCOVER) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 720.dp
        if (wide) {
            Row(Modifier.fillMaxSize()) {
                NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                    Destination.entries.forEach { item ->
                        NavigationRailItem(
                            selected = destination == item,
                            onClick = { destination = item },
                            icon = { Text(item.symbol) },
                            label = { Text(item.label) },
                        )
                    }
                }
                DestinationContent(
                    destination = destination,
                    modifier = Modifier
                        .weight(1f)
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(
                                WindowInsetsSides.Top + WindowInsetsSides.End + WindowInsetsSides.Bottom,
                            ),
                        ),
                    discoverState = discoverState,
                    createState = createState,
                    libraryState = libraryState,
                    reviewState = reviewState,
                    discoverVm = discoverVm,
                    createVm = createVm,
                    libraryVm = libraryVm,
                    reviewVm = reviewVm,
                )
            }
        } else {
            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    NavigationBar {
                        Destination.entries.forEach { item ->
                            NavigationBarItem(
                                selected = destination == item,
                                onClick = { destination = item },
                                icon = { Text(item.symbol) },
                                label = { Text(item.label) },
                            )
                        }
                    }
                },
            ) { padding ->
                DestinationContent(
                    destination = destination,
                    modifier = Modifier.padding(padding),
                    discoverState = discoverState,
                    createState = createState,
                    libraryState = libraryState,
                    reviewState = reviewState,
                    discoverVm = discoverVm,
                    createVm = createVm,
                    libraryVm = libraryVm,
                    reviewVm = reviewVm,
                )
            }
        }
    }
}

@Composable
private fun DestinationContent(
    destination: Destination,
    modifier: Modifier,
    discoverState: com.agentshelf.app.viewmodel.DiscoverUiState,
    createState: com.agentshelf.app.viewmodel.CreateUiState,
    libraryState: com.agentshelf.app.viewmodel.LibraryUiState,
    reviewState: com.agentshelf.app.viewmodel.ReviewUiState,
    discoverVm: DiscoverViewModel,
    createVm: CreateViewModel,
    libraryVm: LibraryViewModel,
    reviewVm: ReviewViewModel,
) {
    Box(modifier.fillMaxSize()) {
        when (destination) {
            Destination.DISCOVER -> DiscoverScreen(
                state = discoverState,
                onQueryChange = discoverVm::updateQuery,
                onCategory = discoverVm::selectCategory,
                onRefresh = discoverVm::refresh,
            )
            Destination.CREATE -> CreateScreen(
                state = createState,
                onBrief = createVm::updateBrief,
                onCategory = createVm::updateCategory,
                onCreate = createVm::create,
                onCancel = createVm::cancel,
                onRefresh = createVm::refresh,
                onDismissMessage = createVm::clearMessage,
            )
            Destination.LIBRARY -> LibraryScreen(
                state = libraryState,
                onInstall = libraryVm::install,
                onLaunch = libraryVm::launch,
                onManage = libraryVm::manage,
                onRefresh = libraryVm::refresh,
                onDismissMessage = libraryVm::clearMessage,
            )
            Destination.REVIEW -> ReviewScreen(
                state = reviewState,
                onFeedback = reviewVm::updateFeedback,
                onDecision = reviewVm::review,
                onRefresh = reviewVm::refresh,
                onDismissMessage = reviewVm::clearMessage,
            )
        }
    }
}
