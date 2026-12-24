package com.mks.hackerspaces.ui.welcome

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mks.hackerspaces.R
import com.mks.hackerspaces.data.catalog.Sources
import com.mks.hackerspaces.ui.SourceSwitches
import com.mks.hackerspaces.ui.theme.Space4

private val MAX_WIDTH = 560.dp

/**
 * First run: which sources to use. Nothing is saved until [onConfirm], so leaving with back or
 * closing the app just asks again next time.
 */
@Composable
fun WelcomeScreen(initial: Sources, onConfirm: (Sources) -> Unit) {
    var spaceApi by rememberSaveable { mutableStateOf(initial.spaceApi) }
    var fablabs by rememberSaveable { mutableStateOf(initial.fablabs) }

    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // The button stays in sight; what doesn't fit above it scrolls
            Column(
                Modifier
                    .weight(1f)
                    .widthIn(max = MAX_WIDTH)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Space4.xl, vertical = Space4.l)
            ) {
                Text(
                    stringResource(R.string.settings_sources_title),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.semantics { heading() },
                )
                Spacer(Modifier.height(Space4.s))
                Text(stringResource(R.string.welcome_intro), style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(Space4.xl))
                SourceSwitches(
                    sources = Sources(spaceApi, fablabs),
                    onChange = {
                        spaceApi = it.spaceApi
                        fablabs = it.fablabs
                    },
                    fablabsNote = stringResource(R.string.welcome_fablabs_download),
                )
                Spacer(Modifier.height(Space4.l))
                Text(
                    stringResource(R.string.welcome_later),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Button(
                onClick = { onConfirm(Sources(spaceApi, fablabs)) },
                modifier = Modifier
                    .widthIn(max = MAX_WIDTH)
                    .fillMaxWidth()
                    .padding(horizontal = Space4.xl, vertical = Space4.m),
            ) {
                Text(stringResource(R.string.welcome_confirm))
            }
        }
    }
}
