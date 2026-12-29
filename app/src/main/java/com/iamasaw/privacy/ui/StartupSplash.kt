package com.iamasaw.privacy.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.iamasaw.privacy.R
import kotlinx.coroutines.delay

private const val LABEL_INTERVAL_MILLIS = 1_200L
private const val LABEL_FADE_MILLIS = 500

@Composable
internal fun StartupSplash(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        Box(
            modifier = Modifier.size(dimensionResource(R.dimen.startup_logo_size)),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.startup_logo),
                contentDescription = null,
                modifier = Modifier.requiredSize(dimensionResource(R.dimen.startup_logo_canvas_size)),
            )
        }
        Box(
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
                    ).padding(start = 24.dp, end = 24.dp, top = 20.dp),
        ) {
            RotatingStartupLabel()
        }
    }
}

@Composable
private fun RotatingStartupLabel() {
    val labels = stringArrayResource(R.array.startup_labels).distinct()
    if (labels.isEmpty()) return

    var currentLabel by remember(labels) { mutableStateOf(labels.random()) }

    LaunchedEffect(labels) {
        if (labels.size == 1) return@LaunchedEffect

        while (true) {
            delay(LABEL_INTERVAL_MILLIS)
            currentLabel = labels.filterNot { it == currentLabel }.random()
        }
    }

    Crossfade(
        targetState = currentLabel,
        animationSpec = tween(durationMillis = LABEL_FADE_MILLIS),
        label = "Startup label",
    ) { label ->
        Text(
            text = label,
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
    }
}
