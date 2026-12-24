package com.codr.app.workspace

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codr.app.project.Node
import com.codr.app.project.Project
import com.codr.app.project.PropValue
import com.codr.app.ui.theme.Mono
import com.codr.app.ui.theme.extra

/** A small coloured tag per class, like the icons in Roblox Studio's Explorer. */
private fun classColor(cls: String): Color = when {
    cls == "Script" -> Color(0xFF4C9BE8)
    cls == "LocalScript" -> Color(0xFF52B788)
    cls == "ModuleScript" -> Color(0xFFB07CD8)
    cls in setOf("Part", "SpawnLocation", "MeshPart", "WedgePart", "TrussPart", "UnionOperation", "Seat") -> Color(0xFFE0883A)
    cls in setOf("Model", "Folder") -> Color(0xFFD9B44A)
    cls.startsWith("Text") || cls in setOf("Frame", "ScreenGui", "ImageLabel", "ImageButton") -> Color(0xFF3FB7B0)
    cls.endsWith("Value") -> Color(0xFF8E8E8E)
    cls.startsWith("Remote") || cls.startsWith("Bindable") -> Color(0xFFE25C8B)
    else -> Color(0xFF9A948A)
}

private fun short(cls: String) = when (cls) {
    "Script" -> "S"
    "LocalScript" -> "L"
    "ModuleScript" -> "M"
    "ServerScriptService" -> "SS"
    "ReplicatedStorage" -> "RS"
    "StarterGui" -> "SG"
    "StarterPlayer" -> "SP"
    else -> cls.filter { it.isUpperCase() }.take(2).ifEmpty { cls.take(2) }
}

/** What can be added under each kind of instance (a short, useful list, not all of Roblox). */
val addableClasses = listOf(
    "Script", "LocalScript", "ModuleScript", "Part", "SpawnLocation", "Model", "Folder",
    "IntValue", "NumberValue", "StringValue", "BoolValue", "RemoteEvent", "RemoteFunction", "BindableEvent",
    "ClickDetector", "ProximityPrompt", "ScreenGui", "Frame", "TextLabel", "TextButton", "UIListLayout", "UICorner",
)

/** Sensible starting properties, so a new Part isn't invisible or falling through the floor. */
fun newNode(cls: String): Node = Node(cls).apply {
    when (cls) {
        "Script" -> source = "print(\"Hello from \" .. script.Name)\n"
        "LocalScript" -> source = "local player = game:GetService(\"Players\").LocalPlayer\nprint(\"Hi\", player.Name)\n"
        "ModuleScript" -> source = "local module = {}\n\nfunction module.hello()\n    return \"hello\"\nend\n\nreturn module\n"
        "Part", "SpawnLocation" -> {
            props["Size"] = PropValue.Vec3(4.0, 1.0, 4.0)
            props["CFrame"] = PropValue.CFrame(0.0, 5.0, 0.0, doubleArrayOf(1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0))
            props["Anchored"] = PropValue.Bool(true)
            props["Color"] = PropValue.Color(0.64, 0.64, 0.65)
        }
        "IntValue", "NumberValue" -> props["Value"] = PropValue.Num(0.0)
        "StringValue" -> props["Value"] = PropValue.Str("")
        "BoolValue" -> props["Value"] = PropValue.Bool(false)
        "Frame" -> {
            props["Size"] = PropValue.UDim2(0.0, 200.0, 0.0, 100.0)
            props["Position"] = PropValue.UDim2(0.5, -100.0, 0.5, -50.0)
        }
        "TextLabel", "TextButton" -> {
            props["Size"] = PropValue.UDim2(0.0, 200.0, 0.0, 50.0)
            props["Position"] = PropValue.UDim2(0.5, -100.0, 0.0, 20.0)
            props["Text"] = PropValue.Str(if (cls == "TextButton") "Button" else "Label")
            props["TextSize"] = PropValue.Num(20.0)
        }
        "ProximityPrompt" -> {
            props["ActionText"] = PropValue.Str("Interact")
            props["ObjectText"] = PropValue.Str("")
        }
    }
}

