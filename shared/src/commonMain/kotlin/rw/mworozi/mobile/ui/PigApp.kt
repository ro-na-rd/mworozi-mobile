package rw.mworozi.mobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.ktor.client.plugins.ResponseException
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.launch
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import rw.mworozi.mobile.data.KeyValueStore
import rw.mworozi.mobile.data.cached
import rw.mworozi.mobile.i18n.Lang
import rw.mworozi.mobile.i18n.Text
import rw.mworozi.mobile.i18n.t
import rw.mworozi.mobile.net.FarmDto
import rw.mworozi.mobile.net.MworoziHttpApi
import rw.mworozi.mobile.net.PigDto
import rw.mworozi.mobile.net.PigFarmDto

// The prototype's pig app colours (P1–P9): navy, big touch targets, soft tones for statuses.
private val PigNavy = Color(0xFF004085)
private val PigInk = Color(0xFF18181B)
private val PigMuted = Color(0xFF52525B)
private val PigLine = Color(0xFFE4E4E7)
private val PigBg = Color(0xFFF4F4F5)

private enum class PigScreen { HOME, PIGS, RECORD, REPORTS, ALERTS, PROGRAMMES, MORE }
private enum class PigTab { HERD, BREED, SALES }
private enum class PigTone { OK, INFO, WARN, BAD, MUTE }

/** A record waiting to be sent: where it goes and what it says. Kept on the phone until it reaches the server. */
@kotlinx.serialization.Serializable
private data class PendingPig(val path: String, val body: JsonObject, val label: String)

/**
 * The pig farmer's app, as the prototype's Pig app (P1 Home, P2 My pigs, P3 Breeding, P4 Add record, P5 Sales and
 * movements, P6 Reports, P7 Health alerts, P8 Government support, P9 More), on the farm's real records
 * (GET me/farms/{id}/piggery). Records are sent to the server, or kept on the phone and sent when there is signal.
 * Shared by Android and iOS.
 */
