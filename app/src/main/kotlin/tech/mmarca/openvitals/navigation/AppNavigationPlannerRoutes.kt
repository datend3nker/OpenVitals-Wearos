package tech.mmarca.openvitals.navigation

import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import tech.mmarca.openvitals.core.presentation.DateTimeFormatterProvider
import tech.mmarca.openvitals.core.presentation.UnitFormatter
import tech.mmarca.openvitals.features.dashboard.DashboardWidgetId
import tech.mmarca.openvitals.features.planner.DietPlanScreen
import tech.mmarca.openvitals.features.planner.PlannerScreen
import tech.mmarca.openvitals.features.planner.PlannerScreeningScreen
import tech.mmarca.openvitals.features.planner.PlannerTrendsScreen
import tech.mmarca.openvitals.features.planner.PlannerTrendsViewModel
import tech.mmarca.openvitals.features.planner.PlannerViewModel

internal fun NavGraphBuilder.plannerRoutes(
    navController: NavController,
    unitFormatter: UnitFormatter,
    dateTimeFormatterProvider: DateTimeFormatterProvider,
) {
    val openBodyProfile = { navController.navigate(Screen.SettingsBodyProfile.route) }
    composable(Screen.Planner.route) {
        PlannerScreen(
            viewModel = hiltViewModel<PlannerViewModel>(),
            unitFormatter = unitFormatter,
            dateTimeFormatterProvider = dateTimeFormatterProvider,
            onOpenScreening = { navController.navigate(Screen.PlannerScreening.route) },
            onOpenPlan = { navController.navigate(Screen.PlannerPlan.route) },
            onOpenBodyProfile = openBodyProfile,
            onOpenTrends = { navController.navigate(Screen.PlannerTrends.route) },
        )
    }
    composable(Screen.PlannerTrends.route) {
        val openMetric = { metric: DashboardWidgetId -> navController.navigate(Screen.Metric.createRoute(metric.name)) }
        PlannerTrendsScreen(
            viewModel = hiltViewModel<PlannerTrendsViewModel>(),
            unitFormatter = unitFormatter,
            dateTimeFormatterProvider = dateTimeFormatterProvider,
            onOpenWeight = { openMetric(DashboardWidgetId.WEIGHT) },
            onOpenLeanMass = { openMetric(DashboardWidgetId.LEAN_MASS) },
            onOpenTrainingLoad = { navController.navigate(CardioLoadDetailRoute) },
            onOpenSleep = { navController.navigate(Screen.Sleep.route) },
            onOpenRestingHeartRate = { openMetric(DashboardWidgetId.RESTING_HEART_RATE) },
        )
    }
    composable(Screen.PlannerScreening.route) {
        PlannerScreeningScreen(
            viewModel = hiltViewModel<PlannerViewModel>(),
            onOpenBodyProfile = openBodyProfile,
            onDone = { navController.popBackStack() },
        )
    }
    composable(Screen.PlannerPlan.route) {
        DietPlanScreen(
            viewModel = hiltViewModel<PlannerViewModel>(),
            onDone = { navController.popBackStack() },
        )
    }
}
