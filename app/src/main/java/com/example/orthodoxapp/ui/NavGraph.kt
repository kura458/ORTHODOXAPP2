package com.example.orthodoxapp.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import com.example.orthodoxapp.data.model.UserRole
import com.example.orthodoxapp.ui.components.ProtectedRoute

sealed class Screen(val route: String) {
    object Splash : Screen("splash")
    object Login : Screen("login")
    object Register : Screen("register")
    object ForgotPassword : Screen("forgot_password")
    object SynodDashboard : Screen("synod_dashboard")
    object DioceseDashboard : Screen("diocese_dashboard?id={id}") {
        fun createRoute(id: Long) = "diocese_dashboard?id=$id"
        val baseRoute = "diocese_dashboard"
    }
    object WoredaDashboard : Screen("woreda_dashboard")
    object ChurchDashboard : Screen("church_dashboard")
    object CashierDashboard : Screen("cashier_dashboard")
    object ControllerDashboard : Screen("controller_dashboard")
    object Dashboard : Screen("dashboard") // Member
    object Income : Screen("income")
    object AddIncome : Screen("add_income")
    object Expense : Screen("expense")
    object AddExpense : Screen("add_expense")
    object Transactions : Screen("transactions")
    object Approvals : Screen("approvals")

    object Reports : Screen("reports")
    object OrgManagement : Screen("org_management")
    object Settings : Screen("settings")
    object Profile : Screen("profile")
    object Notifications : Screen("notifications?filter={filter}") {
        fun createRoute(filter: String = "") = if (filter.isNotEmpty()) "notifications?filter=$filter" else "notifications"
    }
    object Chure : Screen("chure")
    object Hierarchy : Screen("hierarchy")
    object NationalMap : Screen("national_map")
    object GlobalPayment : Screen("global_payment")
    object Users : Screen("users")
    object Roles : Screen("roles")
    object Documents : Screen("documents")
    object Personnel : Screen("personnel")
    object Assets : Screen("assets")
    object AuditLogs : Screen("audit_logs")
    object Projects : Screen("projects")
    object Treasury : Screen("treasury")
    object Members : Screen("members")
    object Certificates : Screen("certificates")
    object Language : Screen("language")
    object Receipt : Screen("receipt/{type}/{id}") {
        fun createRoute(type: String, id: Long) = "receipt/$type/$id"
    }
    object ChurchDetail : Screen("church_detail/{id}") {
        fun createRoute(id: Long) = "church_detail/$id"
    }
    object AddOrganization : Screen("add_organization/{type}/{parentId}") {
        fun createRoute(type: String, parentId: Long) = "add_organization/$type/$parentId"
    }
}