@Composable
fun PigAppScreen(
    api: MworoziHttpApi,
    store: KeyValueStore,
    json: Json,
    farm: FarmDto,
    firstName: String,
    onBack: (() -> Unit)?,
    onSessionEnded: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val pendingKey = "pig.pending.${farm.id}"
    val pendingSerializer = ListSerializer(PendingPig.serializer())
    fun readPending(): List<PendingPig> =
        store.getString(pendingKey)?.let { runCatching { json.decodeFromString(pendingSerializer, it) }.getOrNull() }.orEmpty()

    var data by remember(farm.id) { mutableStateOf<PigFarmDto?>(null) }
    var loading by remember(farm.id) { mutableStateOf(true) }
    var fromCache by remember(farm.id) { mutableStateOf(false) }
    var message by remember(farm.id) { mutableStateOf<String?>(null) }
    var pending by remember(farm.id) { mutableStateOf(readPending()) }
    var refresh by remember { mutableStateOf(0) }
    var screen by remember { mutableStateOf(PigScreen.HOME) }
    var tab by remember { mutableStateOf(PigTab.HERD) }
    var group by remember { mutableStateOf<String?>(null) }
    var recordKind by remember { mutableStateOf<String?>(null) }
    var toast by remember { mutableStateOf<String?>(null) }
    var dismissed by remember { mutableStateOf(setOf<String>()) }

    fun savePending(list: List<PendingPig>) {
        pending = list
        if (list.isEmpty()) store.remove(pendingKey) else store.putString(pendingKey, json.encodeToString(pendingSerializer, list))
    }

    /** Sends what is waiting, oldest first; stops at the first that cannot be sent for lack of signal. */
    suspend fun flush() {
        var left = readPending()
        while (left.isNotEmpty()) {
            val next = left.first()
            try {
                data = api.pigPost(farm.id, next.path, next.body)
                left = left.drop(1)
                savePending(left)
            } catch (e: IOException) {
                return
            } catch (e: ResponseException) {
                // Refused by the server (a rule): dropped, and said, so it does not block the others.
                message = t("Not saved by the server") + ": ${next.label}"
                left = left.drop(1)
                savePending(left)
            }
        }
    }

    LaunchedEffect(farm.id, refresh) {
        loading = true
        try {
            flush()
            val r = cached("farmer.board.piggery.${farm.id}", PigFarmDto.serializer(), store, json) { api.piggery(farm.id) }
            data = r.value
            fromCache = r.fromCache
            message = r.warning
        } catch (e: ResponseException) {
            message = when (e.response.status.value) {
                401 -> { onSessionEnded(); null }
                403 -> t("This farm is waiting for approval. Its records open once it is approved.")
                else -> t("The server is not available. Try again later.")
            }
        } catch (e: IOException) {
            message = t("No connection, and nothing is saved on this phone yet. Connect once to load it.")
        } catch (e: SerializationException) {
            message = t("The server sent an answer the app does not understand.")
        }
        loading = false
    }
    LaunchedEffect(toast) {
        if (toast != null) {
            kotlinx.coroutines.delay(3000)
            toast = null
        }
    }

    /** Saves one record: sent now, or kept on the phone and sent when there is signal. */
    fun save(path: String, body: JsonObject, label: String) {
        scope.launch {
            try {
                data = api.pigPost(farm.id, path, body)
                toast = "✓ " + t("Saved") + ": $label"
                recordKind = null
            } catch (e: IOException) {
                savePending(readPending() + PendingPig(path, body, label))
                toast = "✓ " + t("Saved on this phone. Sends when you have signal.")
                recordKind = null
            } catch (e: ResponseException) {
                val reason = runCatching { e.response.bodyAsText() }.getOrNull()
                    ?.let { Regex("\"message\"\\s*:\\s*\\[?\"([^\"]+)\"").find(it)?.groupValues?.get(1) }
                toast = "! " + (reason ?: t("The server did not accept this record. Check the details."))
            }
        }
    }

    val d = data
    val notices = d?.let { pigNotices(it) } ?: PigNotices(emptyList(), emptyList())
    val alerts = notices.alerts.filter { it.id !in dismissed }

    Column(Modifier.fillMaxSize().background(Color.White)) {
        // Header: the screen, the farm, the language and the alerts bell.
        Column(Modifier.fillMaxWidth().background(PigNavy)) {
            Row(Modifier.fillMaxWidth().height(4.dp)) {
                Box(Modifier.weight(2f).fillMaxHeight().background(Color(0xFF02A1E3)))
                Box(Modifier.weight(1f).fillMaxHeight().background(Color(0xFFFAD201)))
                Box(Modifier.weight(1f).fillMaxHeight().background(Color(0xFF20603D)))
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (onBack != null && screen == PigScreen.HOME) {
                    Text("‹", fontSize = 30.sp, color = Color.White, modifier = Modifier.clickable(onClick = onBack).padding(end = 10.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        when (screen) {
                            PigScreen.HOME -> if (firstName.isNotBlank()) "${t("Hello")}, $firstName" else t("Hello")
                            PigScreen.PIGS -> t("My pigs")
                            PigScreen.RECORD -> recordKind?.let { recordTitle(it) } ?: t("Add record")
                            PigScreen.REPORTS -> t("Reports")
                            PigScreen.ALERTS -> t("Alerts")
                            PigScreen.PROGRAMMES -> t("Government support")
                            PigScreen.MORE -> t("More")
                        },
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                    )
                    Text(farm.name, fontSize = 13.sp, color = Color(0xFFC9D6E6))
                }
                Box(
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .border(BorderStroke(1.dp, Color(0xFF8FA9C7)), RoundedCornerShape(8.dp))
                        .clickable { Lang.select(if (Lang.code == "rw") "en" else "rw") }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) { androidx.compose.material3.Text(if (Lang.code == "rw") "RW" else "EN", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White) }
                Spacer(Modifier.width(8.dp))
                Box(Modifier.clip(CircleShape).clickable { screen = PigScreen.ALERTS }.padding(6.dp)) {
                    PigIcon("bell", Color.White, Modifier.size(26.dp))
                    if (alerts.isNotEmpty()) {
                        Box(
                            Modifier.align(Alignment.TopEnd).size(18.dp).background(Color(0xFFFAD201), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) { androidx.compose.material3.Text("${alerts.size}", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = PigInk) }
                    }
                }
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth().background(PigBg)) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                message?.let { item { DashNote(it) } }
                if (d == null) {
                    item {
                        if (loading) {
                            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = PigNavy) }
                        }
                    }
                } else {
                    when (screen) {
                        PigScreen.HOME -> homeScreen(d, farm, notices, onRecord = { screen = PigScreen.RECORD; recordKind = null }, onTask = { kind ->
                            screen = PigScreen.RECORD
                            recordKind = kind
                        })
                        PigScreen.PIGS -> pigsScreen(d, tab, { tab = it }, group, { group = it }, onRecord = { screen = PigScreen.RECORD; recordKind = null })
                        PigScreen.RECORD -> recordScreen(d, recordKind, { recordKind = it }, ::save)
                        PigScreen.REPORTS -> reportsScreen(d)
                        PigScreen.ALERTS -> alertsScreen(alerts, onDismiss = { dismissed = dismissed + it }, onAct = { kind ->
                            screen = PigScreen.RECORD
                            recordKind = kind
                        })
                        PigScreen.PROGRAMMES -> programmesScreen()
                        PigScreen.MORE -> moreScreen(
                            farm = farm,
                            alerts = alerts.size,
                            pending = pending.size,
                            fromCache = fromCache,
                            loading = loading,
                            go = { s, t2 ->
                                screen = s
                                t2?.let { tab = it }
                            },
                            onSync = { refresh++ },
                        )
                    }
                }
            }
            toast?.let { msg ->
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(16.dp)
                        .background(if (msg.startsWith("!")) Color(0xFFB42323) else PigInk, RoundedCornerShape(10.dp))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) { Text(msg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White) }
            }
        }

        // Bottom navigation: Home, My Pigs, Record, Reports, More.
        Box(Modifier.fillMaxWidth().height(1.dp).background(PigLine))
        Row(Modifier.fillMaxWidth().background(Color.White).padding(vertical = 6.dp)) {
            val current = if (screen == PigScreen.ALERTS || screen == PigScreen.PROGRAMMES) PigScreen.MORE else screen
            listOf(
                Triple(PigScreen.HOME, "home", t("Home")),
                Triple(PigScreen.PIGS, "barn", t("My Pigs")),
                Triple(PigScreen.RECORD, "plus", t("Record")),
                Triple(PigScreen.REPORTS, "chart", t("Reports")),
                Triple(PigScreen.MORE, "menu", t("More")),
            ).forEach { (s, icon, label) ->
                val on = s == current
                Column(
                    Modifier.weight(1f).clickable {
                        screen = s
                        if (s == PigScreen.PIGS) tab = PigTab.HERD
                        if (s == PigScreen.RECORD) recordKind = null
                    },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.clip(RoundedCornerShape(16.dp)).background(if (on) Color(0xFFE5ECF4) else Color.Transparent).padding(horizontal = 16.dp, vertical = 3.dp),
                    ) { PigIcon(icon, if (on) PigNavy else PigMuted, Modifier.size(24.dp)) }
                    androidx.compose.material3.Text(label, fontSize = 12.sp, fontWeight = if (on) FontWeight.ExtraBold else FontWeight.SemiBold, color = if (on) PigNavy else PigMuted)
                }
            }
        }
    }
}

// ---------- P1 Home ----------

