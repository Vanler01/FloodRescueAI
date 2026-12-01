package com.example.floodrescue.ui.onboarding

import com.example.floodrescue.R
import androidx.compose.ui.res.stringResource

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.floodrescue.ui.common.appContainer
import com.example.floodrescue.ui.nav.decideStart
import com.example.floodrescue.ui.nav.goClear
import com.example.floodrescue.ui.theme.ModeColors
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(nav: NavController) {
    val c = appContainer()
    LaunchedEffect(Unit) {
        delay(1200)
        nav.goClear(decideStart(c))
    }
    Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(ModeColors.RescuerDark, ModeColors.Rescuer, ModeColors.UserDark))),
        contentAlignment = Alignment.Center,
    ) {
        Column(Modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(Modifier.size(120.dp).background(Color.White.copy(alpha = .18f), CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Shield, contentDescription = null, tint = Color.White, modifier = Modifier.size(72.dp))
            }
            Text("FloodRescue AI", style = MaterialTheme.typography.headlineLarge, color = Color.White, fontWeight = FontWeight.Bold)
            Text(
                stringResource(R.string.r_splash_tagline),
                style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = .9f), textAlign = TextAlign.Center,
            )
            Spacer(Modifier.size(16.dp))
            CircularProgressIndicator(color = Color.White, strokeWidth = 3.dp, modifier = Modifier.size(32.dp))
        }
    }
}
