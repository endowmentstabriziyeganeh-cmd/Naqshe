package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddLocationAlt
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.rounded.AddLocationAlt
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.AppTab
import com.example.ui.SurveyViewModel
import com.example.ui.screens.DataInputScreen
import com.example.ui.screens.ExportScreen
import com.example.ui.screens.MapScreen
import com.example.ui.screens.SplitScreen
import com.example.ui.theme.UtmSurveyTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            UtmSurveyTheme {
                UtmSurveyApp()
            }
        }
    }
}

private data class NavTabItem(
    val tab: AppTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

private val navItems = listOf(
    NavTabItem(
        tab = AppTab.INPUT,
        labelRes = R.string.tab_input,
        selectedIcon = Icons.Rounded.AddLocationAlt,
        unselectedIcon = Icons.Outlined.AddLocationAlt,
        testTag = "nav_tab_input",
    ),
    NavTabItem(
        tab = AppTab.MAP,
        labelRes = R.string.tab_map,
        selectedIcon = Icons.Rounded.Map,
        unselectedIcon = Icons.Outlined.Map,
        testTag = "nav_tab_map",
    ),
    NavTabItem(
        tab = AppTab.SPLIT,
        labelRes = R.string.tab_split,
        selectedIcon = Icons.Rounded.ContentCut,
        unselectedIcon = Icons.Outlined.ContentCut,
        testTag = "nav_tab_split",
    ),
    NavTabItem(
        tab = AppTab.EXPORT,
        labelRes = R.string.tab_export,
        selectedIcon = Icons.Rounded.Save,
        unselectedIcon = Icons.Outlined.Save,
        testTag = "nav_tab_export",
    ),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UtmSurveyApp(
    viewModel: SurveyViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    BackHandler(enabled = state.inspection != null || state.activeTab != AppTab.INPUT) {
        if (state.inspection != null && state.activeTab == AppTab.SPLIT) {
            viewModel.clearInspection()
        } else {
            viewModel.selectTab(AppTab.INPUT)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge,
                        )
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.primary,
                    ),
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp,
                    ) {
                        navItems.forEach { item ->
                            val selected = state.activeTab == item.tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(item.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(item.labelRes),
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(item.labelRes),
                                        maxLines = 1,
                                    )
                                },
                                modifier = Modifier.testTag(item.testTag),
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
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(84.dp),
                    ) {
                        navItems.forEach { item ->
                            val selected = state.activeTab == item.tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(item.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(item.labelRes),
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(item.labelRes),
                                        maxLines = 1,
                                    )
                                },
                                modifier = Modifier.testTag(item.testTag),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    Crossfade(
                        targetState = state.activeTab,
                        label = "tab_crossfade",
                    ) { tab ->
                        when (tab) {
                            AppTab.INPUT -> DataInputScreen(
                                state = state,
                                onImportFile = viewModel::importFromUri,
                                onAddManual = { name, x, y -> viewModel.addManualPoint(name, x, y) },
                                onImportText = viewModel::importPastedText,
                                onToggleSelect = viewModel::togglePointSelection,
                                onDeletePoint = viewModel::deletePoint,
                                onClosePolygon = { viewModel.closeActivePolygon(navigateToMap = true) },
                                onClearAll = viewModel::onClearAllClicked,
                            )

                            AppTab.MAP -> MapScreen(
                                state = state,
                                onCanvasSizeChanged = viewModel::onCanvasSizeChanged,
                                onPanBy = viewModel::panBy,
                                onZoomBy = viewModel::zoomBy,
                                onPointTapped = viewModel::onMapPointTapped,
                                onEmptyTapped = viewModel::onMapEmptyTapped,
                                onClosePolygon = { viewModel.closeActivePolygon(navigateToMap = false) },
                                onUndoVertex = viewModel::undoLastVertex,
                                onConnectAll = viewModel::connectAllInOrder,
                                onFitAll = viewModel::fitAllPoints,
                            )

                            AppTab.SPLIT -> SplitScreen(
                                state = state,
                                onApplyDivision = viewModel::applyDivision,
                                onInspect = viewModel::inspectPolygon,
                                onClearInspection = viewModel::clearInspection,
                                onDeletePolygon = viewModel::deletePolygon,
                                onExportPolygon = viewModel::prepareExportPolygon,
                                onExportPiece = viewModel::prepareExportPiece,
                            )

                            AppTab.EXPORT -> ExportScreen(
                                state = state,
                                onExportAll = viewModel::prepareExportAll,
                                onSaveToUri = viewModel::saveExportToUri,
                                onMessage = viewModel::updateExportMessage,
                            )
                        }
                    }
                }
            }
        }
    }
}