private fun LazyListScope.homeScreen(d: PigFarmDto, farm: FarmDto, n: PigNotices, onRecord: () -> Unit, onTask: (String?) -> Unit) {
    item {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(20.dp).border(BorderStroke(2.dp, Color(0xFF1D6B3B)), CircleShape), contentAlignment = Alignment.Center) {
                androidx.compose.material3.Text(if (farm.approved) "✓" else "◷", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1D6B3B))
            }
            Text(
                if (farm.approved) t("Farm registered and verified") else t("Waiting for approval"),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF1D6B3B),
            )
        }
    }
    item { BigButton("＋  " + t("Add record"), onClick = onRecord) }
    item {
        val toSell = d.herd.count { it.category.equals("Finisher", true) }
        val deadToday = d.deaths.count { it.date == d.today }
        PigSection(t("Summary")) {
            PigCards(
                listOf(
                    t("Pig groups") to "${d.herd.map { it.category }.distinct().size}",
                    t("Total pigs") to "${d.herd.size}",
                    t("Dead today") to "$deadToday",
                    t("Pigs to sell") to "$toSell",
                ),
                warnIndex = if (deadToday > 0) 2 else -1,
            )
        }
    }
    item {
        PigSection(t("To do today")) {
            if (n.tasks.isEmpty()) {
                Text("✓ " + t("All today's records are done"), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1D6B3B))
            }
            n.tasks.take(5).forEach { task ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White)
                        .clickable { onTask(task.kind) }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Dot(if (task.tone == PigTone.INFO) "◷" else "+", task.tone)
                    Text(task.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = PigInk, modifier = Modifier.weight(1f))
                    Text("›", fontSize = 20.sp, color = PigMuted)
                }
            }
        }
    }
}

// ---------- P2 My pigs, P3 Breeding, P5 Sales and movements ----------