@Composable
fun NavGraph(
    navController: NavHostController, 
    viewModel: FinancialViewModel, 
    modifier: Modifier = Modifier
) {
    val performLogout: () -> Unit = {
        viewModel.logout()
        navController.navigate(Screen.Login.route) {
            popUpTo(0) { inclusive = true }
            launchSingleTop = true
        }
    }
    NavHost(
        navController = navController, 
        startDestination = Screen.Splash.route, 
        modifier = modifier
    ) {
        composable(Screen.Splash.route) {
            val restoredUser = viewModel.currentUser.value
            androidx.compose.runtime.LaunchedEffect(restoredUser) {
                if (com.example.orthodoxapp.security.SecurityManager.isTokenValid() && restoredUser != null) {
                    val route = getDashboardRouteForRoleString(
                        restoredUser.role ?: "MEMBER",
                        restoredUser.organizationType
                    )
                    navController.navigate(route) {
                        popUpTo(Screen.Splash.route) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            }
            SplashScreen(
                onGetStarted = {
                    navController.navigate(Screen.Register.route)
                },
                onLoginClick = {
                    navController.navigate(Screen.Login.route) { popUpTo(Screen.Splash.route) { inclusive = true } }
                }
            )
        }

        composable(Screen.Login.route) {
            LoginScreen(
                viewModel = viewModel,
                onLoginSuccess = { role ->
                    val orgType = viewModel.currentUser.value?.organizationType
                    navController.navigate(getDashboardRouteForRoleString(role, orgType)) {
                        popUpTo(Screen.Login.route) { inclusive = true }
                    }
                },
                onNavigateToRegister = { navController.navigate(Screen.Register.route) },
                onForgotPasswordClick = { navController.navigate(Screen.ForgotPassword.route) }
            )
        }

        composable(Screen.Register.route) {
            RegistrationScreen(
                viewModel = viewModel,
                onRegisterSuccess = {
                    navController.navigate(Screen.Login.route) {
                        popUpTo(Screen.Register.route) { inclusive = true }
                    }
                },
                onBackToLogin = { navController.popBackStack() }
            )
        }

        composable(Screen.ForgotPassword.route) {
            ForgotPasswordScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onResetSuccess = { 
                    navController.navigate(Screen.Login.route) {
                        popUpTo(Screen.ForgotPassword.route) { inclusive = true }
                    }
                }
            )
        }

        composable(Screen.SynodDashboard.route) {
            ProtectedRoute(navController, viewModel, listOf(UserRole.ADMIN)) {
                AdminDashboardScreen(viewModel, onNavigate = { navController.navigate(it) }, onLogout = performLogout)
            }
        }

        composable(
            "diocese_dashboard?id={id}",
            arguments = listOf(navArgument("id") { defaultValue = "" })
        ) { backStackEntry ->
            val dioceseId = backStackEntry.arguments?.getString("id")?.toLongOrNull()
            ProtectedRoute(navController, viewModel, listOf(UserRole.ADMIN)) {
                DioceseDashboardScreen(viewModel, overrideDioceseId = dioceseId, onNavigate = { navController.navigate(it) }, onLogout = performLogout)
            }
        }

        composable(Screen.WoredaDashboard.route) {
            ProtectedRoute(navController, viewModel, listOf(UserRole.ADMIN)) {
                WoredaDashboardScreen(viewModel, onNavigate = { navController.navigate(it) }, onLogout = performLogout)
            }
        }

        composable(Screen.CashierDashboard.route) {
            ProtectedRoute(navController, viewModel, listOf(UserRole.CASHIER)) {
                CashierDashboardScreen(viewModel, onNavigate = { navController.navigate(it) }, onLogout = performLogout)
            }
        }

        composable(Screen.ControllerDashboard.route) {
            ProtectedRoute(navController, viewModel, listOf(UserRole.CONTROLLER)) {
                ControllerDashboardScreen(viewModel, onNavigate = { navController.navigate(it) }, onLogout = performLogout)
            }
        }
        composable(Screen.Reports.route) {
            ProtectedRoute(navController, viewModel, listOf(UserRole.ADMIN, UserRole.CASHIER, UserRole.CONTROLLER)) {
                ReportsScreen(viewModel, onBack = { navController.popBackStack() })
            }
        }
        composable(Screen.Personnel.route) {
            ProtectedRoute(navController, viewModel, listOf(UserRole.ADMIN)) {
                PersonnelScreen(viewModel, onBack = { navController.popBackStack() })
            }
        }
        composable(Screen.Assets.route) {
            ProtectedRoute(navController, viewModel, listOf(UserRole.ADMIN)) {
                AssetsScreen(viewModel, onBack = { navController.popBackStack() })
            }
        }

        composable(Screen.AuditLogs.route) {
            ProtectedRoute(navController, viewModel, listOf(UserRole.ADMIN, UserRole.CONTROLLER)) {
                AuditLogScreen(viewModel, onBack = { navController.popBackStack() })
            }
        }

        composable(Screen.Users.route) {
            ProtectedRoute(navController, viewModel, listOf(UserRole.ADMIN)) {
                UsersScreen(viewModel, onBack = { navController.popBackStack() })
            }
        }

        composable(Screen.ChurchDashboard.route) {
            ProtectedRoute(navController, viewModel, listOf(UserRole.ADMIN)) {
                ChurchDashboardScreen(viewModel, onNavigate = { navController.navigate(it) }, onAddIncome = { navController.navigate(Screen.AddIncome.route) }, onAddExpense = { navController.navigate(Screen.AddExpense.route) }, onLogout = performLogout)
            }
        }

        composable(Screen.Dashboard.route) {
            ProtectedRoute(navController, viewModel) {
                DashboardScreen(viewModel, onNavigate = { navController.navigate(it) }, onLogout = performLogout)
            }
        }

        composable(Screen.Income.route) {
            ProtectedRoute(navController, viewModel, listOf(UserRole.ADMIN, UserRole.CASHIER, UserRole.CONTROLLER)) {
                IncomeScreen(viewModel, onAddIncome = { navController.navigate(Screen.AddIncome.route) }, onBack = { navController.popBackStack() })
            }
        }
        composable(Screen.AddIncome.route) {
            ProtectedRoute(navController, viewModel, listOf(UserRole.ADMIN, UserRole.CASHIER)) {
                RecordIncomeScreen(viewModel, onBack = { navController.popBackStack() })
            }
        }
        composable(Screen.Expense.route) {
            ProtectedRoute(navController, viewModel, listOf(UserRole.ADMIN, UserRole.CASHIER, UserRole.CONTROLLER)) {
                ExpenseScreen(viewModel, onAddExpense = { navController.navigate(Screen.AddExpense.route) }, onBack = { navController.popBackStack() })
            }
        }
        composable(Screen.AddExpense.route) {
            ProtectedRoute(navController, viewModel, listOf(UserRole.ADMIN, UserRole.CASHIER)) {
                RecordExpenseScreen(viewModel, onBack = { navController.popBackStack() })
            }
        }
        composable(Screen.Transactions.route) {
            ProtectedRoute(navController, viewModel, listOf(UserRole.ADMIN, UserRole.CASHIER, UserRole.CONTROLLER)) {
                TransactionsListScreen(viewModel, onBack = { navController.popBackStack() }, onNavigate = { navController.navigate(it) })
            }
        }
        composable(Screen.Approvals.route) {
            ProtectedRoute(navController, viewModel, listOf(UserRole.ADMIN, UserRole.CONTROLLER)) {
                ApprovalsScreen(viewModel, onBack = { navController.popBackStack() }, onNavigate = { navController.navigate(it) })
            }
        }
        composable(Screen.Settings.route) {
            ProtectedRoute(navController, viewModel) {
                SettingsScreen(viewModel, onBack = { navController.popBackStack() }, onNavigate = { navController.navigate(it) })
            }
        }
        composable(Screen.Language.route) {
            ProtectedRoute(navController, viewModel) {
                LanguageScreen(viewModel, onBack = { navController.popBackStack() })
            }
        }
        composable(Screen.Profile.route) {
            ProtectedRoute(navController, viewModel) {
                ProfileScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onNavigate = { route -> navController.navigate(route) },
                    onLogout = performLogout
                )
            }
        }
        composable(Screen.Hierarchy.route) { 
            ProtectedRoute(navController, viewModel, allowedRolesForHierarchyRoute()) {
                HierarchyTreeViewScreen(viewModel, onBack = { navController.popBackStack() }, onNavigate = { navController.navigate(it) })
            }
        }
        composable(Screen.OrgManagement.route) {
            ProtectedRoute(navController, viewModel, listOf(UserRole.ADMIN)) {
                OrganizationManagementScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onAddClick = { type -> navController.navigate(Screen.AddOrganization.createRoute(type ?: "Church", 0L)) },
                    onEditClick = { type, id -> navController.navigate(Screen.AddOrganization.createRoute(type, id)) }
                )
            }
        }
        composable(
            route = Screen.Notifications.route,
            arguments = listOf(navArgument("filter") { defaultValue = "" })
        ) { backStackEntry ->
            val filter = backStackEntry.arguments?.getString("filter") ?: ""
            ProtectedRoute(navController, viewModel) {
                NotificationsScreen(viewModel, filter = filter, onBack = { navController.popBackStack() })
            }
        }
        composable(Screen.Chure.route) {
            ProtectedRoute(navController, viewModel) {
                ChureScreen(viewModel, onBack = { navController.popBackStack() }, onNavigate = { navController.navigate(it) })
            }
        }
        composable(Screen.NationalMap.route) {
            ProtectedRoute(navController, viewModel, listOf(UserRole.ADMIN)) {
                NationalMapViewScreen(viewModel, onBack = { navController.popBackStack() })
            }
        }
        composable(Screen.AddOrganization.route) { backStackEntry ->
            val type = backStackEntry.arguments?.getString("type") ?: "Church"
            val parentId = backStackEntry.arguments?.getString("parentId")?.toLongOrNull() ?: 0L
            ProtectedRoute(navController, viewModel, listOf(UserRole.ADMIN)) {
                AddOrganizationScreen(
                    viewModel = viewModel,
                    initialType = type,
                    orgId = if (parentId > 0L) parentId else null,
                    onBack = { navController.popBackStack() }
                )
            }
        }
        composable(Screen.GlobalPayment.route) {
            ProtectedRoute(navController, viewModel) {
                GlobalPaymentScreen(viewModel, onBack = { navController.popBackStack() })
            }
        }
        composable(Screen.Receipt.route) { backStackEntry ->
            val type = backStackEntry.arguments?.getString("type") ?: "INCOME"
            val id = backStackEntry.arguments?.getString("id")?.toLongOrNull() ?: 0L
            ProtectedRoute(navController, viewModel) {
                TransactionReceiptScreen(type = type, id = id, viewModel = viewModel, onBack = { navController.popBackStack() })
            }
        }
        composable(Screen.ChurchDetail.route) { backStackEntry ->
            val id = backStackEntry.arguments?.getString("id")?.toLongOrNull() ?: 0L
            ProtectedRoute(navController, viewModel) {
                ChurchDetailScreen(viewModel = viewModel, churchId = id, onBack = { navController.popBackStack() })
            }
        }
        composable(Screen.Projects.route) {
            ProtectedRoute(navController, viewModel, listOf(UserRole.ADMIN)) {
                ParishProjectsScreen(viewModel, onBack = { navController.popBackStack() })
            }
        }
        composable(Screen.Treasury.route) {
            ProtectedRoute(navController, viewModel, listOf(UserRole.ADMIN, UserRole.CASHIER)) {
                ParishTreasuryScreen(viewModel, onBack = { navController.popBackStack() })
            }
        }
        composable(Screen.Members.route) {
            ProtectedRoute(navController, viewModel, listOf(UserRole.ADMIN)) {
                MemberManagementScreen(viewModel, onBack = { navController.popBackStack() })
            }
        }
        composable(Screen.Certificates.route) {
            ProtectedRoute(navController, viewModel) {
                CertificateScreen(viewModel, onBack = { navController.popBackStack() })
            }
        }
    }
}

