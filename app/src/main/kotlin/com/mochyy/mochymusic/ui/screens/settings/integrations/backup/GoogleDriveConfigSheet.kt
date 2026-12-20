// configuring Google Drive Desktop OAuth credentials and optional redirect-URL paste fallback

package com.mochyy.mochymusic.ui.screens.settings.integrations.backup

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.backup.OAuthCredentials
import com.mochyy.mochymusic.ui.component.SheetLabel
import com.mochyy.mochymusic.ui.component.SheetPillButton
import com.mochyy.mochymusic.ui.component.SheetTextField
import com.mochyy.mochymusic.ui.screens.search.SearchColors
import com.mochyy.mochymusic.viewmodels.CloudBackupViewModel
import kotlinx.coroutines.launch

private val ProblemColor = Color(0xFFFF8A80)

@Composable
internal fun GoogleDriveConfigContent(
    viewModel: CloudBackupViewModel,
    customCredentials: OAuthCredentials?,
    hasPendingLogin: Boolean,
    onSavedAndStartSignIn: () -> Unit,
    onRedirectSubmitted: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    var clientId by rememberSaveable(customCredentials?.clientId) { mutableStateOf(customCredentials?.clientId.orEmpty()) }
    // keep the client secret out of saved instance state
    var clientSecret by remember(customCredentials?.clientSecret) { mutableStateOf(customCredentials?.clientSecret.orEmpty()) }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }

    var redirectUrl by remember { mutableStateOf("") }
    var redirectProblem by remember { mutableStateOf<String?>(null) }

    val invalidClientIdText = stringResource(R.string.gdrive_invalid_client_id)
    val invalidRedirectText = stringResource(R.string.gdrive_invalid_redirect_url)
    val canSubmit = clientId.isNotBlank() && !busy

    fun submitCredentials() {
        if (!canSubmit) return
        keyboard?.hide()
        busy = true
        problem = null
        scope.launch {
            val saved = viewModel.saveGoogleDriveCredentials(clientId, clientSecret)
            busy = false
            if (saved) {
                onSavedAndStartSignIn()
            } else {
                problem = invalidClientIdText
            }
        }
    }

    fun submitRedirect() {
        keyboard?.hide()
        if (viewModel.submitGoogleDriveRedirect(redirectUrl)) {
            redirectProblem = null
            onRedirectSubmitted()
        } else {
            redirectProblem = invalidRedirectText
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 12.dp),
    ) {
        Text(stringResource(R.string.gdrive_config_title), color = SearchColors.Primary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(stringResource(R.string.gdrive_config_body), color = SearchColors.Secondary, fontSize = 14.sp, lineHeight = 20.sp)
        Spacer(Modifier.height(22.dp))

        SheetLabel(stringResource(R.string.gdrive_client_id))
        Spacer(Modifier.height(8.dp))
        SheetTextField(
            value = clientId,
            onValueChange = {
                clientId = it
                problem = null
            },
            placeholder = stringResource(R.string.gdrive_client_id_hint),
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
        )
        Spacer(Modifier.height(18.dp))

        SheetLabel(stringResource(R.string.gdrive_client_secret))
        Spacer(Modifier.height(8.dp))
        SheetTextField(
            value = clientSecret,
            onValueChange = {
                clientSecret = it
                problem = null
            },
            placeholder = stringResource(R.string.gdrive_client_secret_hint),
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submitCredentials() }),
            visualTransformation = PasswordVisualTransformation(),
        )

        problem?.let {
            Text(it, color = ProblemColor, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 12.dp, start = 4.dp))
        }
        Spacer(Modifier.height(22.dp))

        SheetPillButton(
            text = stringResource(R.string.gdrive_save_and_sign_in),
            onClick = ::submitCredentials,
            enabled = canSubmit,
        )

        if (customCredentials?.isConfigured == true) {
            Spacer(Modifier.height(8.dp))
            TextButton(
                onClick = {
                    viewModel.clearGoogleDriveCredentials()
                    clientId = ""
                    clientSecret = ""
                    problem = null
                },
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) {
                Text(stringResource(R.string.gdrive_clear_custom), color = SearchColors.Secondary)
            }
        }

        if (hasPendingLogin) {
            Spacer(Modifier.height(20.dp))
            SheetLabel(stringResource(R.string.gdrive_paste_redirect_title))
            Spacer(Modifier.height(8.dp))
            SheetTextField(
                value = redirectUrl,
                onValueChange = {
                    redirectUrl = it
                    redirectProblem = null
                },
                placeholder = stringResource(R.string.gdrive_paste_redirect_hint),
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submitRedirect() }),
            )
            redirectProblem?.let {
                Text(it, color = ProblemColor, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 8.dp, start = 4.dp))
            }
            Spacer(Modifier.height(14.dp))
            SheetPillButton(
                text = stringResource(R.string.gdrive_finish_redirect),
                onClick = ::submitRedirect,
                enabled = redirectUrl.isNotBlank(),
            )
        }
    }
}
