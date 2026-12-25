package com.codr.app.ui

import android.app.Activity
import android.content.pm.ActivityInfo
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.codr.app.run.Game

private const val DOWN = 0
private const val MOVE = 1
private const val UP = 2
private const val KEY_DOWN = 3
private const val KEY_UP = 4
private const val LETTER = 5
private const val BACKSPACE = 259
private const val ENTER = 257

/** The window of a running raylib program, over the whole app, with buttons for the keys it listens to. */
@Composable
fun GameView(game: Game) = androidx.compose.runtime.key(game) { GameScreen(game) }    // a new screen for each game

@Composable
private fun GameScreen(game: Game) {
    if (game.quiet) return Box(Modifier.size(2.dp)) { Picture(game, Modifier.fillMaxSize()) }
    BackHandler { game.owner.stop() }
    val activity = LocalContext.current as? Activity
    if (game.width > game.height && !game.checking) DisposableEffect(game) {
        val before = activity?.requestedOrientation
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose { if (before != null) activity.requestedOrientation = before }
    }
    Box(Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.Center) {
            val k = minOf(constraints.maxWidth / game.width.toFloat(), constraints.maxHeight / game.height.toFloat())
            val sized = Modifier.layout { m, _ ->
                val p = m.measure(Constraints.fixed((game.width * k).toInt(), (game.height * k).toInt()))
                layout(p.width, p.height) { p.place(0, 0) }
            }
            Box(sized) {
                Picture(game, Modifier.fillMaxSize())
                // fingers are read here and not by the view, so that they work together with the buttons
                if (!game.owner.remote) Box(Modifier.fillMaxSize().pointerInput(game) {
                    awaitPointerEventScope {
                        while (true) for (c in awaitPointerEvent().changes) {
                            val type = if (c.changedToDown()) DOWN else if (c.changedToUp()) UP else if (c.pressed && c.position != c.previousPosition) MOVE else continue
                            game.owner.event(type, (c.id.value % 10_000).toInt(), c.position.x / k, c.position.y / k)
                            c.consume()
                        }
                    }
                })
            }
        }
        Row(Modifier.align(Alignment.TopEnd).safeDrawingPadding().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (game.checking) Label("Checking your game", Modifier.padding(top = 10.dp))
            else if (game.typing) Typing(game)
            Pad("✕", "Close the game", Modifier.size(40.dp)) { if (it) game.owner.stop() }
        }
        if (!game.checking && !game.owner.remote) Buttons(game, Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(12.dp))
    }
}

/** What the program draws: straight onto a surface, or in the page that runs it. */
@Composable
private fun Picture(game: Game, modifier: Modifier) {
    val page = game.owner.page
    if (page != null) AndroidView(
        factory = { context ->
            FrameLayout(context).apply {
                (page.parent as? ViewGroup)?.removeView(page)
                addView(page, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            }
        },
        onRelease = { it.removeAllViews() },
        modifier = modifier,
    ) else AndroidView(
        factory = { context ->
            SurfaceView(context).apply {
                if (game.owner.remote) {
                    // on top, or the fingers wouldn't get through to the engine
                    setZOrderOnTop(true)
                    addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ -> if (v.width > 0) post { game.owner.show(this) } }
                } else holder.addCallback(object : SurfaceHolder.Callback {
                    override fun surfaceCreated(h: SurfaceHolder) = game.owner.surface(h.surface)
                    override fun surfaceChanged(h: SurfaceHolder, format: Int, width: Int, height: Int) {}
                    override fun surfaceDestroyed(h: SurfaceHolder) = game.owner.surface(null)
                })
            }
        },
        modifier = modifier,
    )
}

@Composable
private fun Label(text: String, modifier: Modifier = Modifier) = Text(text, color = Color.White, fontSize = 14.sp, modifier = modifier)

/** A see-through button that says when it goes down and when it comes up. */
@Composable
private fun Pad(text: String, says: String, modifier: Modifier = Modifier, press: (Boolean) -> Unit) {
    var down by remember { mutableStateOf(false) }
    Box(
        modifier
            .semantics { contentDescription = says }
            .background(Color.White.copy(alpha = if (down) 0.45f else 0.2f), RoundedCornerShape(14.dp))
            .pointerInput(says) {
                awaitEachGesture {
                    val first = awaitFirstDown()
                    first.consume()
                    down = true
                    press(true)
                    try {
                        while (true) {
                            val c = awaitPointerEvent().changes.firstOrNull { it.id == first.id } ?: break
                            c.consume()
                            if (!c.pressed) break
                        }
                    } finally {
                        down = false
                        press(false)
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) { Text(text, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold) }
}

private val arrows = mapOf(262 to "▶", 263 to "◀", 264 to "▼", 265 to "▲")
private val names = mapOf(32 to "Space", 257 to "Enter", 256 to "Esc", 259 to "⌫", 258 to "Tab", 340 to "Shift", 341 to "Ctrl", 342 to "Alt", 344 to "Shift", 345 to "Ctrl")

@Composable
private fun Buttons(game: Game, modifier: Modifier) {
    // the four that steer: the arrows if they're used, or else WASD
    val steer = listOf(listOf(265, 263, 264, 262), listOf(87, 65, 83, 68)).firstOrNull { set -> set.any { it in game.keys } }
        ?.filter { it in game.keys }.orEmpty()
    // W does the same as the up arrow in nearly every game that has both
    val spare = if (steer.any { it in arrows }) setOf(87, 65, 83, 68) else emptySet()
    val others = game.keys.filter { it !in steer && it !in spare && it != 256 }
    @Composable fun key(k: Int, m: Modifier) {
        val name = arrows[k] ?: names[k] ?: if (k in 290..301) "F${k - 289}" else k.toChar().toString()
        Pad(name, "Key $name", m) { down -> game.owner.event(if (down) KEY_DOWN else KEY_UP, k) }
    }
    Row(modifier.alpha(0.9f)) {
        if (steer.isNotEmpty()) Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val up = steer.filter { it == 265 || it == 87 }
            for (k in up) key(k, Modifier.size(58.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (k in listOf(263, 65, 264, 83, 262, 68)) if (k in steer) key(k, Modifier.size(58.dp))
            }
        }
        Box(Modifier.weight(1f))
        @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
        androidx.compose.foundation.layout.FlowRow(
            Modifier.widthIn(max = 230.dp).align(Alignment.Bottom),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for (k in others) key(k, if ((names[k]?.length ?: 1) > 2) Modifier.size(92.dp, 58.dp) else Modifier.size(58.dp))
        }
    }
}

/** Brings up the phone's keyboard, and sends what's typed on it to the game. */
@Composable
private fun Typing(game: Game) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    // one letter is always in the field, so that a backspace can be noticed
    var text by remember { mutableStateOf(TextFieldValue(" ", TextRange(1))) }
    fun tap(key: Int) { game.owner.event(KEY_DOWN, key); game.owner.event(KEY_UP, key) }
    BasicTextField(
        value = text,
        onValueChange = { new ->
            if (new.text.isEmpty()) tap(BACKSPACE)
            else for (c in new.text.removePrefix(text.text)) if (c == '\n') tap(ENTER) else game.owner.event(LETTER, c.code)
            text = TextFieldValue(" ", TextRange(1))
        },
        modifier = Modifier.size(1.dp).alpha(0f).focusRequester(focus),
    )
    Pad("Aa", "Keyboard", Modifier.size(52.dp, 40.dp)) { if (it) { focus.requestFocus(); keyboard?.show() } }
}