private fun LazyListScope.pigsScreen(
    d: PigFarmDto,
    tab: PigTab,
    onTab: (PigTab) -> Unit,
    group: String?,
    onGroup: (String?) -> Unit,
    onRecord: () -> Unit,
) {
    item { Segments(listOf(PigTab.HERD to t("Pigs"), PigTab.BREED to t("Breeding"), PigTab.SALES to t("Sales")), tab, onTab) }
    when (tab) {
        PigTab.HERD -> {
            val groups = d.herd.groupBy { groupOf(it.category) }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Chip("${t("All")} ${d.herd.size}", group == null) { onGroup(null) }
                    groups.keys.take(3).forEach { g -> Chip("${t(g)} ${groups[g]?.size ?: 0}", group == g) { onGroup(g) } }
                }
                if (groups.size > 3) {
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        groups.keys.drop(3).forEach { g -> Chip("${t(g)} ${groups[g]?.size ?: 0}", group == g) { onGroup(g) } }
                    }
                }
            }
            val shown = d.herd.filter { group == null || groupOf(it.category) == group }
            if (shown.isEmpty()) item { DashMuted(t("No pig is registered yet. Add pigs on the web dashboard, or ask your association.")) }
            shown.take(20).forEach { p -> item { PigCard(p, d, onRecord) } }
            if (shown.size > 20) item { DashMuted("${t("Showing")} 20 ${t("of")} ${shown.size} ${t("pigs")}") }
        }
        PigTab.BREED -> {
            val sows = d.herd.filter { it.category.equals("Sow", true) || it.category.equals("Gilt", true) }
            if (sows.isEmpty()) item { DashMuted(t("No sow is registered yet.")) }
            sows.forEach { sow ->
                val last = d.services.filter { it.sow == sow.tag }.maxByOrNull { it.date }
                item {
                    PigArticle(
                        title = "${t("Sow")} …${sow.tag.takeLast(4)}",
                        id = sow.tag,
                        badge = last?.status ?: sow.status ?: t("Not served yet"),
                        tone = when (last?.status) { "Farrowed" -> PigTone.OK; "Pregnant", "Due to farrow" -> PigTone.INFO; "Not pregnant" -> PigTone.WARN; else -> PigTone.MUTE },
                        facts = buildList {
                            last?.let {
                                add(t("Mated") to listOfNotNull(it.date, it.method).joinToString(" · "))
                                it.semen?.let { s -> add(t("Boar / semen") to s) }
                                it.expected?.let { e -> add(t("Due") to e) }
                                it.farrowed?.let { f -> add(t("Gave birth") to "$f · ${it.born ?: 0} " + t("born") + ", ${it.alive ?: 0} " + t("alive")) }
                            }
                            sow.breed?.let { add(t("Breed") to it) }
                        },
                    )
                }
            }
        }
        PigTab.SALES -> {
            val finishers = d.herd.filter { it.category.equals("Finisher", true) }
            item {
                val avg = finishers.mapNotNull { it.weight }.takeIf { it.isNotEmpty() }?.average()
                PigArticle(
                    title = "${finishers.size} " + t("pigs ready to sell"),
                    id = null,
                    badge = null,
                    tone = PigTone.OK,
                    facts = listOfNotNull(
                        avg?.let { t("Average weight") to "${dashDecimal(it)} kg" },
                        t("Before they leave") to t("Ask for a movement permit before pigs leave the farm."),
                    ),
                )
            }
            val sold = d.moves.filter { it.type != "Bought in" && it.status == "Delivered" }
            item { SubTitle(t("Pigs sold")) }
            if (sold.isEmpty()) item { DashMuted(t("No sale recorded yet.")) }
            sold.sortedByDescending { it.date }.take(6).forEach { m ->
                item {
                    PigArticle(
                        title = "${m.pigs} " + t("pigs") + " · ${m.type}",
                        id = null,
                        badge = m.date,
                        tone = PigTone.MUTE,
                        facts = listOfNotNull(m.recipient?.let { t("Buyer") to it }, m.destination?.let { t("Where") to it }),
                    )
                }
            }
            item { SubTitle(t("Movements")) }
            if (d.moves.isEmpty()) item { DashMuted(t("No movement recorded yet.")) }
            d.moves.sortedByDescending { it.date }.take(8).forEach { m ->
                val out = m.type != "Bought in"
                item {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Dot(if (out) "↑" else "↓", if (out) PigTone.INFO else PigTone.OK)
                        Column(Modifier.weight(1f)) {
                            Text("${m.pigs} " + t("pigs") + (m.recipient?.let { if (out) " → $it" else " ← $it" } ?: ""), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = PigInk)
                            Text(listOf(m.date, m.status).joinToString(" · "), fontSize = 13.sp, color = PigMuted)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PigCard(p: PigDto, d: PigFarmDto, onRecord: () -> Unit) {
    val pen = d.pens.firstOrNull { it.id == p.pen }?.name ?: p.pen
    PigArticle(
        title = t(p.category),
        id = p.tag,
        badge = p.status ?: (p.weight?.let { "${dashDecimal(it)} kg" }),
        tone = when {
            p.status?.contains("sick", true) == true || p.status?.contains("weak", true) == true -> PigTone.WARN
            else -> PigTone.OK
        },
        facts = listOfNotNull(
            p.breed?.let { t("Breed") to it },
            p.sex?.let { t("Sex") to t(it) },
            p.born?.let { t("Born") to it },
            pen?.let { t("Pen") to it },
            p.source?.let { t("From") to it },
        ),
        action = t("Add record") to onRecord,
    )
}

// ---------- P4 Add record ----------

private val RECORD_KINDS = listOf("FEEDING", "DEATH", "TREATMENT", "VACCINATION", "DEWORMING", "WEIGHING", "BIRTH")

private fun recordTitle(kind: String): String = when (kind) {
    "FEEDING" -> t("Feed")
    "DEATH" -> t("Dead pigs")
    "TREATMENT" -> t("Medicine")
    "VACCINATION" -> t("Vaccine")
    "DEWORMING" -> t("Dewormer")
    "WEIGHING" -> t("Weight")
    else -> t("Birth")
}

private fun recordIcon(kind: String): String = when (kind) {
    "FEEDING" -> "🌾"
    "DEATH" -> "✝"
    "TREATMENT" -> "💊"
    "VACCINATION" -> "💉"
    "DEWORMING" -> "🧪"
    "WEIGHING" -> "⚖"
    else -> "🐷"
}

private fun LazyListScope.recordScreen(
    d: PigFarmDto,
    kind: String?,
    onKind: (String?) -> Unit,
    save: (path: String, body: JsonObject, label: String) -> Unit,
) {
    if (kind == null) {
        item { SubTitle(t("What do you want to record?")) }
        RECORD_KINDS.chunked(2).forEach { pair ->
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { k ->
                        val doneToday = when (k) {
                            "FEEDING" -> d.feedings.any { it.date == d.today }
                            "DEATH" -> d.deaths.any { it.date == d.today }
                            else -> false
                        }
                        Column(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .border(BorderStroke(2.dp, PigLine), RoundedCornerShape(12.dp))
                                .background(Color.White)
                                .clickable { onKind(k) }
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            androidx.compose.material3.Text(recordIcon(k), fontSize = 26.sp)
                            Text(recordTitle(k), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = PigInk)
                            if (doneToday) Text("✓ " + t("done today"), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1D6B3B))
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        item { Text(t("Works without internet. Sends when you have signal."), fontSize = 13.sp, color = PigMuted) }
    } else {
        item {
            Text("‹ " + t("Back"), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = PigNavy, modifier = Modifier.clickable { onKind(null) }.padding(vertical = 4.dp))
        }
        item { RecordForm(d, kind, save) }
    }
}

@Composable
private fun RecordForm(d: PigFarmDto, kind: String, save: (String, JsonObject, String) -> Unit) {
    val pens = d.pens.map { it.id to it.name }
    val tags = d.herd.map { it.tag to "${t(it.category)} …${it.tag.takeLast(4)}" }
    var pen by remember(kind) { mutableStateOf(pens.firstOrNull()?.first.orEmpty()) }
    var pig by remember(kind) { mutableStateOf(tags.firstOrNull()?.first.orEmpty()) }
    var a by remember(kind) { mutableStateOf("") }
    var b by remember(kind) { mutableStateOf("") }
    var c by remember(kind) { mutableStateOf("") }
    var choice by remember(kind) { mutableStateOf("") }
    var error by remember(kind) { mutableStateOf<String?>(null) }
    val penName = pens.firstOrNull { it.first == pen }?.second.orEmpty()

    PigSection(recordTitle(kind) + " · " + t("today")) {
        when (kind) {
            "FEEDING" -> {
                Picker(t("Pig house"), pens, pen) { pen = it }
                Picker(t("Feed type"), (d.feeds.ifEmpty { listOf("Sow feed", "Piglet feed", "Grower feed", "Finisher feed", "Home-mixed") }).map { it to it }, choice.ifEmpty { d.feeds.firstOrNull() ?: "Sow feed" }) { choice = it }
                Input(t("Feed used (kg)"), a, KeyboardType.Decimal, "e.g. 18") { a = it }
            }
            "DEATH" -> {
                Picker(t("Which pig?"), listOf("Untagged piglet" to t("Untagged piglet")) + tags, pig.ifEmpty { "Untagged piglet" }) { pig = it }
                Input(t("What did you see?"), a, KeyboardType.Text, t("e.g. died suddenly with fever")) { a = it }
                Picker(t("What was done with the body?"), listOf("Buried", "Burned", "Taken by the vet", "Other").map { it to t(it) }, choice.ifEmpty { "Buried" }) { choice = it }
            }
            "TREATMENT" -> {
                Picker(t("Which pig?"), tags, pig) { pig = it }
                Input(t("Medicine"), a, KeyboardType.Text, t("Name on the bottle")) { a = it }
                Input(t("Why?"), b, KeyboardType.Text, t("e.g. lame, fever")) { b = it }
                Input(t("Given by"), c, KeyboardType.Text, t("e.g. Dr. Kamanzi")) { c = it }
            }
            "VACCINATION" -> {
                Picker(t("Pig house"), pens, pen) { pen = it }
                Input(t("Vaccine"), a, KeyboardType.Text, t("e.g. Swine erysipelas")) { a = it }
            }
            "DEWORMING" -> {
                Picker(t("Pig house"), pens, pen) { pen = it }
                Input(t("Dewormer"), a, KeyboardType.Text, t("e.g. Ivermectin")) { a = it }
                Input(t("How many pigs?"), b, KeyboardType.Number, "e.g. 8") { b = it }
            }
            "WEIGHING" -> {
                Picker(t("Pig house"), pens, pen) { pen = it }
                Input(t("Average weight (kg)"), a, KeyboardType.Decimal, "e.g. 102") { a = it }
                Input(t("How many pigs weighed?"), b, KeyboardType.Number, "e.g. 6") { b = it }
            }
            else -> {
                val sows = d.herd.filter { it.category.equals("Sow", true) || it.category.equals("Gilt", true) }.map { it.tag to "${t("Sow")} …${it.tag.takeLast(4)}" }
                Picker(t("Which sow?"), sows, pig.takeIf { p -> sows.any { it.first == p } } ?: sows.firstOrNull()?.first.orEmpty()) { pig = it }
                Input(t("Born alive"), a, KeyboardType.Number, "e.g. 10") { a = it }
                Input(t("Born dead"), b, KeyboardType.Number, "e.g. 0") { b = it }
            }
        }
        error?.let { Text(it, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFB42323)) }
        BigButton(t("Save")) {
            val num = { s: String -> s.replace(",", ".").trim().toDoubleOrNull() }
            val int = { s: String -> s.trim().toIntOrNull() }
            val today = d.today
            error = null
            when (kind) {
                "FEEDING" -> {
                    val kg = num(a)
                    if (pen.isBlank() || kg == null || kg <= 0) { error = t("Choose the pig house and enter the kg of feed."); return@BigButton }
                    save("pig-records", buildJsonObject {
                        put("kind", "FEEDING"); put("date", today); put("pen", pen)
                        put("feed", choice.ifEmpty { d.feeds.firstOrNull() ?: "Sow feed" }); put("kg", kg)
                    }, "${dashDecimal(kg)} kg · $penName")
                }
                "DEATH" -> {
                    if (a.isBlank()) { error = t("Say what you saw."); return@BigButton }
                    val who = pig.ifEmpty { "Untagged piglet" }
                    save("pig-records", buildJsonObject {
                        put("kind", "DEATH"); put("date", today); put("who", who); put("text", a.trim()); put("disposal", choice.ifEmpty { "Buried" })
                        d.herd.firstOrNull { it.tag == who }?.pen?.let { put("pen", it) }
                    }, t("Dead pig"))
                }
                "TREATMENT" -> {
                    if (pig.isBlank() || a.isBlank() || b.isBlank() || c.isBlank()) { error = t("Fill in every field."); return@BigButton }
                    save("pig-records", buildJsonObject {
                        put("kind", "TREATMENT"); put("date", today); put("who", pig); put("name", a.trim()); put("reason", b.trim()); put("by", c.trim()); put("status", "Given")
                        d.herd.firstOrNull { it.tag == pig }?.pen?.let { put("pen", it) }
                    }, a.trim())
                }
                "VACCINATION" -> {
                    if (pen.isBlank() || a.isBlank()) { error = t("Choose the pig house and enter the vaccine."); return@BigButton }
                    save("pig-records", buildJsonObject {
                        put("kind", "VACCINATION"); put("date", today); put("pen", pen); put("name", a.trim()); put("who", penName.ifBlank { pen })
                    }, a.trim())
                }
                "DEWORMING" -> {
                    val pigs = int(b)
                    if (pen.isBlank() || a.isBlank() || pigs == null) { error = t("Fill in every field."); return@BigButton }
                    save("pig-records", buildJsonObject {
                        put("kind", "DEWORMING"); put("date", today); put("pen", pen); put("name", a.trim()); put("who", penName.ifBlank { pen })
                        put("pigs", pigs); put("next", plusDays(today, 90))
                    }, a.trim())
                }
                "WEIGHING" -> {
                    val kg = num(a)
                    val pigs = int(b)
                    if (pen.isBlank() || kg == null || pigs == null || pigs <= 0) { error = t("Fill in every field."); return@BigButton }
                    save("pig-records", buildJsonObject {
                        put("kind", "WEIGHING"); put("date", today); put("pen", pen); put("who", penName.ifBlank { pen }); put("pigs", pigs); put("kg", kg)
                    }, "${dashDecimal(kg)} kg · $pigs " + t("pigs"))
                }
                else -> {
                    val alive = int(a)
                    val dead = int(b) ?: 0
                    val sow = pig.takeIf { p -> d.herd.any { it.tag == p } } ?: d.herd.firstOrNull { it.category.equals("Sow", true) }?.tag
                    if (sow == null || alive == null) { error = t("Choose the sow and enter the piglets born alive."); return@BigButton }
                    save("births", buildJsonObject {
                        put("sow", sow); put("date", today); put("born", alive + dead); put("alive", alive)
                        d.herd.firstOrNull { it.tag == sow }?.pen?.let { put("pen", it) }
                    }, "$alive " + t("piglets born alive"))
                }
            }
        }
        Text(t("Works without internet. Sends when you have signal."), fontSize = 13.sp, color = PigMuted)
    }
}

// ---------- P6 Reports ----------

private fun LazyListScope.reportsScreen(d: PigFarmDto) {
    val month = d.today.take(7)
    val litters = d.services.filter { it.farrowed != null }
    val perLitter = litters.mapNotNull { it.alive }.takeIf { it.isNotEmpty() }?.average()
    val deadThisMonth = d.deaths.count { it.date.startsWith(month) }
    item {
        PigCards(
            listOf(
                t("Total pigs") to "${d.herd.size}",
                t("Pigs to sell") to "${d.herd.count { it.category.equals("Finisher", true) }}",
                t("Piglets per litter") to (perLitter?.let { dashDecimal(it) } ?: "—"),
                t("Died this month") to "$deadThisMonth",
            ),
            warnIndex = if (deadThisMonth > 0) 3 else -1,
        )
    }
    item {
        val cats = d.herd.groupBy { groupOf(it.category) }.mapValues { it.value.size }
        PigSection(t("Pigs on the farm")) {
            if (cats.isEmpty()) DashMuted(t("No pig is registered yet."))
            val max = cats.values.maxOrNull() ?: 1
            cats.forEach { (g, n) -> BarRow(t(g), n, max) }
        }
    }
    item {
        // Feed per day, the last 7 days with feeding records.
        val byDay = d.feedings.groupBy { it.date }.mapValues { e -> e.value.sumOf { it.kg } }.entries.sortedBy { it.key }.takeLast(7)
        PigSection(t("Feed per day (kg)")) {
            if (byDay.isEmpty()) DashMuted(t("No feeding recorded yet."))
            val max = byDay.maxOfOrNull { it.value }?.coerceAtLeast(1.0) ?: 1.0
            byDay.forEach { (day, kg) -> BarRow(day.takeLast(5), kg.toInt(), max.toInt()) }
        }
    }
    item {
        val byMonth = d.deaths.groupBy { it.date.take(7) }.mapValues { it.value.size }.entries.sortedBy { it.key }.takeLast(6)
        PigSection(t("Pigs dead per month")) {
            if (byMonth.isEmpty()) DashMuted(t("No death recorded. Well done."))
            val max = byMonth.maxOfOrNull { it.value } ?: 1
            byMonth.forEach { (m, n) -> BarRow(m, n, max, warn = n >= 3) }
        }
    }
    item {
        val year = d.today.take(4)
        PigSection(t("Breeding")) {
            PigCards(
                listOf(
                    t("Litters this year") to "${litters.count { it.farrowed?.startsWith(year) == true }}",
                    t("Piglets born alive") to "${litters.filter { it.farrowed?.startsWith(year) == true }.sumOf { it.alive ?: 0 }}",
                    t("Pregnant now") to "${d.services.count { it.status == "Pregnant" || it.status == "Due to farrow" }}",
                    t("Waiting for a check") to "${d.services.count { it.status == "Served" }}",
                ),
                warnIndex = -1,
            )
        }
    }
    item {
        val sold = d.moves.filter { it.type != "Bought in" && it.status == "Delivered" && it.date.startsWith(d.today.take(4)) }
        PigSection(t("Pigs sold this year"), "${sold.sumOf { it.pigs }} " + t("pigs")) {
            if (sold.isEmpty()) DashMuted(t("No sale recorded yet."))
            sold.take(4).forEach { m -> Text("${m.date} · ${m.pigs} " + t("pigs") + (m.recipient?.let { " · $it" } ?: ""), fontSize = 14.sp, color = PigInk) }
        }
    }
}

// ---------- P7 Health alerts ----------

private fun LazyListScope.alertsScreen(alerts: List<PigNotice>, onDismiss: (String) -> Unit, onAct: (String?) -> Unit) {
    if (alerts.isEmpty()) item { Text(t("No alerts. You're up to date."), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1D6B3B)) }
    alerts.forEach { a ->
        item {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).border(BorderStroke(1.dp, PigLine), RoundedCornerShape(12.dp)).background(Color.White).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Dot(if (a.tone == PigTone.BAD) "!" else if (a.tone == PigTone.WARN) "+" else "i", a.tone)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(a.title, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = PigInk)
                        Text(listOf(a.date, a.detail).filter { it.isNotBlank() }.joinToString(" · "), fontSize = 14.sp, color = PigMuted)
                    }
                    androidx.compose.material3.Text("✕", fontSize = 16.sp, color = PigMuted, modifier = Modifier.clickable { onDismiss(a.id) })
                }
                if (a.kind != null) BigButton(t("Record"), outlined = true) { onAct(a.kind) }
            }
        }
    }
}

