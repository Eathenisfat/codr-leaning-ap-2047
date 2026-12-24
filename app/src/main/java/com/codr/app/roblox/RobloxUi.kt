package com.codr.app.roblox

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.codr.app.ui.AppState
import com.codr.app.ui.BlockView
import com.codr.app.data.Block
import com.codr.app.ui.theme.extra

private const val INTRO =
    "Codr can't create a new Roblox game for you, and it never asks for your Roblox password. It publishes into a game you already own:"

private val stepsList = Block.Bullets(
    ordered = true,
    items = listOf(
        "On **create.roblox.com**, make a new experience (any template), or pick one you own.",
        "Open the experience. Copy its **Universe ID** (the experience ID) and the **Place ID** of its start place. Both are in the experience's menu as \"Copy ID\" options.",
        "Go to **Open Cloud → API Keys → Create API Key**. Under Access Permissions add **universe-places**, choose your experience, and tick **write**.",
        "Under Security, add **0.0.0.0/0** to Accepted IP Addresses (your phone's address changes, so a fixed IP won't work).",
        "Create the key, copy it, and paste it below with the two IDs.",
    ),
)

@Composable
fun RobloxSettingsSection(state: AppState) {
    val context = LocalContext.current
    val settings = remember { RobloxSettings(context) }
    var target by remember { mutableStateOf(settings.load()) }
    var saved by remember { mutableStateOf(false) }
    var showKey by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Publish to Roblox", style = MaterialTheme.typography.titleLarge)
        Text(INTRO, style = MaterialTheme.typography.bodyMedium)
        BlockView(stepsList, "luau")
        Text(
            "Publishing replaces everything in that place with your Codr build. Use a game made for testing, not one with work you want to keep.",
            style = MaterialTheme.typography.bodyMedium,
            color = extra.warn,
        )
        OutlinedTextField(
            value = target.apiKey,
            onValueChange = { target = target.copy(apiKey = it); saved = false },
            label = { Text("Open Cloud API key") },
            singleLine = true,
            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = target.universeId,
                onValueChange = { target = target.copy(universeId = it.filter(Char::isDigit)); saved = false },
                label = { Text("Universe ID") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = target.placeId,
                onValueChange = { target = target.copy(placeId = it.filter(Char::isDigit)); saved = false },
                label = { Text("Place ID") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { settings.save(target); saved = true }) { Text(if (saved) "Saved" else "Save") }
            TextButton(onClick = { showKey = !showKey }) { Text(if (showKey) "Hide key" else "Show key") }
            TextButton(onClick = {
                target = RobloxTarget("", "", "")
                settings.save(target)
                saved = true
            }) { Text("Forget key") }
        }
        Text(
            "To see and hear Roblox pictures, meshes and sounds in the 3D workspace, also give the key **legacy-asset** access with **manage**. Without it Codr shows stand-ins.".replace("**", ""),
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            "The key is stored encrypted on this phone. It's only sent to apis.roblox.com: when you press Publish, and when a game uses a Roblox asset.",
            style = MaterialTheme.typography.bodySmall,
            color = extra.muted,
        )
    }
}
