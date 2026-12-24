package com.codr.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.codr.app.data.ApiEntry
import com.codr.app.data.ApiMember
import com.codr.app.data.ApiPage
import com.codr.app.ui.theme.CodeStyle
import com.codr.app.ui.theme.extra

private val kinds = listOf(null to "All", "class" to "Classes", "datatype" to "Data types", "enum" to "Enums", "library" to "Libraries", "global" to "Globals")

/** Where most games start, so the page isn't empty before you search. */
private val shelves = listOf(
    "Things in the world" to listOf("Part", "Model", "MeshPart", "Terrain", "SpawnLocation", "Attachment", "WeldConstraint", "HingeConstraint"),
    "Players" to listOf("Players", "Player", "Humanoid", "Tool", "Team", "Backpack"),
    "Look and sound" to listOf("Lighting", "ParticleEmitter", "Beam", "PointLight", "Highlight", "Sound", "Camera"),
    "Screens and input" to listOf("ScreenGui", "TextButton", "UIListLayout", "ScrollingFrame", "BillboardGui", "ProximityPrompt", "UserInputService", "ContextActionService"),
    "Server and saving" to listOf("RemoteEvent", "DataStoreService", "MarketplaceService", "ReplicatedStorage", "CollectionService"),
    "Movement and time" to listOf("TweenService", "RunService", "PathfindingService", "Debris", "task"),
    "Values" to listOf("Vector3", "CFrame", "Color3", "UDim2", "Random", "string", "table", "math"),
)

@Composable
private fun kindColor(kind: String): Color = when (kind) {
    "class" -> MaterialTheme.colorScheme.primary
    "datatype" -> extra.teal
    "enum" -> extra.level
    else -> extra.xp
}

@Composable
fun ApiScreen(state: AppState) {
    var query by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf<String?>(null) }
    val hits = remember(query, kind) { state.robloxApi.search(query, kind) }
    val list = rememberLazyListState()
    var before by rememberSaveable { mutableStateOf(query + kind) }
    LaunchedEffect(query, kind) { if (before != query + kind) { before = query + kind; list.scrollToItem(0) } }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar("Roblox reference", onBack = { state.back() })
        OutlinedTextField(
            query, { query = it },
            singleLine = true,
            placeholder = { Text("Part, Touched, Humanoid.Walk…") },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Outlined.Close, contentDescription = "Clear") } },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        )
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((k, label) in kinds) FilterChip(selected = kind == k, onClick = { kind = k }, label = { Text(label) })
        }
        LazyColumn(Modifier.fillMaxSize(), state = list) {
            if (query.isBlank() && kind == null) {
                for ((title, names) in shelves) {
                    item { Label(title) }
                    items(names) { n -> state.robloxApi.find(n)?.let { ApiRow(it, null) { state.go(Screen.ApiPage(it.kind, it.name)) } } }
                }
            } else {
                if (hits.isEmpty()) item { Text("Nothing called “${query.trim()}”. Check the spelling, or try part of the name.", color = extra.muted, modifier = Modifier.padding(20.dp)) }
                items(hits) { h -> ApiRow(h.entry, h.member) { state.go(Screen.ApiPage(h.entry.kind, h.entry.name, h.member)) } }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun Label(text: String) = Text(text, style = MaterialTheme.typography.titleSmall, color = extra.muted, modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 4.dp))

@Composable
private fun ApiRow(e: ApiEntry, member: String?, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        LanguageDot(kindColor(e.kind), 9)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                buildAnnotatedString {
                    if (member != null) withStyle(SpanStyle(color = extra.muted)) { append(e.name + ".") }
                    append(member ?: e.name)
                },
                style = CodeStyle, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (member == null) Text(plain(e.summary), style = MaterialTheme.typography.bodySmall, color = extra.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (e.deprecated) Text("old", style = MaterialTheme.typography.labelSmall, color = extra.warn)
    }
}

private fun plain(s: String) = s.replace("`", "").replace("**", "")

@Composable
fun ApiPageScreen(state: AppState, kind: String, name: String, member: String?) {
    val api = state.robloxApi
    val page = remember(kind, name) { api.entry(kind, name)?.let { api.page(it) } }
    if (page == null) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) { TopBar(name, onBack = { state.back() }) }
        return
    }
    val open: (String) -> Unit = { t -> api.find(t)?.let { state.go(Screen.ApiPage(it.kind, it.name)) } }
    // what it gets from its parents, nearest first
    val parents = remember(page) {
        generateSequence(page.inherits.firstOrNull()) { p -> api.entry("class", p)?.let { api.page(it).inherits.firstOrNull() } }.take(12).toList()
    }
    var filter by rememberSaveable { mutableStateOf("") }
    var expanded by rememberSaveable { mutableStateOf(member ?: "") }
    val groups = remember(page, filter) {
        page.members.filter { filter.isBlank() || filter.trim().lowercase() in it.name.lowercase() }.groupBy { it.kind }.toList()
    }
    val list = rememberLazyListState()
    LaunchedEffect(page) {
        if (member != null && list.firstVisibleItemIndex == 0) {
            // the header is one item, each group a title and its members
            var at = 1
            for ((_, ms) in groups) {
                val i = ms.indexOfFirst { it.name == member }
                if (i >= 0) { list.scrollToItem(at + 1 + i); break }
                at += ms.size + 1
            }
        }
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar(name, onBack = { state.back() })
        LazyColumn(Modifier.fillMaxSize(), state = list) {
            item { Header(state, page, parents, open, filter) { filter = it } }
            for ((k, ms) in groups) {
                item { Label(groupTitle(k)) }
                items(ms) { m ->
                    MemberRow(page.entry, m, expanded == m.name, open) { expanded = if (expanded == m.name) "" else m.name }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), modifier = Modifier.padding(horizontal = 20.dp))
                }
            }
            item {
                Text(
                    "From Roblox's Creator Docs, CC BY 4.0.", style = MaterialTheme.typography.labelSmall, color = extra.muted,
                    modifier = Modifier.padding(20.dp),
                )
            }
        }
    }
}