// ---------- P8 Government support ----------

private fun LazyListScope.programmesScreen() {
    item { SubTitle(t("Support you can apply for")) }
    item {
        DashNote(t("Government programmes (insurance, better pig houses, AI semen cost-sharing…) appear here once MINAGRI publishes them. Your association will tell you when you can apply."))
    }
}

// ---------- P9 More ----------

private fun LazyListScope.moreScreen(
    farm: FarmDto,
    alerts: Int,
    pending: Int,
    fromCache: Boolean,
    loading: Boolean,
    go: (PigScreen, PigTab?) -> Unit,
    onSync: () -> Unit,
) {
    item {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).border(BorderStroke(1.dp, PigLine), RoundedCornerShape(12.dp)).background(Color.White)) {
            listOf(
                Triple(t("Alerts"), alerts) { go(PigScreen.ALERTS, null) },
                Triple(t("Breeding"), 0) { go(PigScreen.PIGS, PigTab.BREED) },
                Triple(t("Sales and movements"), 0) { go(PigScreen.PIGS, PigTab.SALES) },
                Triple(t("Government support"), 0) { go(PigScreen.PROGRAMMES, null) },
            ).forEachIndexed { i, (label, count, action) ->
                if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(PigLine))
                Row(Modifier.fillMaxWidth().clickable(onClick = action).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(label, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = PigInk, modifier = Modifier.weight(1f))
                    if (count > 0) {
                        Box(Modifier.background(Color(0xFFB42323), CircleShape).padding(horizontal = 8.dp, vertical = 2.dp)) {
                            androidx.compose.material3.Text("$count", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                        Spacer(Modifier.width(8.dp))
                    }
                    Text("›", fontSize = 20.sp, color = PigMuted)
                }
            }
        }
    }
    item {
        PigSection(t("My farm")) {
            Text(listOfNotNull(farm.name, farm.code, farm.association).joinToString(" · "), fontSize = 14.sp, color = PigInk)
            Text(if (farm.approved) "✓ " + t("Verified") else t("Waiting for approval"), fontSize = 13.sp, color = PigMuted)
        }
    }
    item {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(PigBg).clickable(enabled = !loading, onClick = onSync).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(Modifier.size(10.dp).background(if (pending > 0 || fromCache) Color(0xFFF59E0B) else Color(0xFF1D6B3B), CircleShape))
            Text(
                when {
                    pending > 0 -> "$pending " + t("records waiting to be sent")
                    fromCache -> t("Saved on this phone. It updates when the phone is online.")
                    else -> t("Everything is sent")
                },
                fontSize = 14.sp,
                color = PigInk,
                modifier = Modifier.weight(1f),
            )
            Text(if (loading) t("Syncing…") else t("Sync"), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = PigNavy)
        }
    }
}

