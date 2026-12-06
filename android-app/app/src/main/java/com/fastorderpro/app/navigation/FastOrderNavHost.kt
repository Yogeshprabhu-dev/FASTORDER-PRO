package com.fastorderpro.app.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.fastorderpro.core.designsystem.component.FastOrderBrandMark
import com.fastorderpro.core.designsystem.theme.FastOrderColors
import com.fastorderpro.core.designsystem.theme.FastOrderSpacing
import com.fastorderpro.core.designsystem.theme.ThemePreference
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
    HOME("dashboard", "Home", Icons.Rounded.Home),
    CONNECTIONS("connections", "Connections", Icons.Rounded.Link),
    FILTERS("filters", "Filters", Icons.Rounded.Tune),
    EARNINGS("history", "Earnings", Icons.Rounded.AccountBalanceWallet),
    PROFILE("account", "Profile", Icons.Rounded.Person)
}

private const val PERMISSIONS_ROUTE = "permissions"
private const val DIAGNOSTICS_ROUTE = "diagnostics"
private const val MEMBERSHIP_ROUTE = "membership"
private const val SUPPORT_ROUTE = "support"
private const val OWNER_PORTAL_ROUTE = "owner_portal"

@Composable
fun FastOrderNavHost(
    themePreference: ThemePreference = ThemePreference.SYSTEM,
    onSelectThemePreference: (ThemePreference) -> Unit = {},
    authViewModel: AuthViewModel = hiltViewModel()
) {
    val sessionState by authViewModel.sessionState.collectAsStateWithLifecycle()

    when (sessionState) {
        AuthSessionState.Loading -> {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = FastOrderColors.Background
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(FastOrderSpacing.md)
                    ) {
                        FastOrderBrandMark(subtitle = "Driver Productivity & Order Assistance")
                        Spacer(modifier = Modifier.height(FastOrderSpacing.xs))
                        CircularProgressIndicator(
                            modifier = Modifier.size(28.dp),
                            strokeWidth = 2.5.dp,
                            color = FastOrderColors.PrimaryTeal
                        )
                    }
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
            AuthenticatedShell(
                themePreference = themePreference,
                onSelectThemePreference = onSelectThemePreference,
                authViewModel = authViewModel
            )
        }
    }
}

@Composable
private fun AuthenticatedShell(
    themePreference: ThemePreference,
    onSelectThemePreference: (ThemePreference) -> Unit,
    authViewModel: AuthViewModel
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val showBottomBar = TopLevelRoute.entries.any { it.route == currentDestination?.route }

    fun navigateTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        containerColor = FastOrderColors.Background,
        bottomBar = {
            if (showBottomBar) {
                Column {
                    HorizontalDivider(color = FastOrderColors.SurfaceBorder, thickness = 1.dp)
                    NavigationBar(
                        containerColor = FastOrderColors.BackgroundSecondary,
                        contentColor = FastOrderColors.TextMain,
                        tonalElevation = 0.dp
                    ) {
                        TopLevelRoute.entries.forEach { item ->
                            val selected = currentDestination?.hierarchy?.any { it.route == item.route } == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = item.icon,
                                        contentDescription = item.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = item.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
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
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = TopLevelRoute.HOME.route,
            enterTransition = { fadeIn(animationSpec = tween(180)) },
            exitTransition = { fadeOut(animationSpec = tween(160)) },
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(TopLevelRoute.HOME.route) {
                DashboardRoute(
                    onOpenPermissions = { navController.navigate(PERMISSIONS_ROUTE) },
                    onOpenDiagnostics = { navController.navigate(DIAGNOSTICS_ROUTE) },
                    onOpenConnections = { navigateTopLevel(TopLevelRoute.CONNECTIONS.route) },
                    onOpenFilters = { navigateTopLevel(TopLevelRoute.FILTERS.route) },
                    onOpenEarnings = { navigateTopLevel(TopLevelRoute.EARNINGS.route) },
                    onOpenMembership = { navController.navigate(MEMBERSHIP_ROUTE) },
                    onOpenSupport = { navController.navigate(SUPPORT_ROUTE) }
                )
            }
            composable(TopLevelRoute.CONNECTIONS.route) {
                AppConnectionsRoute(onBack = null)
            }
            composable(TopLevelRoute.FILTERS.route) {
                SmartFiltersRoute()
            }
            composable(TopLevelRoute.EARNINGS.route) {
                HistoryAndEarningsRoute()
            }
            composable(TopLevelRoute.PROFILE.route) {
                AccountProfileRoute(
                    themePreference = themePreference,
                    onSelectThemePreference = onSelectThemePreference,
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
