package com.fastorderpro.app.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.fastorderpro.core.designsystem.component.FastOrderCard
import com.fastorderpro.core.designsystem.theme.FastOrderColors
import com.fastorderpro.feature.authentication.AccountProfileRoute
import com.fastorderpro.feature.authentication.AuthRoute
import com.fastorderpro.feature.authentication.AuthSessionState
import com.fastorderpro.feature.authentication.AuthViewModel
import com.fastorderpro.feature.connections.AppConnectionsRoute
import com.fastorderpro.feature.dashboard.DashboardRoute
import com.fastorderpro.feature.dashboard.DetectionDiagnosticsRoute
import com.fastorderpro.feature.dashboard.PermissionCentreRoute
import com.fastorderpro.feature.filters.SmartFiltersRoute
import com.fastorderpro.feature.history.HistoryAndEarningsRoute
import com.fastorderpro.feature.membership.MembershipRoute
import com.fastorderpro.feature.owner.OwnerPortalRoute
import com.fastorderpro.feature.support.SupportRoute

enum class TopLevelRoute(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    DASHBOARD("dashboard", "Dashboard", Icons.Rounded.Dashboard),
    FILTERS("filters", "Filters", Icons.Rounded.Tune),
    HISTORY("history", "History", Icons.Rounded.History),
    ACCOUNT("account", "Account", Icons.Rounded.AccountCircle)
}

private const val PERMISSIONS_ROUTE = "permissions"
private const val DIAGNOSTICS_ROUTE = "diagnostics"
private const val CONNECTIONS_ROUTE = "connections"
private const val MEMBERSHIP_ROUTE = "membership"
private const val SUPPORT_ROUTE = "support"
private const val OWNER_PORTAL_ROUTE = "owner_portal"

@Composable
fun FastOrderNavHost(
    authViewModel: AuthViewModel = hiltViewModel()
) {
    val sessionState by authViewModel.sessionState.collectAsStateWithLifecycle()

    when (sessionState) {
        AuthSessionState.Loading -> {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = FastOrderColors.Background
            ) {
                Box(contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = FastOrderColors.PrimaryTeal)
                }
            }
        }

        AuthSessionState.SignedOut -> {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = FastOrderColors.Background
            ) {
                AuthRoute(viewModel = authViewModel)
            }
        }

        is AuthSessionState.SignedIn -> {
            AuthenticatedShell(authViewModel = authViewModel)
        }
    }
}

@Composable
private fun AuthenticatedShell(
    authViewModel: AuthViewModel
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val showBottomBar = TopLevelRoute.entries.any { it.route == currentDestination?.route }

    Scaffold(
        containerColor = FastOrderColors.Background,
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(
                    containerColor = FastOrderColors.Surface,
                    contentColor = FastOrderColors.TextMain
                ) {
                    TopLevelRoute.entries.forEach { item ->
                        val selected = currentDestination?.hierarchy?.any { it.route == item.route } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(item.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(item.icon, contentDescription = item.label) },
                            label = { Text(item.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = FastOrderColors.PrimaryTeal,
                                selectedTextColor = FastOrderColors.PrimaryTeal,
                                unselectedIconColor = FastOrderColors.TextSecondary,
                                unselectedTextColor = FastOrderColors.TextSecondary,
                                indicatorColor = FastOrderColors.PrimaryTeal.copy(alpha = 0.14f)
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = TopLevelRoute.DASHBOARD.route,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(TopLevelRoute.DASHBOARD.route) {
                DashboardRoute(
                    onOpenPermissions = { navController.navigate(PERMISSIONS_ROUTE) },
                    onOpenDiagnostics = { navController.navigate(DIAGNOSTICS_ROUTE) },
                    onOpenConnections = { navController.navigate(CONNECTIONS_ROUTE) }
                )
            }
            composable(TopLevelRoute.FILTERS.route) {
                SmartFiltersRoute()
            }
            composable(TopLevelRoute.HISTORY.route) {
                HistoryAndEarningsRoute()
            }
            composable(TopLevelRoute.ACCOUNT.route) {
                AccountProfileRoute(
                    onOpenMembership = { navController.navigate(MEMBERSHIP_ROUTE) },
                    onOpenSupport = { navController.navigate(SUPPORT_ROUTE) },
                    onOpenOwnerPortal = { navController.navigate(OWNER_PORTAL_ROUTE) },
                    viewModel = authViewModel
                )
            }
            composable(PERMISSIONS_ROUTE) {
                PermissionCentreRoute(
                    onBack = { navController.popBackStack() }
                )
            }
            composable(DIAGNOSTICS_ROUTE) {
                DetectionDiagnosticsRoute(
                    onBack = { navController.popBackStack() }
                )
            }
            composable(CONNECTIONS_ROUTE) {
                AppConnectionsRoute(
                    onBack = { navController.popBackStack() }
                )
            }
            composable(MEMBERSHIP_ROUTE) {
                MembershipRoute(
                    onBack = { navController.popBackStack() }
                )
            }
            composable(SUPPORT_ROUTE) {
                SupportRoute(
                    onBack = { navController.popBackStack() }
                )
            }
            composable(OWNER_PORTAL_ROUTE) {
                OwnerPortalRoute(
                    onExit = { navController.popBackStack() }
                )
            }
        }
    }
}

@Composable
private fun MilestoneModulePlaceholder(
    title: String,
    description: String
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        FastOrderCard {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}