// ---------- what needs doing, from the records (as the web's pig dashboard) ----------

private data class PigNotice(val id: String, val date: String, val title: String, val detail: String, val tone: PigTone, val kind: String?)
private data class PigNotices(val alerts: List<PigNotice>, val tasks: List<PigNotice>)

private fun pigNotices(s: PigFarmDto): PigNotices {
    val today = s.today
    val soon = plusDays(today, 14)
    val penName = { id: String? -> s.pens.firstOrNull { it.id == id }?.name ?: id.orEmpty() }
    val alerts = buildList {
        s.alerts.filter { it.status != "Closed" }.forEach { add(PigNotice("a-${it.id}", it.date, "${it.type} · ${it.condition}", "${it.pigs} " + t("pigs affected") + " · ${it.deaths} " + t("deaths") + " · ${penName(it.pen)}", PigTone.BAD, null)) }
        s.concerns.filter { it.status != "Resolved" }.forEach { add(PigNotice("c-${it.id}", it.date, listOfNotNull(it.issue, it.tag).joinToString(" · "), it.vet?.let { v -> t("Vet") + ": $v" } ?: it.status, PigTone.WARN, "TREATMENT")) }
        s.deaths.filter { it.date >= plusDays(today, -14) }.forEach { add(PigNotice("d-${it.id}", it.date, t("Death recorded") + " · ${t(it.category)}", it.cause.orEmpty(), PigTone.BAD, null)) }
        s.vaccinations.filter { it.done == null && it.due < today }.forEach { add(PigNotice("v-${it.id}", it.due, t("Vaccine is late") + " · ${it.name}", penName(it.pen), PigTone.WARN, "VACCINATION")) }
        s.services.filter { it.status == "Served" && plusDays(it.date, 21) < today }.forEach { add(PigNotice("s-${it.id}", plusDays(it.date, 21), t("Pregnancy check is late") + " · …${it.sow.takeLast(4)}", t("Served") + " ${it.date}", PigTone.WARN, null)) }
    }.sortedByDescending { it.date }
    val tasks = buildList {
        s.services.filter { it.farrowed == null && it.expected != null && it.expected <= soon }
            .forEach { add(PigNotice("f-${it.id}", it.expected!!, t("Sow") + " …${it.sow.takeLast(4)} " + if (it.expected <= today) t("gives birth today") else t("gives birth on") + " ${it.expected}", "", PigTone.INFO, "BIRTH")) }
        s.vaccinations.filter { it.done == null && it.due <= today }.forEach { add(PigNotice("vt-${it.id}", it.due, "${it.name} · ${penName(it.pen)}", "", PigTone.WARN, "VACCINATION")) }
        s.pens.filter { pen -> s.herd.any { it.pen == pen.id } && s.feedings.none { it.pen == pen.id && it.date == today } }
            .forEach { add(PigNotice("fd-${it.id}", today, t("Feed") + " · ${it.name}", "", PigTone.WARN, "FEEDING")) }
    }
    return PigNotices(alerts, tasks)
}

