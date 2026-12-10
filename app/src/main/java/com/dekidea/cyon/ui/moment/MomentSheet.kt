package com.dekidea.cyon.ui.moment

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.dekidea.cyon.domain.Cyoa
import com.dekidea.cyon.domain.CyoaOption
import com.dekidea.cyon.domain.CyoaSource
import com.dekidea.cyon.domain.TuneUrlMoment
import com.dekidea.cyon.player.PlayerController
import com.dekidea.cyon.player.PresentedMoment
import com.dekidea.cyon.tuneurl.MomentAction
import kotlinx.coroutines.delay

/**
 * Shows the presented TuneURL moment (iOS `InterestViewController`): a call to
 * action sheet, or for CYOA moments the "What happens next?" choice with its
 * countdown. A CYOA sheet can't be swiped away: the countdown decides.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MomentHost(presented: PresentedMoment?, controller: PlayerController, cyoa: CyoaSource) {
    val p = presented ?: return
    val moment = p.moment
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { !(moment.isCyoa && it == SheetValue.Hidden) },
    )
    ModalBottomSheet(
        onDismissRequest = { if (!moment.isCyoa) controller.dismissMoment() },
        sheetState = sheetState,
    ) {
        Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 8.dp)) {
            if (moment.isCyoa) CyoaChoice(moment, controller, cyoa)
            else CallToAction(moment, controller)
        }
    }
}

@Composable
private fun CallToAction(moment: TuneUrlMoment, controller: PlayerController) {
    val context = LocalContext.current
    val action = remember(moment) { MomentAction.of(moment) }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (moment.name.isNotEmpty()) Text(moment.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        if (moment.description.isNotEmpty()) Text(moment.description, textAlign = TextAlign.Center)
        val preview = when (action) {
            is MomentAction.OpenPage -> action.url
            is MomentAction.SaveMoment -> action.previewUrl
            else -> null
        }
        preview?.let { WebPreview(it) { controller.markMomentInteracted() } }
        if (action != MomentAction.None) {
            Button(
                onClick = {
                    perform(context, action, controller)
                    controller.dismissMoment()
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(action.label) }
        }
        TextButton(onClick = controller::dismissMoment) { Text("Close") }
    }
}

private fun perform(context: Context, action: MomentAction, controller: PlayerController) {
    val intent = when (action) {
        is MomentAction.OpenPage -> action.url?.let { Intent(Intent.ACTION_VIEW, Uri.parse(it)) }
        is MomentAction.Call -> action.uri?.let { Intent(Intent.ACTION_DIAL, Uri.parse(it)) }
        is MomentAction.Message -> action.uri?.let { Intent(Intent.ACTION_SENDTO, Uri.parse(it)) }
        is MomentAction.SaveMoment -> { controller.bookmark(); null }
        MomentAction.None -> null
    }
    if (intent == null) {
        if (action !is MomentAction.SaveMoment) Log.w("CYON-TURL", "no valid target for $action")
        return
    }
    try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        Log.w("CYON-TURL", "no app for $intent")
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun WebPreview(url: String, onTouch: () -> Unit) {
    AndroidView(
        factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                webViewClient = WebViewClient()
                setOnTouchListener { v, _ -> onTouch(); v.performClick(); false }
                loadUrl(url)
            }
        },
        modifier = Modifier.fillMaxWidth().height(320.dp).clip(RoundedCornerShape(16.dp)),
    )
}

@Composable
private fun CyoaChoice(moment: TuneUrlMoment, controller: PlayerController, source: CyoaSource) {
    var options by remember(moment) { mutableStateOf<List<CyoaOption>?>(null) }
    var countdown by remember(moment) { mutableIntStateOf(Cyoa.CHOICE_COUNTDOWN_SECONDS) }
    var done by remember(moment) { mutableStateOf(false) }
    val defaultUrl = remember(moment) { MomentAction.defaultCyoaUrl(moment) }

    fun finish(url: String?, title: String?) {
        if (done) return
        done = true
        controller.dismissMoment()
        if (url != null) controller.playCyoaBranch(url, title)
        else Log.d("CYON-CYOA", "timeout with no options: continuing current episode")
    }

    LaunchedEffect(moment) {
        Log.d("CYON-CYOA", "choice sheet id=${moment.id} default=\"${moment.info}\"")
        val loaded = source.options(moment.id)
        options = loaded
        countdown = if (loaded.isEmpty()) 3 else Cyoa.CHOICE_COUNTDOWN_SECONDS
        while (countdown > 0 && !done) {
            delay(1_000)
            countdown--
        }
        // countdown ran out: the trigger's default URL, else the first option
        val match = loaded.firstOrNull { it.mp3Url == defaultUrl }
        when {
            defaultUrl != null -> finish(defaultUrl, match?.displayTitle)
            loaded.isNotEmpty() -> finish(loaded[0].mp3Url, loaded[0].displayTitle)
            else -> finish(null, null)
        }
    }

    Column(
        Modifier.fillMaxWidth().padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("What happens next?", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Text("Choose your path", color = MaterialTheme.colorScheme.onSurfaceVariant)
        val loaded = options
        when {
            loaded == null -> CircularProgressIndicator(Modifier.padding(16.dp).size(32.dp))
            loaded.isEmpty() -> Text(
                if (defaultUrl != null) "Couldn't load the choices. Continuing the story…" else "Couldn't load the choices",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            else -> loaded.forEachIndexed { index, option ->
                Button(
                    onClick = {
                        Log.d("CYON-CYOA", "chose option[$index] \"${option.label}\" -> ${option.mp3Url.substringAfterLast('/')}")
                        finish(option.mp3Url, option.displayTitle)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(),
                ) { Text(option.label, modifier = Modifier.padding(vertical = 6.dp), textAlign = TextAlign.Center) }
            }
        }
        if (!loaded.isNullOrEmpty()) Text(
            "The story picks for you in ${countdown}s",
            fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
