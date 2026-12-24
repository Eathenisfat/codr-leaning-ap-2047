package com.codr.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.codr.app.run.OutKind
import com.codr.app.run.Step
import com.codr.app.run.StepRunner
import com.codr.app.ui.theme.CodeStyle
import com.codr.app.ui.theme.extra

/** A finished run that can be gone through in both directions. */
class Recording(val steps: List<Step>, val output: List<OutLine>, private val linesAt: List<Int>) {
    fun outputAt(i: Int): List<OutLine> = if (i >= steps.lastIndex) output else output.take(linesAt[i])
}

/** Runs everything first. Output and steps can come from different threads, but one after the other. */
suspend fun record(runner: StepRunner, code: String, input: String): Recording {
    val out = OutputBuffer()
    val steps = ArrayList<Step>()
    val at = ArrayList<Int>()
    try {
        runner.steps(code, input, { k, t -> out.add(k, t) }) { s ->
            synchronized(steps) { steps += s; at += out.lines.size }
        }
    } catch (e: kotlin.coroutines.cancellation.CancellationException) {
        throw e
    } catch (e: Throwable) {
        out.add(OutKind.ERROR, (e.message ?: e.toString()) + "\n")
    }
    out.finish()
    return synchronized(steps) { Recording(steps.toList(), out.lines.toList(), at.toList()) }
}

@Composable
fun StepScreen(state: AppState, language: String, code: String, input: String) {
    val runner = remember(language) { state.runners.forLanguage(language) as? StepRunner } ?: return
    var rec by remember { mutableStateOf<Recording?>(null) }
    LaunchedEffect(Unit) { rec = record(runner, code, input) }
    DisposableEffect(Unit) { onDispose { if (rec == null) runner.stop() } }
    StepView(rec, language, code, onBack = { state.back() })
}

@Composable
fun StepView(rec: Recording?, language: String, code: String, startAt: Int = 0, onBack: () -> Unit) {
    var at by remember(rec) { mutableIntStateOf(startAt) }
    val c = extra
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar("Step through", onBack = onBack)
        if (rec == null) {
            Text("Running it once…", color = c.muted, modifier = Modifier.padding(20.dp))
            return@Column
        }
        if (rec.steps.isEmpty()) { // it didn't even start, so there's a mistake in it
            Column(Modifier.padding(horizontal = 16.dp)) { OutputPanel(rec.output, false, Modifier.fillMaxWidth()) }
            return@Column
        }
        val step = rec.steps[at]
        val before = rec.steps.take(at).lastOrNull { it.where == step.where }?.vars?.toMap().orEmpty()
        val lines = remember(code) { code.trimEnd('\n').split('\n') }
        val list = rememberLazyListState()
        LaunchedEffect(step.line) {
            val seen = list.layoutInfo.visibleItemsInfo.map { it.index }
            val i = step.line - 1
            if (i >= 0 && (seen.size < 5 || i !in seen.drop(1).dropLast(2))) list.animateScrollToItem(maxOf(0, i - 3))
        }
        Box(Modifier.weight(1.1f).fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(10.dp)).background(c.codeBg)) {
            val sideways = rememberScrollState()
            LazyColumn(state = list, modifier = Modifier.fillMaxSize().padding(vertical = 8.dp)) {
                items(lines.size) { i ->
                    val here = i == step.line - 1
                    Row(
                        Modifier.fillMaxWidth().background(if (here) c.xp.copy(alpha = 0.28f) else c.codeBg).padding(vertical = 1.dp),
                    ) {
                        Text("${i + 1}", style = CodeStyle, color = if (here) MaterialTheme.colorScheme.primary else c.comment, textAlign = TextAlign.End, modifier = Modifier.width(34.dp).padding(end = 8.dp))
                        Text(highlight(lines[i], language, c), style = CodeStyle, softWrap = false, modifier = Modifier.weight(1f).horizontalScroll(sideways))
                    }
                }
            }
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                when {
                    step.line == 0 -> "Finished"
                    step.where.isEmpty() -> "About to do line ${step.line}"
                    else -> "About to do line ${step.line}, in ${step.where}"
                },
                style = MaterialTheme.typography.titleMedium,
            )
            if (step.vars.isEmpty()) Text("No variables yet", style = MaterialTheme.typography.bodyMedium, color = c.muted)
            for ((name, value) in step.vars) {
                val changed = at > 0 && before[name] != value
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp))
                        .background(if (changed) c.xp.copy(alpha = 0.22f) else MaterialTheme.colorScheme.background)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text(name, style = CodeStyle, fontWeight = FontWeight.Bold, modifier = Modifier.width(110.dp).padding(end = 8.dp))
                    Text(value, style = CodeStyle, modifier = Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(4.dp))
            OutputPanel(rec.outputAt(at), false, Modifier.fillMaxWidth(), placeholder = "Nothing printed yet")
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            if (rec.steps.size > 1) Slider(
                value = at.toFloat(),
                onValueChange = { at = Math.round(it) },
                valueRange = 0f..rec.steps.lastIndex.toFloat(),
            )
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                ChunkyButton("Back", onClick = { at-- }, enabled = at > 0, modifier = Modifier.weight(1f), height = 46.dp, color = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.primary)
                Text("${at + 1} of ${rec.steps.size}", style = MaterialTheme.typography.labelLarge, color = c.muted, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                ChunkyButton("Next", onClick = { at++ }, enabled = at < rec.steps.lastIndex, modifier = Modifier.weight(1f), height = 46.dp)
            }
        }
    }
}
