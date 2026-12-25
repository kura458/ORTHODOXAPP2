package com.example.orthodoxapp.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.example.orthodoxapp.data.model.OrganizationTypes
import com.example.orthodoxapp.data.model.UserRole
import com.example.orthodoxapp.security.SecurityManager
import com.example.orthodoxapp.ui.theme.OrthodoxBlue
import com.example.orthodoxapp.ui.theme.OrthodoxGold
import com.example.orthodoxapp.ui.theme.SurfaceWhite
import com.example.orthodoxapp.ui.theme.TextSecondary
import com.example.orthodoxapp.utils.AppPermissions

data class RoleNavItem(
    val route: String,
    val label: String,
    val icon: ImageVector
)

fun hasAdminPermission(permission: String): Boolean {
    return SecurityManager.hasPermission(permission)
}

fun getBottomNavItemsForRole(
    role: UserRole,
    organizationType: String?,
    strings: com.example.orthodoxapp.util.AppStrings = com.example.orthodoxapp.util.EnglishStrings
): List<RoleNavItem> {
    return when (role) {
        UserRole.ADMIN -> when (organizationType?.uppercase()) {
            OrganizationTypes.PATRIARCHATE -> buildList {
                add(RoleNavItem(Screen.SynodDashboard.route, strings.overview, Icons.Default.Dashboard))
                if (hasAdminPermission(AppPermissions.MANAGE_ORGANIZATION)) {
                    add(RoleNavItem(Screen.OrgManagement.route, strings.orgs, Icons.Default.AccountTree))
                }
                if (hasAdminPermission(AppPermissions.VIEW_FINANCIAL_REPORTS)) {
                    add(RoleNavItem(Screen.Reports.route, strings.reports, Icons.Default.Assessment))
                }
                if (hasAdminPermission(AppPermissions.MANAGE_USERS)) {
                    add(RoleNavItem(Screen.Users.route, strings.staff, Icons.Default.Group))
                }
                add(RoleNavItem(Screen.Profile.route, strings.profile, Icons.Default.Person))
            }
            OrganizationTypes.DIOCESE -> buildList {
                add(RoleNavItem(Screen.DioceseDashboard.baseRoute, strings.overview, Icons.Default.Dashboard))
                if (hasAdminPermission(AppPermissions.MANAGE_ORGANIZATION)) {
                    add(RoleNavItem(Screen.OrgManagement.route, strings.orgs, Icons.Default.AccountTree))
                }
                if (hasAdminPermission(AppPermissions.APPROVE_TRANSACTIONS)) {
                    add(RoleNavItem(Screen.Approvals.route, strings.approvals, Icons.AutoMirrored.Filled.FactCheck))
                }
                if (hasAdminPermission(AppPermissions.VIEW_FINANCIAL_REPORTS)) {
                    add(RoleNavItem(Screen.Reports.route, strings.reports, Icons.Default.Assessment))
                }
                add(RoleNavItem(Screen.Profile.route, strings.profile, Icons.Default.Person))
            }
            OrganizationTypes.WOREDA -> buildList {
                add(RoleNavItem(Screen.WoredaDashboard.route, strings.overview, Icons.Default.Dashboard))
                if (hasAdminPermission(AppPermissions.MANAGE_ORGANIZATION)) {
                    add(RoleNavItem(Screen.OrgManagement.route, strings.churches, Icons.Default.Church))
                }
                if (hasAdminPermission(AppPermissions.MANAGE_USERS)) {
                    add(RoleNavItem(Screen.Members.route, strings.members, Icons.Default.People))
                }
                if (hasAdminPermission(AppPermissions.VIEW_FINANCIAL_REPORTS)) {
                    add(RoleNavItem(Screen.Reports.route, strings.reports, Icons.Default.Assessment))
                }
                add(RoleNavItem(Screen.Profile.route, strings.profile, Icons.Default.Person))
            }
            else -> buildList {
                add(RoleNavItem(Screen.ChurchDashboard.route, strings.overview, Icons.Default.Dashboard))
                if (hasAdminPermission(AppPermissions.MANAGE_USERS)) {
                    add(RoleNavItem(Screen.Members.route, strings.members, Icons.Default.People))
                }
                if (hasAdminPermission(AppPermissions.APPROVE_TRANSACTIONS)) {
                    add(RoleNavItem(Screen.Approvals.route, strings.approvals, Icons.AutoMirrored.Filled.FactCheck))
                }
                if (hasAdminPermission(AppPermissions.VIEW_FINANCIAL_REPORTS)) {
                    add(RoleNavItem(Screen.Reports.route, strings.reports, Icons.Default.Assessment))
                }
                add(RoleNavItem(Screen.Profile.route, strings.profile, Icons.Default.Person))
            }
        }
        UserRole.CASHIER -> buildList {
            add(RoleNavItem(Screen.CashierDashboard.route, strings.dashboard, Icons.Default.Dashboard))
            if (hasAdminPermission(AppPermissions.RECORD_INCOME)) {
                add(RoleNavItem(Screen.AddIncome.route, strings.income, Icons.Default.AddCircle))
            }
            if (hasAdminPermission(AppPermissions.RECORD_EXPENSE)) {
                add(RoleNavItem(Screen.AddExpense.route, strings.expenses, Icons.Default.RemoveCircle))
            }
            if (hasAdminPermission(AppPermissions.VIEW_FINANCIAL_RECORDS)) {
                add(RoleNavItem(Screen.Transactions.route, strings.ledger, Icons.AutoMirrored.Filled.ReceiptLong))
            }
            add(RoleNavItem(Screen.Profile.route, strings.profile, Icons.Default.Person))
        }
        UserRole.CONTROLLER -> listOf(
            RoleNavItem(Screen.ControllerDashboard.route, strings.home, Icons.Default.Dashboard),
            RoleNavItem(Screen.Approvals.route, strings.reviews, Icons.AutoMirrored.Filled.FactCheck),
            RoleNavItem(Screen.AuditLogs.route, strings.audit, Icons.Default.Security),
            RoleNavItem(Screen.Reports.route, strings.reports, Icons.Default.Assessment),
            RoleNavItem(Screen.Profile.route, strings.profile, Icons.Default.Person)
        )
        UserRole.MEMBER -> listOf(
            RoleNavItem(Screen.Dashboard.route, strings.home, Icons.Default.Home),
            RoleNavItem(Screen.GlobalPayment.route, strings.give, Icons.Default.VolunteerActivism),
            RoleNavItem(Screen.Notifications.createRoute(), strings.alerts, Icons.Default.Notifications),
            RoleNavItem(Screen.Profile.route, strings.profile, Icons.Default.Person)
        )
    }
}

@Composable
fun RoleNavigationBar(
    role: UserRole,
    organizationType: String?,
    currentRoute: String,
    onNavigate: (String) -> Unit
) {
    if (!SecurityManager.isTokenValid()) return
    val strings = com.example.orthodoxapp.util.LocalAppStrings.current
    val items = getBottomNavItemsForRole(role, organizationType, strings)
    NavigationBar(
        containerColor = SurfaceWhite,
        contentColor = OrthodoxBlue
    ) {
        items.forEach { item ->
            val selected = currentRoute.substringBefore("?") == item.route.substringBefore("?")
            NavigationBarItem(
                selected = selected,
                onClick = {
                    if (!selected) {
                        onNavigate(item.route)
                    }
                },
                icon = {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = item.label
                    )
                },
                label = {
                    Text(
                        text = item.label,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = OrthodoxBlue,
                    selectedTextColor = OrthodoxBlue,
                    indicatorColor = OrthodoxGold.copy(alpha = 0.22f),
                    unselectedIconColor = TextSecondary,
                    unselectedTextColor = TextSecondary
                )
            )
        }
    }
}