internal fun allowedRolesForHierarchyRoute(): List<UserRole> =
    listOf(UserRole.ADMIN, UserRole.CONTROLLER)

internal fun getDashboardRouteForRoleString(role: String, organizationType: String? = null): String {
    return when (UserRole.normalize(role)) {
        "ADMIN" -> when (organizationType?.uppercase()) {
            com.example.orthodoxapp.data.model.OrganizationTypes.PATRIARCHATE -> Screen.SynodDashboard.route
            com.example.orthodoxapp.data.model.OrganizationTypes.DIOCESE -> Screen.DioceseDashboard.baseRoute
            com.example.orthodoxapp.data.model.OrganizationTypes.WOREDA -> Screen.WoredaDashboard.route
            com.example.orthodoxapp.data.model.OrganizationTypes.LOCAL_CHURCH -> Screen.ChurchDashboard.route
            else -> when (role.lowercase()) {
                "synod_admin" -> Screen.SynodDashboard.route
                "diocese_admin" -> Screen.DioceseDashboard.baseRoute
                "woreda_admin" -> Screen.WoredaDashboard.route
                "church_admin" -> Screen.ChurchDashboard.route
                else -> Screen.SynodDashboard.route
            }
        }
        "CASHIER" -> Screen.CashierDashboard.route
        "CONTROLLER" -> Screen.ControllerDashboard.route
        else -> Screen.Dashboard.route
    }
}
