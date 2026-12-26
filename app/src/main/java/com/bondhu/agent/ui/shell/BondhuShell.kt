package com.bondhu.agent.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.bondhu.agent.BondhuApplication
import com.bondhu.agent.R
import com.bondhu.agent.data.AppSettings
import com.bondhu.agent.data.SettingsRepository
import com.bondhu.agent.ui.BondhuDestination
import com.bondhu.agent.ui.accessibility.AccessibilitySetupScreen
import com.bondhu.agent.ui.agent.AgentRunScreen
import com.bondhu.agent.ui.chat.ChatScreen
import com.bondhu.agent.ui.calls.CallsScreen
import com.bondhu.agent.ui.chat.ChatViewModel
import com.bondhu.agent.ui.files.FilesScreen
import com.bondhu.agent.ui.personas.PersonasScreen
import com.bondhu.agent.ui.providers.ProvidersScreen
import com.bondhu.agent.ui.safety.SafetyScreen
import com.bondhu.agent.ui.screens.PlaceholderScreen
import com.bondhu.agent.ui.selfupdate.SelfUpdateScreen
import com.bondhu.agent.ui.settings.SettingsScreen
import com.bondhu.agent.ui.skills.SkillsScreen
import com.bondhu.agent.ui.themes.ThemesScreen
import com.bondhu.agent.ui.voice.VoiceScreen
import com.bondhu.agent.ui.theme.BondhuDisplayFont
import com.bondhu.agent.ui.theme.LocalBondhuGradients
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BondhuShell(
    settings: AppSettings,
    repository: SettingsRepository,
    onOpenWizard: () -> Unit
) {
    val navController = rememberNavController()
    val chatViewModel: ChatViewModel = viewModel()
    val shellContext = LocalContext.current
    val appContainer = remember(shellContext) {
        (shellContext.applicationContext as BondhuApplication).container
    }
    val voiceModeRequested by appContainer.startVoiceMode.collectAsStateWithLifecycle()
    LaunchedEffect(voiceModeRequested) {
        if (voiceModeRequested) {
            navController.navigateTo(BondhuDestination.VOICE.route)
        }
    }
    val skillToOpen by appContainer.openSkill.collectAsStateWithLifecycle()
    LaunchedEffect(skillToOpen) {
        if (skillToOpen != null) {
            navController.navigateTo(BondhuDestination.SKILLS.route)
        }
    }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: BondhuDestination.CHAT.route
    val current = BondhuDestination.entries.firstOrNull { it.route == currentRoute }
        ?: BondhuDestination.CHAT
    val bottomDestinations = BondhuDestination.entries.filter { it.showInBottomBar }
    val scheme = MaterialTheme.colorScheme

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerShape = RoundedCornerShape(topEnd = 32.dp, bottomEnd = 32.dp),
                drawerContainerColor = scheme.surface
            ) {
                DrawerHeader()
                Text(
                    text = stringResource(R.string.menu_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 24.dp, top = 12.dp, bottom = 4.dp)
                )
                BondhuDestination.entries.forEach { destination ->
                    NavigationDrawerItem(
                        label = { Text(stringResource(destination.title), maxLines = 1) },
                        icon = { Icon(destination.icon, contentDescription = null) },
                        selected = destination.route == currentRoute,
                        colors = NavigationDrawerItemDefaults.colors(
                            selectedContainerColor = scheme.primaryContainer,
                            selectedTextColor = scheme.onPrimaryContainer,
                            selectedIconColor = scheme.onPrimaryContainer
                        ),
                        onClick = {
                            scope.launch { drawerState.close() }
                            navController.navigateTo(destination.route)
                        },
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                    )
                }
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp),
                    color = scheme.outlineVariant
                )
                NavigationDrawerItem(
                    label = { Text(stringResource(R.string.menu_wizard)) },
                    icon = { Icon(Icons.Rounded.Security, contentDescription = null) },
                    selected = false,
                    onClick = {
                        scope.launch { drawerState.close() }
                        onOpenWizard()
                    },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                )
                Spacer(Modifier.height(12.dp))
            }
        }
    ) {
        Scaffold(
            containerColor = scheme.background,
            topBar = {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Spacer(
                                Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(percent = 36))
                                    .background(Brush.linearGradient(LocalBondhuGradients.current.hero))
                            )
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontFamily = BondhuDisplayFont
                                    ),
                                    color = scheme.onBackground
                                )
                                Text(
                                    text = stringResource(current.title),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.onSurfaceVariant
                                )
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(
                                imageVector = Icons.Rounded.Menu,
                                contentDescription = stringResource(R.string.nav_open_menu),
                                tint = scheme.onBackground
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = scheme.background
                    )
                )
            },
            bottomBar = {
                NavigationBar(containerColor = scheme.surface) {
                    bottomDestinations.forEach { destination ->
                        NavigationBarItem(
                            selected = destination.route == currentRoute,
                            onClick = { navController.navigateTo(destination.route) },
                            icon = { Icon(destination.icon, contentDescription = null) },
                            label = {
                                Text(
                                    text = stringResource(destination.title),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        )
                    }
                }
            }
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = BondhuDestination.CHAT.route,
                modifier = Modifier
                    .padding(innerPadding)
                    .fillMaxWidth()
            ) {
                BondhuDestination.entries.forEach { destination ->
                    composable(destination.route) {
                        when (destination) {
                            BondhuDestination.CHAT -> ChatScreen(
                                viewModel = chatViewModel,
                                onOpenPersonas = {
                                    navController.navigateTo(BondhuDestination.PERSONAS.route)
                                }
                            )

                            BondhuDestination.VOICE -> VoiceScreen(
                                viewModel = chatViewModel,
                                settings = settings,
                                repository = repository
                            )

                            BondhuDestination.PERSONAS -> PersonasScreen(
                                settings = settings,
                                repository = repository
                            )

                            BondhuDestination.PROVIDERS -> ProvidersScreen(
                                settings = settings,
                                repository = repository
                            )

                            BondhuDestination.AGENT_RUN -> AgentRunScreen(viewModel = chatViewModel)

                            BondhuDestination.FILES -> FilesScreen()

                            BondhuDestination.ACCESSIBILITY -> AccessibilitySetupScreen()

                            BondhuDestination.SAFETY -> SafetyScreen(
                                settings = settings,
                                repository = repository
                            )

                            BondhuDestination.SKILLS -> SkillsScreen()

                            BondhuDestination.THEMES -> ThemesScreen(
                                settings = settings,
                                repository = repository
                            )

                            BondhuDestination.SELF_UPDATE -> SelfUpdateScreen()

                            BondhuDestination.CALLS -> CallsScreen(
                                settings = settings,
                                repository = repository
                            )

                            BondhuDestination.SETTINGS -> SettingsScreen(
                                settings = settings,
                                repository = repository,
                                onOpenWizard = onOpenWizard,
                                onOpenCalls = {
                                    navController.navigateTo(BondhuDestination.CALLS.route)
                                }
                            )

                            else -> PlaceholderScreen(destination)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DrawerHeader() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 28.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Spacer(
                Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(percent = 34))
                    .background(Brush.linearGradient(LocalBondhuGradients.current.hero))
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Text(
            text = stringResource(R.string.app_tagline),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun NavHostController.navigateTo(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