private fun groupTitle(kind: String) = when (kind) {
    "property" -> "Properties"
    "constructor" -> "Make one"
    "function" -> "Functions"
    "method" -> "Methods"
    "event" -> "Events"
    "callback" -> "Callbacks you set"
    "constant" -> "Constants"
    "math" -> "Maths"
    else -> "Items"
}

@Composable
private fun Header(state: AppState, page: ApiPage, parents: List<String>, open: (String) -> Unit, filter: String, onFilter: (String) -> Unit) {
    val e = page.entry
    var more by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val about = buildList {
            add(when (e.kind) { "datatype" -> "Data type"; "global" -> "Globals"; else -> e.kind.replaceFirstChar { it.uppercase() } })
            if (e.service) add("game:GetService(\"${e.name}\")") else if (e.creatable) add("Instance.new(\"${e.name}\")")
        }
        Text(about.joinToString("  ·  "), style = CodeStyle, color = kindColor(e.kind))
        if (parents.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                Text("is also a ", style = MaterialTheme.typography.bodyMedium, color = extra.muted)
                for ((i, p) in parents.withIndex()) {
                    if (i > 0) Text(" › ", color = extra.muted)
                    Text(p, style = CodeStyle, color = MaterialTheme.colorScheme.primary, modifier = Modifier.clickable { open(p) }.padding(vertical = 4.dp))
                }
            }
        }
        page.deprecated?.let { Text(rich("Old: $it"), color = extra.warn, style = MaterialTheme.typography.bodyMedium) }
        if (!e.works) {
            Text(
                "You can create and set this in Codr, and it's saved in your place file, but only Roblox itself makes it do anything.",
                style = MaterialTheme.typography.bodyMedium, color = extra.warn,
            )
        }
        val body = page.body.ifEmpty { listOf(com.codr.app.data.Block.Paragraph(e.summary)) }
        val shown = if (more) body else body.take(2)
        for (b in shown) BlockView(b, "luau", onTryCode = { state.go(Screen.Workspace(code = it)) })
        if (body.size > 2) Text(if (more) "Show less" else "Read more", color = MaterialTheme.colorScheme.primary, modifier = Modifier.clickable { more = !more }.padding(vertical = 4.dp))
        page.example?.let { code ->
            Text("Try it", style = MaterialTheme.typography.titleMedium)
            CodeBlock(code, "luau")
            ChunkyButton(if (page.examplePlays) "Play it" else "Run it", onClick = {
                state.go(Screen.Workspace(code = code, start = if (page.examplePlays) "play" else "run", title = "${e.name} example"))
            }, modifier = Modifier.fillMaxWidth())
        }
        if (page.members.size > 8) {
            OutlinedTextField(filter, onFilter, singleLine = true, placeholder = { Text("Find in ${e.name}") }, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun MemberRow(e: ApiEntry, m: ApiMember, expanded: Boolean, open: (String) -> Unit, onClick: () -> Unit) {
    val c = extra
    val primary = MaterialTheme.colorScheme.primary
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            buildAnnotatedString {
                if (expanded) withStyle(SpanStyle(color = c.muted)) {
                    when (m.kind) {
                        "method" -> append(e.name + ":")
                        "constructor", "function", "constant" -> append(e.name + ".")
                        "item" -> append("Enum.${e.name}.")
                    }
                }
                append(m.name)
                if (m.kind in listOf("method", "constructor", "function", "callback", "event")) {
                    withStyle(SpanStyle(color = c.muted)) { append(m.params.joinToString(", ", "(", ")") { it.name + if (it.default.isNotEmpty() && it.default != "nil") " = ${it.default}" else "" }) }
                }
                val type = m.type.ifEmpty { if (m.kind == "event") "" else m.returns.joinToString(", ") { it.first } }
                if (type.isNotEmpty() && type != "()") withStyle(SpanStyle(color = primary)) { append("  $type") }
                m.value?.takeIf { m.kind == "item" }?.let { withStyle(SpanStyle(color = c.muted)) { append("  = $it") } }
            },
            style = CodeStyle,
        )
        if (!expanded) {
            Text(rich(m.summary), style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            return@Column
        }
        m.deprecated?.let { Text(rich("Old: $it"), color = c.warn, style = MaterialTheme.typography.bodyMedium) }
        if (m.readOnly) Text("Read only: scripts can look but not change it.", style = MaterialTheme.typography.bodySmall, color = c.muted)
        if (m.body.isEmpty()) Text(rich(m.summary)) else for (b in m.body) BlockView(b, "luau")
        for (p in m.params) {
            Text(
                buildAnnotatedString {
                    withStyle(CodeStyle.toSpanStyle()) { append(p.name); withStyle(SpanStyle(color = primary)) { append("  ${p.type}") } }
                    if (p.summary.isNotEmpty()) { append("\n"); append(rich(p.summary)) }
                },
                style = MaterialTheme.typography.bodyMedium, modifier = Modifier.clickable { open(p.type) }.padding(start = 10.dp),
            )
        }
        for ((t, s) in m.returns) if (t.isNotEmpty() && t != "()") {
            Text(
                buildAnnotatedString {
                    append("Gives back ")
                    withStyle(CodeStyle.toSpanStyle().copy(color = primary)) { append(t) }
                    if (s.isNotEmpty()) { append("\n"); append(rich(s)) }
                },
                style = MaterialTheme.typography.bodyMedium, modifier = Modifier.clickable { open(t) }.padding(start = 10.dp),
            )
        }
        if (m.type.isNotEmpty()) Text("About ${m.type}", color = primary, style = MaterialTheme.typography.labelLarge, modifier = Modifier.clickable { open(m.type) }.padding(vertical = 4.dp))
    }
}