@Composable
fun ExplorerTree(
    project: Project,
    version: Int,
    selected: Int?,
    onSelect: (Node) -> Unit,
    onChanged: () -> Unit,
) {
    @Suppress("UNUSED_VARIABLE") val v = version // recompose when the tree changes
    val expanded = remember { mutableStateMapOf<Int, Boolean>() }
    val bring = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    // tapping a part in the 3D view picks it here, wherever it is
    androidx.compose.runtime.LaunchedEffect(selected) {
        var n = selected?.let { project.findById(it) } ?: return@LaunchedEffect
        while (true) { n = project.parentOf(n) ?: break; expanded[n.id] = true }
        kotlinx.coroutines.delay(50)
        bring.bringIntoView()
    }
    var renaming by remember { mutableStateOf<Node?>(null) }
    var adding by remember { mutableStateOf<Node?>(null) }
    var editing by remember { mutableStateOf<Node?>(null) }

    Column(Modifier.fillMaxWidth()) {
        @Composable
        fun row(n: Node, depth: Int, parent: Node?) {
            // services start open, everything else closed
            val open = expanded[n.id] ?: (depth == 0 && n.className in setOf("Workspace", "ServerScriptService", "StarterGui"))
            Row(
                (if (n.id == selected) Modifier.bringIntoViewRequester(bring) else Modifier)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (n.id == selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                    .clickable { onSelect(n) }
                    .padding(start = (depth * 14).dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(22.dp).clickable(enabled = n.children.isNotEmpty()) { expanded[n.id] = !open }, contentAlignment = Alignment.Center) {
                    if (n.children.isNotEmpty()) {
                        Icon(
                            if (open) Icons.Outlined.KeyboardArrowDown else Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                            contentDescription = if (open) "Collapse" else "Expand",
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Box(
                    Modifier.size(width = 24.dp, height = 18.dp).clip(RoundedCornerShape(4.dp)).background(classColor(n.className)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(short(n.className), color = Color.White, fontSize = 9.sp, fontFamily = Mono, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(n.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                    if (n.name != n.className) Text(n.className, style = MaterialTheme.typography.labelSmall, color = extra.muted)
                }
                var menu by remember(n.id) { mutableStateOf(false) }
                Box {
                    IconButton(onClick = { menu = true }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Outlined.MoreVert, contentDescription = "Options for ${n.name}", modifier = Modifier.size(18.dp))
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Add inside…") }, onClick = { menu = false; adding = n })
                        if (parent != null) {
                            DropdownMenuItem(text = { Text("Properties") }, onClick = { menu = false; editing = n })
                            DropdownMenuItem(text = { Text("Rename") }, onClick = { menu = false; renaming = n })
                            DropdownMenuItem(text = { Text("Duplicate") }, onClick = {
                                menu = false
                                val copy = n.deepCopy().also { c -> c.walk { it.id = 0 } }
                                parent.children.add(parent.children.indexOf(n) + 1, copy)
                                project.renumber()
                                onChanged()
                            })
                            DropdownMenuItem(text = { Text("Delete", color = extra.error) }, onClick = {
                                menu = false
                                parent.children.remove(n)
                                onChanged()
                            })
                        }
                    }
                }
            }
            if (open) for (c in n.children) row(c, depth + 1, n)
        }
        for (r in project.roots) row(r, 0, null)
    }

    renaming?.let { n ->
        var text by remember(n.id) { mutableStateOf(n.name) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Rename ${n.className}") },
            text = { OutlinedTextField(text, { text = it }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    if (text.isNotBlank()) { n.name = text.trim(); onChanged() }
                    renaming = null
                }) { Text("Rename") }
            },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancel") } },
        )
    }

    adding?.let { parent ->
        AlertDialog(
            onDismissRequest = { adding = null },
            title = { Text("Add inside ${parent.name}") },
            text = {
                Column(Modifier.height(380.dp).verticalScroll(rememberScrollState())) {
                    for (cls in addableClasses) {
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).clickable {
                                val node = newNode(cls)
                                parent.children.add(node)
                                project.renumber()
                                expanded[parent.id] = true
                                adding = null
                                onChanged()
                                onSelect(node)
                            }.padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(width = 24.dp, height = 18.dp).clip(RoundedCornerShape(4.dp)).background(classColor(cls)), contentAlignment = Alignment.Center) {
                                Text(short(cls), color = Color.White, fontSize = 9.sp, fontFamily = Mono, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.width(10.dp))
                            Text(cls)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { adding = null }) { Text("Cancel") } },
        )
    }

    editing?.let { n ->
        PropertiesDialog(n, onDone = { editing = null; onChanged() })
    }
}

/** Edits the properties a node already has, plus Position for parts. */
@Composable
private fun PropertiesDialog(n: Node, onDone: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("${n.name} · ${n.className}") },
        text = {
            Column(Modifier.height(420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (n.props.isEmpty()) Text("No properties to edit here.", color = extra.muted)
                for (key in n.props.keys.filter { n.props[it] !is PropValue.Bin }) {
                    PropEditor(key, n.props[key]!!) { n.props[key] = it }
                    HorizontalDivider()
                }
            }
        },
        confirmButton = { TextButton(onClick = onDone) { Text("Done") } },
    )
}

@Composable
private fun NumField(label: String, value: Double, onChange: (Double) -> Unit, modifier: Modifier = Modifier) {
    var text by remember(label) { mutableStateOf(if (value == Math.rint(value)) value.toLong().toString() else value.toString()) }
    OutlinedTextField(
        value = text,
        onValueChange = { t -> text = t; t.toDoubleOrNull()?.let(onChange) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier,
    )
}

@Composable
private fun PropEditor(key: String, value: PropValue, onChange: (PropValue) -> Unit) {
    Column {
        Text(if (key == "CFrame") "Position" else key, style = MaterialTheme.typography.labelLarge)
        when (value) {
            is PropValue.Bool -> {
                var on by remember(key) { mutableStateOf(value.v) }
                Switch(checked = on, onCheckedChange = { on = it; onChange(PropValue.Bool(it)) })
            }
            is PropValue.Num -> NumField(key, value.v, { onChange(PropValue.Num(it)) }, Modifier.fillMaxWidth())
            is PropValue.Str -> {
                var t by remember(key) { mutableStateOf(value.v) }
                OutlinedTextField(t, { t = it; onChange(PropValue.Str(it)) }, modifier = Modifier.fillMaxWidth())
            }
            is PropValue.Vec3 -> {
                var cur by remember(key) { mutableStateOf(value) }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    NumField("X", cur.x, { cur = cur.copy(x = it); onChange(cur) }, Modifier.weight(1f))
                    NumField("Y", cur.y, { cur = cur.copy(y = it); onChange(cur) }, Modifier.weight(1f))
                    NumField("Z", cur.z, { cur = cur.copy(z = it); onChange(cur) }, Modifier.weight(1f))
                }
            }
            is PropValue.CFrame -> {
                var cur by remember(key) { mutableStateOf(value) }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    NumField("X", cur.x, { cur = PropValue.CFrame(it, cur.y, cur.z, cur.r); onChange(cur) }, Modifier.weight(1f))
                    NumField("Y", cur.y, { cur = PropValue.CFrame(cur.x, it, cur.z, cur.r); onChange(cur) }, Modifier.weight(1f))
                    NumField("Z", cur.z, { cur = PropValue.CFrame(cur.x, cur.y, it, cur.r); onChange(cur) }, Modifier.weight(1f))
                }
            }
            is PropValue.Color -> {
                fun hex(c: PropValue.Color) = "%02X%02X%02X".format((c.r * 255).toInt(), (c.g * 255).toInt(), (c.b * 255).toInt())
                var t by remember(key) { mutableStateOf(hex(value)) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(28.dp).clip(RoundedCornerShape(6.dp)).background(Color(value.r.toFloat(), value.g.toFloat(), value.b.toFloat())))
                    Spacer(Modifier.width(8.dp))
                    OutlinedTextField(t, { s ->
                        t = s
                        val clean = s.removePrefix("#")
                        if (clean.length == 6) clean.toIntOrNull(16)?.let { rgb ->
                            onChange(PropValue.Color(((rgb shr 16) and 255) / 255.0, ((rgb shr 8) and 255) / 255.0, (rgb and 255) / 255.0))
                        }
                    }, label = { Text("Hex colour") }, singleLine = true)
                }
            }
            is PropValue.UDim2 -> {
                var cur by remember(key) { mutableStateOf(value) }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    NumField("X scale", cur.xs, { cur = cur.copy(xs = it); onChange(cur) }, Modifier.weight(1f))
                    NumField("X px", cur.xo, { cur = cur.copy(xo = it); onChange(cur) }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    NumField("Y scale", cur.ys, { cur = cur.copy(ys = it); onChange(cur) }, Modifier.weight(1f))
                    NumField("Y px", cur.yo, { cur = cur.copy(yo = it); onChange(cur) }, Modifier.weight(1f))
                }
            }
            is PropValue.Attributes -> {
                var cur by remember(key) { mutableStateOf(value) }
                for ((name, v) in value.v) PropEditor(name, v) { cur = PropValue.Attributes(cur.v + (name to it)); onChange(cur) }
            }
            else -> Text(value.toString().take(60), color = extra.muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}
