package com.codr.app.workspace

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.codr.app.ui.ChunkyButton
import com.codr.app.ui.theme.CodeStyle
import com.codr.app.ui.theme.extra
import kotlinx.coroutines.delay

/** The other players in the game, all played by Codr, and what they can send to the server. */
class Others(
    val names: List<String> = emptyList(),
    val remotes: List<String> = emptyList(),
    /** Who, which remote, and what with it. */
    val got: List<Triple<String, String, String>> = emptyList(),
) {
    companion object {
        fun parse(data: String): Others {
            val rows = data.lines().map { it.split('\t') }
            return Others(
                rows.filter { it[0] == "p" && it.size == 2 }.map { it[1] },
                rows.filter { it[0] == "r" && it.size == 3 }.map { it[1] },
                rows.filter { it[0] == "m" && it.size == 4 }.map { Triple(it[1], it[2], it[3]) },
            )
        }
    }
}

private val NAMES = listOf("Zoe", "Max", "Ravi", "Kim", "Lena", "Omar", "Ines")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayersSheet(ui: GameUiState, send: (String) -> Unit, onDismiss: () -> Unit) {
    LaunchedEffect(Unit) {
        while (true) {
            send("bot list\t")
            delay(700)
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss) { PlayersPanel(ui.others, send) }
}

@Composable
fun PlayersPanel(others: Others, send: (String) -> Unit) {
    var picked by remember { mutableStateOf<String?>(null) }
    val who = picked?.takeIf { it in others.names } ?: others.names.firstOrNull()
    var remote by remember { mutableStateOf<String?>(null) }
    val target = remote?.takeIf { it in others.remotes } ?: others.remotes.firstOrNull()
    var args by remember { mutableStateOf("") }
    var line by remember { mutableStateOf("") }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Other players", style = MaterialTheme.typography.titleLarge)
        Text("Try out your game with somebody else in it. Codr plays them.", style = MaterialTheme.typography.bodyMedium, color = extra.muted)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (n in others.names) FilterChip(selected = n == who, onClick = { picked = n }, label = { Text(n) })
            val next = NAMES.firstOrNull { it !in others.names }
            if (next != null) OutlinedButton(onClick = { send("bot join\t$next"); picked = next }) { Text("$next joins") }
        }
        if (who != null) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((label, what) in listOf("Come here" to "near", "Walk off" to "away", "Die" to "die", "Leave" to "leave"))
                    OutlinedButton(onClick = { send("bot $what\t$who") }) { Text(label) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                OutlinedTextField(line, { line = it }, singleLine = true, label = { Text("$who says") }, modifier = Modifier.weight(1f))
                OutlinedButton(enabled = line.isNotBlank(), onClick = { send("bot chat\t$who\t${line.trim()}"); line = "" }) { Text("Say") }
            }
            Spacer(Modifier.height(4.dp))
            Text("Cheat", style = MaterialTheme.typography.titleMedium)
            if (target == null) {
                Text("This game has no RemoteEvent or RemoteFunction yet, so there's nothing for a cheater to send.", style = MaterialTheme.typography.bodyMedium, color = extra.muted)
            } else {
                Text("A cheater can send any remote, with anything in it. See if your server falls for it.", style = MaterialTheme.typography.bodyMedium, color = extra.muted)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (r in others.remotes) FilterChip(selected = r == target, onClick = { remote = r }, label = { Text(r.substringAfterLast('.')) })
                }
                OutlinedTextField(
                    args, { args = it }, singleLine = true, textStyle = CodeStyle, modifier = Modifier.fillMaxWidth(),
                    label = { Text("What to send, like \"Sword\", -100") },
                )
                ChunkyButton("Send as $who", onClick = { send("bot fire\t$who\t$target\t$args") }, modifier = Modifier.fillMaxWidth())
            }
            val mine = others.got.filter { it.first == who }
            if (mine.isNotEmpty()) {
                Text("What the server sent $who", style = MaterialTheme.typography.titleMedium)
                for ((_, r, what) in mine) Text("$r($what)", style = CodeStyle)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
