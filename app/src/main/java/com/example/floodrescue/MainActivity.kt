package com.example.floodrescue
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import com.example.floodrescue.data.local.FloodRescueDatabase
import com.example.floodrescue.data.repository.RescueRepository
import com.example.floodrescue.ui.FloodRescueAppScreen
import com.example.floodrescue.ui.RescueViewModel
import com.example.floodrescue.ui.RescueViewModelFactory
class MainActivity : ComponentActivity() {
private val database by lazy { FloodRescueDatabase.getInstance(applicationContext) }
private val repository by lazy { RescueRepository(database.rescueDao()) }
private val viewModel: RescueViewModel by viewModels {
RescueViewModelFactory(repository)
}
override fun onCreate(savedInstanceState: Bundle?) {
super.onCreate(savedInstanceState)
setContent {
MaterialTheme {
FloodRescueAppScreen(viewModel = viewModel)
}
}
}
}