/** The prototype's groups: sows and boar, finishers, growers, piglets. */
private fun groupOf(category: String): String = when (category.lowercase()) {
    "sow", "boar", "gilt" -> "Sows & boar"
    "finisher" -> "Finishers"
    "grower", "weaner" -> "Growers"
    "piglet" -> "Piglets"
    else -> category
}

private fun plusDays(date: String, days: Int): String {
    val parts = date.split('-').mapNotNull { it.toIntOrNull() }
    if (parts.size != 3) return date
    var (y, m, d) = parts
    fun len(yy: Int, mm: Int) = when (mm) { 2 -> if ((yy % 4 == 0 && yy % 100 != 0) || yy % 400 == 0) 29 else 28; 4, 6, 9, 11 -> 30; else -> 31 }
    var left = days
    while (left > 0) { d++; if (d > len(y, m)) { d = 1; m++; if (m > 12) { m = 1; y++ } }; left-- }
    while (left < 0) { d--; if (d < 1) { m--; if (m < 1) { m = 12; y-- }; d = len(y, m) }; left++ }
    return "${y.toString().padStart(4, '0')}-${m.toString().padStart(2, '0')}-${d.toString().padStart(2, '0')}"
}

// ---------- parts, sized like the prototype (big text and touch targets) ----------

@Composable
private fun PigSection(title: String, trailing: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = PigInk, modifier = Modifier.weight(1f))
            trailing?.let { Text(it, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = PigNavy) }
        }
        content()
    }
}

@Composable
private fun SubTitle(text: String) {
    Text(text, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = PigInk)
}

@Composable
private fun PigCards(cards: List<Pair<String, String>>, warnIndex: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        cards.chunked(2).forEachIndexed { row, pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEachIndexed { col, (label, value) ->
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Color.White).padding(14.dp),
                    ) {
                        Text(label, fontSize = 14.sp, color = PigMuted)
                        androidx.compose.material3.Text(
                            value,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (row * 2 + col == warnIndex) Color(0xFFB42323) else PigInk,
                        )
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun PigArticle(
    title: String,
    id: String?,
    badge: String?,
    tone: PigTone,
    facts: List<Pair<String, String>>,
    action: Pair<String, () -> Unit>? = null,
) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).border(BorderStroke(1.dp, PigLine), RoundedCornerShape(12.dp)).background(Color.White).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = PigInk)
                id?.let { androidx.compose.material3.Text(it, fontSize = 13.sp, color = PigMuted, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace) }
            }
            badge?.takeIf { it.isNotBlank() }?.let { ToneBadge(it, tone) }
        }
        facts.forEach { (k, v) ->
            Row {
                Text(k, fontSize = 14.sp, color = PigMuted, modifier = Modifier.width(110.dp))
                Text(v, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = PigInk, modifier = Modifier.weight(1f))
            }
        }
        action?.let { (label, onClick) -> BigButton(label, outlined = true, onClick = onClick) }
    }
}

@Composable
private fun ToneBadge(text: String, tone: PigTone) {
    val (bg, fg) = when (tone) {
        PigTone.OK -> Color(0xFFE6F2EA) to Color(0xFF1D6B3B)
        PigTone.INFO -> Color(0xFFE5ECF4) to PigNavy
        PigTone.WARN -> Color(0xFFFFF3D1) to Color(0xFF7A4E00)
        PigTone.BAD -> Color(0xFFFCEBEA) to Color(0xFFB42323)
        PigTone.MUTE -> PigBg to PigMuted
    }
    Box(Modifier.background(bg, RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 4.dp)) {
        Text(text, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = fg, maxLines = 1)
    }
}

