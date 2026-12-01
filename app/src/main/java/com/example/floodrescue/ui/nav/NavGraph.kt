package com.example.floodrescue.ui.nav

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.navigation.NavController
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.floodrescue.AppContainer
import com.example.floodrescue.domain.ConsentGate
import com.example.floodrescue.domain.UpdateState
import com.example.floodrescue.ui.consent.MyConsentScreen
import com.example.floodrescue.ui.feedback.FeedbackScreen
import com.example.floodrescue.ui.onboarding.ConsentScreen
import com.example.floodrescue.ui.onboarding.ModeChooserScreen
import com.example.floodrescue.ui.onboarding.PermissionsOnboardingScreen
import com.example.floodrescue.ui.onboarding.SplashScreen
import com.example.floodrescue.ui.rescuer.RescuerCaseDetailScreen
import com.example.floodrescue.ui.rescuer.RescuerCasesScreen
import com.example.floodrescue.ui.rescuer.RescuerMenuScreen
import com.example.floodrescue.ui.rescuer.RescuerMineScreen
import com.example.floodrescue.ui.rescuer.RescuerProfileScreen
import com.example.floodrescue.ui.rescuer.RescuerReadyScreen
import com.example.floodrescue.ui.rescuer.RescuerTermsScreen
import com.example.floodrescue.ui.settings.AboutScreen
import com.example.floodrescue.ui.settings.DocScreen
import com.example.floodrescue.ui.settings.ForceUpdateScreen
import com.example.floodrescue.ui.settings.SettingsScreen
import com.example.floodrescue.ui.user.CaseStatusScreen
import com.example.floodrescue.ui.user.EmergencyScreen
import com.example.floodrescue.ui.user.FamilyScreen
import com.example.floodrescue.ui.user.ProfileScreen
import com.example.floodrescue.ui.user.SosScreen
import com.example.floodrescue.ui.user.UserMenuScreen
import com.example.floodrescue.ui.videos.VideosScreen
import kotlinx.coroutines.flow.first

/**
 * หน้าแรกหลัง Splash: บังคับอัปเดต > ขอความยินยอม (ครั้งแรก/นโยบายเปลี่ยน) > หน้าเลือกโหมด
 * Splash เรียกฟังก์ชันนี้แล้ว navigate ไปผลลัพธ์ (ล้าง back stack)
 */
suspend fun decideStart(c: AppContainer): String {
    val upd = runCatching { kotlinx.coroutines.withTimeoutOrNull(4000) { c.updates.check() } }.getOrNull()   // เน็ตแย่ = ไม่รอนาน
    if (upd?.state == UpdateState.FORCE) return Routes.FORCE_UPDATE
    c.incidents.restore()
    if (com.example.floodrescue.ui.common.Lang.saved(c.context) == null) return Routes.LANGUAGE   // v0.3.0: ครั้งแรกเลือกภาษาก่อน
    return if (ConsentGate.isValid(runCatching { c.consent.current.first() }.getOrNull())) Routes.MODE else Routes.CONSENT
}

/** ไปหน้าใหม่แบบล้างหน้าก่อนหน้าทั้งหมด (ใช้หลัง Splash / หลังยินยอม) */
fun NavController.goClear(route: String) = navigate(route) { popUpTo(0) { inclusive = true }; launchSingleTop = true }

@Composable
fun AppNavigation(nav: NavHostController = rememberNavController()) {
    NavHost(
        navController = nav, startDestination = Routes.SPLASH,
        enterTransition = { slideInHorizontally { it / 3 } + fadeIn() }, exitTransition = { fadeOut() },
        popEnterTransition = { fadeIn() }, popExitTransition = { slideOutHorizontally { it / 3 } + fadeOut() },
    ) {
        // worker A
        composable(Routes.SPLASH) { SplashScreen(nav) }
        composable(Routes.LANGUAGE) { com.example.floodrescue.ui.onboarding.LanguageScreen(nav) }
        composable(Routes.CONSENT) { ConsentScreen(nav) }
        composable(Routes.PERMISSIONS) { PermissionsOnboardingScreen(nav) }
        composable(Routes.MODE) { ModeChooserScreen(nav) }
        composable(Routes.MY_CONSENT) { MyConsentScreen(nav) }
        // worker B
        composable(Routes.USER_MENU) { UserMenuScreen(nav) }
        composable(Routes.SOS) { SosScreen(nav) }
        composable(Routes.CASE_STATUS) { CaseStatusScreen(nav) }
        composable(Routes.PROFILE) { ProfileScreen(nav) }
        // worker C
        composable(Routes.RESCUER_MENU) { RescuerMenuScreen(nav) }
        composable(Routes.RESCUER_READY) { RescuerReadyScreen(nav) }
        composable(Routes.RESCUER_CASES) { RescuerCasesScreen(nav) }
        composable(Routes.RESCUER_CASE) { RescuerCaseDetailScreen(nav, it.arguments?.getString("id").orEmpty()) }
        composable(Routes.RESCUER_MINE) { RescuerMineScreen(nav) }
        composable(Routes.RESCUER_PROFILE) { RescuerProfileScreen(nav) }
        composable(Routes.RESCUER_TERMS) { RescuerTermsScreen(nav) }
        composable(Routes.COORDINATOR) { com.example.floodrescue.ui.coordinator.CoordinatorScreen(nav) }
        // worker D
        composable(Routes.FAMILY) { FamilyScreen(nav) }
        composable(Routes.EMERGENCY) { EmergencyScreen(nav) }
        composable(Routes.VIDEOS) { VideosScreen(nav, it.arguments?.getString("mode") ?: "user") }
        // worker E
        composable(Routes.SETTINGS) { SettingsScreen(nav, it.arguments?.getString("mode") ?: "user") }
        composable(Routes.ABOUT) { AboutScreen(nav) }
        composable(Routes.DOC) { DocScreen(nav, it.arguments?.getString("name") ?: "privacy") }
        composable(Routes.FEEDBACK) { FeedbackScreen(nav, it.arguments?.getString("mode") ?: "user") }
        composable(Routes.FORCE_UPDATE) { ForceUpdateScreen(nav) }
    }
}
