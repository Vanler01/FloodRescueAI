package com.example.floodrescue.ui.feedback

import com.example.floodrescue.ui.common.thaiCtx
import androidx.annotation.StringRes
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.example.floodrescue.R
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.floodrescue.data.Feedback
import com.example.floodrescue.domain.ConsentGate
import com.example.floodrescue.domain.ConsentItem
import com.example.floodrescue.ui.common.AppScreen
import com.example.floodrescue.ui.common.BigButton
import com.example.floodrescue.ui.common.appContainer
import com.example.floodrescue.ui.nav.Routes
import com.example.floodrescue.ui.theme.ModeColors
import kotlinx.coroutines.launch

/** หมวดข้อเสนอแนะ (resource id) — ค่าที่ส่งขึ้นเซิร์ฟเวอร์ยังเป็นข้อความไทยเดิมผ่าน thaiCtx */
private val CATEGORIES = listOf(R.string.u_feedback_cat_1, R.string.u_feedback_cat_2, R.string.u_feedback_cat_3, R.string.u_feedback_cat_4)
private const val MAX_LEN = 1000

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FeedbackScreen(nav: NavController, mode: String) {
    val c = appContainer()
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val head = if (mode == "rescuer") ModeColors.Rescuer else ModeColors.User
    val consent by c.consent.current.collectAsState(initial = null)
    val canContact = ConsentGate.allows(consent, ConsentItem.FEEDBACK_CONTACT)

    var category by rememberSaveable { mutableStateOf("") }
    var rating by rememberSaveable { mutableIntStateOf(0) }
    var message by rememberSaveable { mutableStateOf("") }
    var contact by rememberSaveable { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var done by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }

    AppScreen(stringResource(R.string.u_feedback_title), onBack = { nav.popBackStack() }, subtitle = stringResource(R.string.u_feedback_subtitle), headerColor = head) {
        if (done) {
            Text(stringResource(R.string.u_feedback_thanks), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.u_feedback_thanks_note), style = MaterialTheme.typography.bodyLarge)
            BigButton(stringResource(R.string.common_back)) { nav.popBackStack() }
            return@AppScreen
        }
        Text(stringResource(R.string.u_feedback_topic), style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CATEGORIES.forEach { cat ->
                FilterChip(selected = category == thaiCtx(ctx).getString(cat), onClick = { category = thaiCtx(ctx).getString(cat) }, label = { Text(stringResource(cat)) },
                    modifier = Modifier.heightIn(min = 48.dp))
            }
        }
        Text(stringResource(R.string.u_feedback_rate), style = MaterialTheme.typography.titleMedium)
        Row {
            (1..5).forEach { i ->
                IconButton({ rating = i }, Modifier.size(52.dp)) {
                    Icon(if (i <= rating) Icons.Filled.Star else Icons.Filled.StarBorder,
                        contentDescription = stringResource(R.string.u_feedback_stars, i), tint = ModeColors.Warn)
                }
            }
        }
        OutlinedTextField(
            value = message, onValueChange = { if (it.length <= MAX_LEN) message = it },
            label = { Text(stringResource(R.string.u_feedback_message)) }, modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp),
            supportingText = { Text("${message.length}/$MAX_LEN") },
        )
        if (canContact) {
            OutlinedTextField(contact, { contact = it.take(100) }, label = { Text(stringResource(R.string.u_feedback_contact)) },
                singleLine = true, modifier = Modifier.fillMaxWidth())
        } else {
            Text(stringResource(R.string.u_feedback_no_contact),
                style = MaterialTheme.typography.bodyMedium)
            TextButton({ nav.navigate(Routes.MY_CONSENT) }) { Text(stringResource(R.string.u_feedback_goto_consent)) }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
        if (sending) androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth())
        BigButton(if (sending) stringResource(R.string.u_feedback_sending) else stringResource(R.string.u_feedback_send), head, enabled = !sending && category.isNotBlank() && message.isNotBlank() && rating in 1..5) {
            scope.launch {
                sending = true; error = null
                if (!c.isOnline()) {
                    error = ctx.getString(R.string.u_feedback_err_offline)
                } else {
                    val ok = runCatching {
                        kotlinx.coroutines.withTimeout(15_000L) {
                            c.backend.submitFeedback(Feedback(category, rating, message.trim(),
                                if (canContact) contact.trim() else "", c.versionName, mode, System.currentTimeMillis()))
                        }
                    }.getOrDefault(false)
                    if (ok) done = true else error = ctx.getString(R.string.u_feedback_err_fail)
                }
                sending = false
            }
        }
        Spacer(Modifier.width(1.dp))
    }
}