@Composable
private fun Dot(symbol: String, tone: PigTone) {
    val (bg, fg) = when (tone) {
        PigTone.OK -> Color(0xFFE6F2EA) to Color(0xFF1D6B3B)
        PigTone.INFO -> Color(0xFFE5ECF4) to PigNavy
        PigTone.WARN -> Color(0xFFFFF3D1) to Color(0xFF7A4E00)
        PigTone.BAD -> Color(0xFFFCEBEA) to Color(0xFFB42323)
        PigTone.MUTE -> PigBg to PigMuted
    }
    Box(Modifier.size(36.dp).background(bg, CircleShape), contentAlignment = Alignment.Center) {
        androidx.compose.material3.Text(symbol, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = fg)
    }
}

@Composable
private fun BigButton(text: String, outlined: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (outlined) Color.White else PigNavy)
            .let { if (outlined) it.border(BorderStroke(2.dp, PigNavy), RoundedCornerShape(12.dp)) else it }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = if (outlined) PigNavy else Color.White) }
}

@Composable
private fun Segments(options: List<Pair<PigTab, String>>, selected: PigTab, onSelect: (PigTab) -> Unit) {
    Row(Modifier.fillMaxWidth().background(PigBg, RoundedCornerShape(11.dp)).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEach { (value, label) ->
            val on = value == selected
            Box(
                Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(9.dp)).background(if (on) Color.White else Color.Transparent).clickable { onSelect(value) },
                contentAlignment = Alignment.Center,
            ) { Text(label, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = PigInk) }
        }
    }
}

@Composable
private fun Chip(label: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(22.dp))
            .background(if (on) PigNavy else Color.White)
            .border(BorderStroke(2.dp, if (on) PigNavy else Color(0xFFD4D4D8)), RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) { Text(label, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (on) Color.White else PigInk, maxLines = 1) }
}

@Composable
private fun BarRow(label: String, value: Int, max: Int, warn: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, fontSize = 13.sp, color = PigInk, modifier = Modifier.width(100.dp), maxLines = 1)
        Box(Modifier.weight(1f).height(14.dp).clip(RoundedCornerShape(4.dp)).background(PigBg)) {
            Box(
                Modifier.fillMaxWidth((value.toFloat() / max.coerceAtLeast(1)).coerceIn(0f, 1f)).fillMaxHeight()
                    .background(if (warn) Color(0xFFB42323) else PigNavy, RoundedCornerShape(4.dp)),
            )
        }
        androidx.compose.material3.Text("$value", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = PigInk)
    }
}

@Composable
private fun Picker(label: String, options: List<Pair<String, String>>, value: String, onChange: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = PigInk)
        if (options.isEmpty()) DashMuted(t("Nothing to choose yet."))
        options.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { (code, text) ->
                    val on = code == value
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (on) Color(0xFFE5ECF4) else Color.White)
                            .border(BorderStroke(2.dp, if (on) PigNavy else PigLine), RoundedCornerShape(10.dp))
                            .clickable { onChange(code) }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                    ) { Text(text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = PigInk, maxLines = 2) }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Input(label: String, value: String, keyboard: KeyboardType, placeholder: String, onChange: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = PigInk)
        Box(
            Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(10.dp)).border(BorderStroke(2.dp, Color(0xFFD4D4D8)), RoundedCornerShape(10.dp)).background(Color.White).padding(horizontal = 14.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (value.isEmpty()) androidx.compose.material3.Text(placeholder, fontSize = 16.sp, color = Color(0xFFA1A1AA))
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = keyboard),
                textStyle = TextStyle(fontSize = 16.sp, color = PigInk),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** The prototype's line icons, drawn: home, barn (my pigs), plus (record), chart (reports), menu (more), bell. */
@Composable
private fun PigIcon(name: String, color: Color, modifier: Modifier) {
    androidx.compose.foundation.Canvas(modifier) {
        val u = size.width / 24f
        val w = 1.9f * u
        val stroke = androidx.compose.ui.graphics.drawscope.Stroke(width = w, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)
        fun p(vararg pts: Float) = androidx.compose.ui.graphics.Path().apply {
            moveTo(pts[0] * u, pts[1] * u)
            var i = 2
            while (i < pts.size) { lineTo(pts[i] * u, pts[i + 1] * u); i += 2 }
        }
        when (name) {
            "home" -> {
                drawPath(p(3f, 11f, 12f, 3f, 21f, 11f), color, style = stroke)
                drawPath(p(5f, 9.5f, 5f, 21f, 19f, 21f, 19f, 9.5f), color, style = stroke)
                drawPath(p(10f, 21f, 10f, 15f, 14f, 15f, 14f, 21f), color, style = stroke)
            }
            "barn" -> {
                drawPath(p(3f, 10f, 12f, 4f, 21f, 10f, 21f, 21f, 3f, 21f, 3f, 10f), color, style = stroke)
                drawPath(p(8.5f, 21f, 8.5f, 13f, 15.5f, 13f, 15.5f, 21f), color, style = stroke)
            }
            "plus" -> {
                drawCircle(color, radius = 9f * u, center = androidx.compose.ui.geometry.Offset(12f * u, 12f * u), style = stroke)
                drawPath(p(12f, 8f, 12f, 16f), color, style = stroke)
                drawPath(p(8f, 12f, 16f, 12f), color, style = stroke)
            }
            "chart" -> {
                drawPath(p(4f, 4f, 4f, 20f, 20f, 20f), color, style = stroke)
                drawPath(p(9f, 16f, 9f, 11f), color, style = stroke)
                drawPath(p(13f, 16f, 13f, 7f), color, style = stroke)
                drawPath(p(17f, 16f, 17f, 13f), color, style = stroke)
            }
            "menu" -> {
                drawPath(p(4f, 6f, 20f, 6f), color, style = stroke)
                drawPath(p(4f, 12f, 20f, 12f), color, style = stroke)
                drawPath(p(4f, 18f, 20f, 18f), color, style = stroke)
            }
            else -> {
                drawPath(p(6f, 16f, 6f, 10f), color, style = stroke)
                drawArc(color, 180f, 180f, false, androidx.compose.ui.geometry.Offset(6f * u, 4f * u), androidx.compose.ui.geometry.Size(12f * u, 12f * u), style = stroke)
                drawPath(p(18f, 10f, 18f, 16f, 20f, 18f, 4f, 18f, 6f, 16f), color, style = stroke)
                drawPath(p(10f, 21f, 14f, 21f), color, style = stroke)
            }
        }
    }
}
