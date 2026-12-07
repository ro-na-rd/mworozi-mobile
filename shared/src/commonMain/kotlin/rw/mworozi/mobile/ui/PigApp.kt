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
    // The farm's monthly reports (sent to the association), full screen over the app.
    var reportsOpen by remember { mutableStateOf(false) }
    if (reportsOpen) {
        val reportsContext = remember(api, store, json) { AdminContext(api, store, json, onSessionEnded) }
        ReportsLibraryPage(reportsContext, readOnly = false) { reportsOpen = false }
        return
    }
    var vetOpen by remember { mutableStateOf(false) }
    if (vetOpen) {
        VetRequestPage(api, store, json, farm, onSessionEnded) { vetOpen = false }
        return
    }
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
                            onReports = { reportsOpen = true },
                            onVet = { vetOpen = true },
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
    onReports: () -> Unit,
    onVet: () -> Unit,
) {
    item {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).border(BorderStroke(1.dp, PigLine), RoundedCornerShape(12.dp)).background(Color.White)) {
            listOf(
                Triple(t("Alerts"), alerts) { go(PigScreen.ALERTS, null) },
                Triple(t("Breeding"), 0) { go(PigScreen.PIGS, PigTab.BREED) },
                Triple(t("Sales and movements"), 0) { go(PigScreen.PIGS, PigTab.SALES) },
                Triple(t("Government support"), 0) { go(PigScreen.PROGRAMMES, null) },
                Triple(t("Monthly reports"), 0) { onReports() },
                Triple(t("Request a vet"), 0) { onVet() },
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


// =====================================================================================================================
// The prototype's Broiler app (B1–B7) and Layer app (L1–L8), on the farm's real records.
// =====================================================================================================================

private enum class BirdScreen { HOME, FLOCKS, EGGS, RECORD, REPORTS, ALERTS, PROGRAMMES, MORE }

/** A poultry record waiting to be sent. */
@kotlinx.serialization.Serializable
private data class PendingBird(val body: rw.mworozi.mobile.net.NewRecordDto, val label: String)

/** Everything the poultry app shows, loaded together and kept on the phone. */
private data class BirdData(
    val dashboard: rw.mworozi.mobile.net.PoultryDashboardDto,
    val records: List<rw.mworozi.mobile.net.FarmRecordDto>,
    val eggs: rw.mworozi.mobile.net.EggProductionDto?,
    val feed: rw.mworozi.mobile.net.FeedInventoryDto?,
    val sales: rw.mworozi.mobile.net.SalesDto?,
    val schedules: List<rw.mworozi.mobile.net.BatchScheduleDto>,
    val concerns: List<rw.mworozi.mobile.net.HealthConcernDto>,
)

/**
 * The poultry farmer's app: the prototype's Broiler app (B1 Home, B2 My flocks, B3 Add record, B4 Reports, B5 Alerts,
 * B6 Government support, B7 More) and, for layers, the Layer app (L1–L8, with L4 Egg production). Shared by Android
 * and iOS; records are sent to the server, or kept on the phone until there is signal.
 */
@Composable
fun PoultryAppScreen(
    api: MworoziHttpApi,
    store: KeyValueStore,
    json: Json,
    farm: FarmDto,
    firstName: String,
    onBack: (() -> Unit)?,
    onSessionEnded: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val pendingKey = "bird.pending.${farm.id}"
    val pendingSerializer = ListSerializer(PendingBird.serializer())
    fun readPending(): List<PendingBird> =
        store.getString(pendingKey)?.let { runCatching { json.decodeFromString(pendingSerializer, it) }.getOrNull() }.orEmpty()

    var data by remember(farm.id) { mutableStateOf<BirdData?>(null) }
    var loading by remember(farm.id) { mutableStateOf(true) }
    var fromCache by remember(farm.id) { mutableStateOf(false) }
    var message by remember(farm.id) { mutableStateOf<String?>(null) }
    var pending by remember(farm.id) { mutableStateOf(readPending()) }
    var refresh by remember { mutableStateOf(0) }
    var screen by remember { mutableStateOf(BirdScreen.HOME) }
    // The farm's monthly reports (sent to the association), full screen over the app.
    var reportsOpen by remember { mutableStateOf(false) }
    if (reportsOpen) {
        val reportsContext = remember(api, store, json) { AdminContext(api, store, json, onSessionEnded) }
        ReportsLibraryPage(reportsContext, readOnly = false) { reportsOpen = false }
        return
    }
    var vetOpen by remember { mutableStateOf(false) }
    if (vetOpen) {
        VetRequestPage(api, store, json, farm, onSessionEnded) { vetOpen = false }
        return
    }
    var flock by remember { mutableStateOf<String?>(null) }
    var recordKind by remember { mutableStateOf<String?>(null) }
    var eggHouse by remember { mutableStateOf<String?>(null) }
    var toast by remember { mutableStateOf<String?>(null) }
    var dismissed by remember { mutableStateOf(setOf<String>()) }
    val today = kigaliToday()

    fun savePending(list: List<PendingBird>) {
        pending = list
        if (list.isEmpty()) store.remove(pendingKey) else store.putString(pendingKey, json.encodeToString(pendingSerializer, list))
    }

    suspend fun flush() {
        var left = readPending()
        while (left.isNotEmpty()) {
            try {
                api.addRecord(farm.id, left.first().body)
                left = left.drop(1)
                savePending(left)
            } catch (e: IOException) {
                return
            } catch (e: ResponseException) {
                message = t("Not saved by the server") + ": ${left.first().label}"
                left = left.drop(1)
                savePending(left)
            }
        }
    }

    LaunchedEffect(farm.id, refresh) {
        loading = true
        try {
            flush()
            val key = "farmer.bird.${farm.id}"
            val dash = cached("$key.dashboard", rw.mworozi.mobile.net.PoultryDashboardDto.serializer(), store, json) { api.poultryDashboard(farm.id) }
            suspend fun <T> optional(name: String, serializer: kotlinx.serialization.KSerializer<T>, fetch: suspend () -> T): T? =
                try { cached("$key.$name", serializer, store, json, fetch).value } catch (e: Exception) { if (e is kotlinx.coroutines.CancellationException) throw e; null }
            val layer = farm.production == "layer" || dash.value.batches.any { it.eggs > 0 }
            data = BirdData(
                dashboard = dash.value,
                records = optional("records", ListSerializer(rw.mworozi.mobile.net.FarmRecordDto.serializer())) { api.farmRecords(farm.id) }.orEmpty(),
                eggs = if (layer) optional("eggs", rw.mworozi.mobile.net.EggProductionDto.serializer()) { api.eggs(farm.id) } else null,
                feed = optional("feed", rw.mworozi.mobile.net.FeedInventoryDto.serializer()) { api.feed(farm.id) },
                sales = optional("sales", rw.mworozi.mobile.net.SalesDto.serializer()) { api.sales(farm.id) },
                schedules = optional("vaccinations", ListSerializer(rw.mworozi.mobile.net.BatchScheduleDto.serializer())) { api.vaccinations(farm.id) }.orEmpty(),
                concerns = optional("concerns", ListSerializer(rw.mworozi.mobile.net.HealthConcernDto.serializer())) { api.concerns(farm.id) }.orEmpty(),
            )
            fromCache = dash.fromCache
            message = dash.warning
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

    fun save(body: rw.mworozi.mobile.net.NewRecordDto, label: String) {
        scope.launch {
            try {
                val saved = api.addRecord(farm.id, body)
                data = data?.let { it.copy(records = listOf(saved) + it.records) }
                toast = "✓ " + t("Saved") + ": $label"
                recordKind = null
            } catch (e: IOException) {
                savePending(readPending() + PendingBird(body, label))
                // Shown as done today on this phone too.
                data = data?.let {
                    it.copy(records = listOf(rw.mworozi.mobile.net.FarmRecordDto(type = body.type, batchId = body.batchId, recordedOn = body.recordedOn, quantity = body.quantity)) + it.records)
                }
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
    val layer = farm.production == "layer" || d?.dashboard?.batches?.any { it.eggs > 0 } == true
    val active = d?.dashboard?.batches.orEmpty().filter { it.currentChicks > 0 }
    val daily = if (layer) listOf("EGGS", "FEED", "WATER", "MORTALITY") else listOf("FEED", "MORTALITY", "WEIGHT")
    fun doneToday(batchId: String, type: String) = d?.records.orEmpty().any { it.batchId == batchId && it.type == type && it.recordedOn == today }
    val alerts = d?.let { birdAlerts(it, today) }.orEmpty().filter { it.id !in dismissed }
    val tasks = buildList {
        active.forEach { b ->
            daily.forEach { type ->
                if (!doneToday(b.id, type)) add(PigNotice("t-${b.id}-$type", today, "${birdRecordTitle(type, layer)} · ${houseOf(b)}", "", PigTone.WARN, "$type|${b.id}"))
            }
        }
        d?.schedules.orEmpty().forEach { s ->
            s.doses.filter { it.givenOn == null && it.due.isNotBlank() && it.due <= plusDays(today, 7) }.forEach { dose ->
                add(PigNotice("v-${s.batchId}-${dose.key}", dose.due, "${dose.name} · ${s.houseName ?: "${t("House")} ${s.house ?: ""}"} · ${dose.due}", "", PigTone.INFO, null))
            }
        }
    }

    Column(Modifier.fillMaxSize().background(Color.White)) {
        FarmAppHeader(
            title = when (screen) {
                BirdScreen.HOME -> if (firstName.isNotBlank()) "${t("Hello")}, $firstName" else t("Hello")
                BirdScreen.FLOCKS -> t("My flocks")
                BirdScreen.EGGS -> t("Eggs today")
                BirdScreen.RECORD -> recordKind?.substringBefore('|')?.let { birdRecordTitle(it, layer) } ?: t("Add record")
                BirdScreen.REPORTS -> t("Reports")
                BirdScreen.ALERTS -> t("Alerts")
                BirdScreen.PROGRAMMES -> t("Government support")
                BirdScreen.MORE -> t("More")
            },
            subtitle = farm.name,
            alerts = alerts.size,
            onBell = { screen = BirdScreen.ALERTS },
            onBack = onBack?.takeIf { screen == BirdScreen.HOME },
        )
        Box(Modifier.weight(1f).fillMaxWidth().background(PigBg)) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                message?.let { item { DashNote(it) } }
                if (d == null) {
                    item { if (loading) Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = PigNavy) } }
                } else {
                    when (screen) {
                        BirdScreen.HOME -> birdHome(d, farm, layer, active, today, tasks,
                            onRecord = { screen = BirdScreen.RECORD; recordKind = null },
                            onTask = { kind -> kind?.let { k -> flock = k.substringAfter('|'); recordKind = k.substringBefore('|'); screen = BirdScreen.RECORD } ?: run { screen = BirdScreen.ALERTS } },
                            onEggs = { screen = BirdScreen.EGGS })
                        BirdScreen.FLOCKS -> birdFlocks(d, layer, onRecord = { id -> flock = id; recordKind = null; screen = BirdScreen.RECORD })
                        BirdScreen.EGGS -> birdEggs(d, today, eggHouse, { eggHouse = it }, onAdd = { screen = BirdScreen.RECORD; recordKind = "EGGS" })
                        BirdScreen.RECORD -> birdRecord(active, layer, flock ?: active.firstOrNull()?.id, { flock = it }, recordKind, { recordKind = it }, ::doneToday, today, ::save)
                        BirdScreen.REPORTS -> birdReports(d, layer)
                        BirdScreen.ALERTS -> alertsScreen(alerts, onDismiss = { dismissed = dismissed + it }, onAct = { kind ->
                            screen = BirdScreen.RECORD
                            recordKind = kind
                        })
                        BirdScreen.PROGRAMMES -> programmesScreen()
                        BirdScreen.MORE -> birdMore(farm, layer, alerts.size, pending.size, fromCache, loading, d,
                            go = { screen = it }, onSync = { refresh++ }, onReports = { reportsOpen = true }, onVet = { vetOpen = true })
                    }
                }
            }
            toast?.let { msg ->
                Box(
                    Modifier.align(Alignment.BottomCenter).padding(16.dp)
                        .background(if (msg.startsWith("!")) Color(0xFFB42323) else PigInk, RoundedCornerShape(10.dp))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) { Text(msg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White) }
            }
        }
        FarmAppNav(
            items = listOf(
                Triple("home", "home", t("Home")),
                Triple("flocks", "barn", t("My Flocks")),
                Triple("record", "plus", t("Record")),
                Triple("reports", "chart", t("Reports")),
                Triple("more", "menu", t("More")),
            ),
            current = when (screen) {
                BirdScreen.HOME, BirdScreen.EGGS -> "home"
                BirdScreen.FLOCKS -> "flocks"
                BirdScreen.RECORD -> "record"
                BirdScreen.REPORTS -> "reports"
                else -> "more"
            },
            onSelect = { key ->
                screen = when (key) {
                    "home" -> BirdScreen.HOME
                    "flocks" -> BirdScreen.FLOCKS
                    "record" -> { recordKind = null; BirdScreen.RECORD }
                    "reports" -> BirdScreen.REPORTS
                    else -> BirdScreen.MORE
                }
            },
        )
    }
}

private fun houseOf(b: rw.mworozi.mobile.net.BatchDto): String = b.houseName?.takeIf { it.isNotBlank() } ?: "${t("House")} ${b.house}"

private fun birdRecordTitle(type: String, layer: Boolean): String = when (type) {
    "EGGS" -> t("Eggs")
    "FEED" -> t("Feed")
    "WATER" -> t("Water")
    "MORTALITY" -> t("Dead chicks")
    "WEIGHT" -> t("Chick weight")
    "TEMPERATURE" -> t("Temperature")
    else -> type
}

private fun birdIcon(type: String): String = when (type) {
    "EGGS" -> "🥚"
    "FEED" -> "🌾"
    "WATER" -> "💧"
    "MORTALITY" -> "✝"
    "WEIGHT" -> "⚖"
    else -> "🌡"
}

// ---------- B1 / L1 Home ----------

private fun LazyListScope.birdHome(
    d: BirdData,
    farm: FarmDto,
    layer: Boolean,
    active: List<rw.mworozi.mobile.net.BatchDto>,
    today: String,
    tasks: List<PigNotice>,
    onRecord: () -> Unit,
    onTask: (String?) -> Unit,
    onEggs: () -> Unit,
) {
    item { VerifiedLine(farm.approved) }
    item { BigButton("＋  " + t("Add record"), onClick = onRecord) }
    item {
        val deadToday = d.records.filter { it.type == "MORTALITY" && it.recordedOn == today }.sumOf { (it.quantity ?: 0.0).toInt() }
        val live = active.sumOf { it.currentChicks }
        PigSection(t("Summary")) {
            if (layer) {
                val eggsToday = d.eggs?.days?.firstOrNull { it.date == today }?.collected
                    ?: d.records.filter { it.type == "EGGS" && it.recordedOn == today }.sumOf { (it.quantity ?: 0.0).toInt() }
                PigCards(
                    listOf(t("Flocks") to "${active.size}", t("Live chicks") to dashCount(live), t("Eggs today") to dashCount(eggsToday), t("Dead today") to "$deadToday"),
                    warnIndex = if (deadToday > 10) 3 else -1,
                )
                TextLink(t("Egg production") + " ›", onEggs)
            } else {
                val weights = active.mapNotNull { it.averageWeightKg }
                PigCards(
                    listOf(
                        t("Flocks") to "${active.size}",
                        t("Live chicks") to dashCount(live),
                        t("Dead today") to "$deadToday",
                        t("Average weight") to (weights.takeIf { it.isNotEmpty() }?.average()?.let { "${dashDecimal(it)} kg" } ?: "—"),
                    ),
                    warnIndex = if (deadToday > 15) 2 else -1,
                )
            }
        }
    }
    item {
        PigSection(t("To do today")) {
            if (tasks.isEmpty()) Text("✓ " + t("All today's records are done"), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1D6B3B))
            tasks.take(5).forEach { task -> TaskRow(task.title, task.tone) { onTask(task.kind) } }
        }
    }
}

// ---------- B2 / L2 My flocks ----------

private fun LazyListScope.birdFlocks(d: BirdData, layer: Boolean, onRecord: (String) -> Unit) {
    val batches = d.dashboard.batches.sortedByDescending { it.placedOn }
    if (batches.isEmpty()) item { DashMuted(t("No flock yet. Register the first placement of chicks.")) }
    batches.forEach { b ->
        val activeFlock = b.currentChicks > 0
        item {
            PigArticle(
                title = houseOf(b),
                id = b.code,
                badge = when {
                    !activeFlock -> t("Empty · ready")
                    layer && b.eggs > 0 -> t("Laying")
                    !layer && b.ageDays >= 35 -> t("Ready to sell")
                    b.ageDays < 14 -> t("Young chicks")
                    else -> t("Growing")
                },
                tone = when {
                    !activeFlock -> PigTone.MUTE
                    !layer && b.ageDays >= 35 -> PigTone.INFO
                    b.mortalityRate > 5 -> PigTone.WARN
                    else -> PigTone.OK
                },
                facts = listOfNotNull(
                    t("Placed") to "${dashCount(b.chicksPlaced)} · ${b.placedOn}",
                    t("Age") to if (activeFlock) "${b.ageDays} " + t("days") else "—",
                    t("Live now") to if (activeFlock) dashCount(b.currentChicks) else t("Sold"),
                    t("Died") to "${dashCount(b.mortality)} · ${dashDecimal(b.mortalityRate)}%",
                    b.averageWeightKg?.let { t("Average weight") to "${dashDecimal(it)} kg" },
                    if (layer) t("Eggs") to dashCount(b.eggs) else null,
                ),
                action = if (activeFlock) t("Add record") to { onRecord(b.id) } else null,
            )
        }
    }
}

// ---------- L4 Egg production ----------

private fun LazyListScope.birdEggs(d: BirdData, today: String, house: String?, onHouse: (String?) -> Unit, onAdd: () -> Unit) {
    val rows = d.eggs?.rows.orEmpty()
    val latest = rows.maxOfOrNull { it.date } ?: today
    val dayRows = rows.filter { it.date == latest }
    val houses = dayRows.mapNotNull { it.houseName ?: it.house?.let { h -> "${t("House")} $h" } }.distinct()
    item {
        Row(Modifier.fillMaxWidth().background(PigBg, RoundedCornerShape(11.dp)).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            (listOf<String?>(null) + houses).forEach { h ->
                val on = h == house
                Box(
                    Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(9.dp)).background(if (on) Color.White else Color(0xFFE4E4E7)).clickable { onHouse(h) },
                    contentAlignment = Alignment.Center,
                ) { Text(h ?: t("All"), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = PigInk, maxLines = 1) }
            }
        }
    }
    val shown = dayRows.filter { house == null || (it.houseName ?: "${t("House")} ${it.house}") == house }
    val collected = shown.sumOf { it.collected }
    val broken = shown.sumOf { it.broken }
    val rejected = shown.sumOf { it.rejected }
    val saleable = shown.sumOf { it.saleable }
    item {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                EggTile(t("Collected"), collected, Color.White, PigInk, Modifier.weight(1f))
                EggTile(t("Broken"), broken, Color(0xFFFCEBEA), Color(0xFFB42323), Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                EggTile(t("Rejected"), rejected, Color(0xFFFFF3D1), Color(0xFF7A4E00), Modifier.weight(1f))
                EggTile(t("For sale"), saleable, Color(0xFFE6F2EA), Color(0xFF1D6B3B), Modifier.weight(1f))
            }
        }
    }
    item {
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White).padding(14.dp)) {
            Text("${dashCount(saleable / 30)} " + t("trays") + (if (saleable % 30 > 0) " + ${saleable % 30} " + t("eggs") else "") + " " + t("for sale"), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = PigInk)
        }
    }
    item {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(t("Eggs collected") + " · $latest", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = PigInk)
            if (shown.isEmpty()) DashMuted(t("No eggs recorded yet today."))
            shown.forEach { r ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(r.houseName ?: "${t("House")} ${r.house ?: ""}", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = PigInk, modifier = Modifier.weight(1f))
                    Text(dashCount(r.collected), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = PigInk)
                }
            }
            BigButton("＋ " + t("Add eggs"), outlined = true, onClick = onAdd)
        }
    }
    val days = d.eggs?.days.orEmpty().sortedBy { it.date }.takeLast(7)
    if (days.isNotEmpty()) {
        item {
            PigSection(t("Eggs per day")) {
                val max = days.maxOf { it.collected }.coerceAtLeast(1)
                days.forEach { BarRow(it.date.takeLast(5), it.collected, max, warn = it.missing) }
            }
        }
    }
}

@Composable
private fun EggTile(label: String, value: Int, bg: Color, fg: Color, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(bg).padding(14.dp)) {
        Text(label, fontSize = 14.sp, color = PigMuted)
        androidx.compose.material3.Text(dashCount(value), fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = fg)
    }
}

// ---------- B3 / L3 Add record ----------

private fun LazyListScope.birdRecord(
    active: List<rw.mworozi.mobile.net.BatchDto>,
    layer: Boolean,
    flock: String?,
    onFlock: (String) -> Unit,
    kind: String?,
    onKind: (String?) -> Unit,
    doneToday: (String, String) -> Boolean,
    today: String,
    save: (rw.mworozi.mobile.net.NewRecordDto, String) -> Unit,
) {
    if (active.isEmpty()) {
        item { DashMuted(t("No flock on the farm now. Records start when chicks are placed.")) }
        return
    }
    val current = active.firstOrNull { it.id == flock } ?: active.first()
    item {
        Row(Modifier.fillMaxWidth().background(PigBg, RoundedCornerShape(11.dp)).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            active.forEach { b ->
                val on = b.id == current.id
                Box(
                    Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(9.dp)).background(if (on) Color.White else Color(0xFFE4E4E7)).clickable { onFlock(b.id) },
                    contentAlignment = Alignment.Center,
                ) { Text(houseOf(b), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = PigInk, maxLines = 1) }
            }
        }
    }
    val kinds = if (layer) listOf("EGGS", "FEED", "WATER", "MORTALITY", "TEMPERATURE", "WEIGHT") else listOf("FEED", "MORTALITY", "WEIGHT", "WATER")
    if (kind == null) {
        item { SubTitle(t("What do you want to record?")) }
        kinds.chunked(2).forEach { pair ->
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { k ->
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Color.White).clickable { onKind(k) }.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            androidx.compose.material3.Text(birdIcon(k), fontSize = 26.sp)
                            Text(birdRecordTitle(k, layer), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = PigInk)
                            if (doneToday(current.id, k)) Text("✓ " + t("done today"), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1D6B3B))
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        item { Text(t("Works without internet. Sends when you have signal."), fontSize = 13.sp, color = PigMuted) }
    } else {
        item { Text("‹ " + t("Back"), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = PigNavy, modifier = Modifier.clickable { onKind(null) }.padding(vertical = 4.dp)) }
        item { BirdForm(current, kind, layer, today, save) }
    }
}

@Composable
private fun BirdForm(b: rw.mworozi.mobile.net.BatchDto, kind: String, layer: Boolean, today: String, save: (rw.mworozi.mobile.net.NewRecordDto, String) -> Unit) {
    var a by remember(kind, b.id) { mutableStateOf("") }
    var c by remember(kind, b.id) { mutableStateOf("") }
    var e by remember(kind, b.id) { mutableStateOf("") }
    var choice by remember(kind, b.id) { mutableStateOf("") }
    var error by remember(kind, b.id) { mutableStateOf<String?>(null) }
    PigSection(birdRecordTitle(kind, layer) + " · ${houseOf(b)} · " + t("today")) {
        when (kind) {
            "EGGS" -> {
                Input(t("Eggs collected"), a, KeyboardType.Number, "e.g. 1050") { a = it }
                Input(t("Broken"), c, KeyboardType.Number, "e.g. 8") { c = it }
                Input(t("Rejected (dirty, small, soft)"), e, KeyboardType.Number, "e.g. 20") { e = it }
            }
            "FEED" -> {
                val feeds = if (layer) listOf("Layer feed", "Pre-layer", "Grower", "Chick feed") else listOf("Starter", "Grower", "Finisher")
                Picker(t("Feed type"), feeds.map { it to t(it) }, choice.ifEmpty { feeds.first() }) { choice = it }
                Input(t("Feed used (kg)"), a, KeyboardType.Decimal, if (layer) "e.g. 960" else "e.g. 580") { a = it }
            }
            "WATER" -> Input(t("Water used (litres)"), a, KeyboardType.Decimal, "e.g. 1900") { a = it }
            "MORTALITY" -> {
                Input(t("How many chicks died?"), a, KeyboardType.Number, "e.g. 3") { a = it }
                val causes = listOf("Not known", "Too hot or too cold", "Looked sick", "Crushed / piled up", "Pecked by others")
                Picker(t("Why?"), causes.map { it to t(it) }, choice.ifEmpty { causes.first() }) { choice = it }
            }
            "WEIGHT" -> {
                Input(t("Average weight (grams)"), a, KeyboardType.Number, "e.g. 2050") { a = it }
                Input(t("Chicks weighed"), c, KeyboardType.Number, "e.g. 50") { c = it }
            }
            else -> {
                Input(t("Temperature (°C)"), a, KeyboardType.Decimal, "e.g. 24") { a = it }
                val times = listOf("Morning", "Afternoon", "Evening")
                Picker(t("When?"), times.map { it to t(it) }, choice.ifEmpty { times.first() }) { choice = it }
            }
        }
        error?.let { Text(it, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFB42323)) }
        BigButton(t("Save")) {
            val number = a.replace(",", "").trim().toDoubleOrNull()
            fun whole(s: String) = s.replace(",", "").trim().takeIf { it.isNotEmpty() }?.toLongOrNull()
            error = null
            if (number == null || number < 0) { error = t("Enter a number, zero or more."); return@BigButton }
            val details: JsonObject? = when (kind) {
                "EGGS" -> buildJsonObject { whole(c)?.let { put("broken", it) }; whole(e)?.let { put("rejected", it) } }
                "FEED" -> buildJsonObject { put("feedType", choice.ifEmpty { if (layer) "Layer feed" else "Starter" }) }
                "MORTALITY" -> buildJsonObject { put("cause", choice.ifEmpty { "Not known" }) }
                "WEIGHT" -> {
                    val weighed = whole(c)
                    if (weighed == null || weighed <= 0) { error = t("Enter how many chicks were weighed (a whole number, more than zero)."); return@BigButton }
                    buildJsonObject { put("chicksWeighed", weighed) }
                }
                "TEMPERATURE" -> buildJsonObject { put("timeOfDay", choice.ifEmpty { "Morning" }) }
                else -> null
            }
            if ((kind == "EGGS" || kind == "MORTALITY") && number % 1.0 != 0.0) { error = t("Enter a whole number."); return@BigButton }
            // The prototype asks chick weight in grams; the server keeps kg.
            val quantity = if (kind == "WEIGHT") number / 1000.0 else number
            save(
                rw.mworozi.mobile.net.NewRecordDto(type = kind, batchId = b.id, recordedOn = today, quantity = quantity, details = details),
                "${birdRecordTitle(kind, layer)} · ${houseOf(b)}",
            )
        }
        Text(t("Works without internet. Sends when you have signal."), fontSize = 13.sp, color = PigMuted)
    }
}

// ---------- B4 / L5 Reports ----------

private fun LazyListScope.birdReports(d: BirdData, layer: Boolean) {
    val active = d.dashboard.batches.filter { it.currentChicks > 0 }
    item {
        PigCards(
            listOf(
                t("Live chicks") to dashCount(active.sumOf { it.currentChicks }),
                t("Died") to "${dashDecimal(d.dashboard.mortalityRate)}%",
                if (layer) t("Eggs in store") to dashCount(d.eggs?.stock ?: 0) else t("Average weight") to (active.mapNotNull { it.averageWeightKg }.takeIf { it.isNotEmpty() }?.average()?.let { "${dashDecimal(it)} kg" } ?: "—"),
                t("Feed used") to "${dashCount(active.sumOf { it.feedKg }.toInt())} kg",
            ),
            warnIndex = if (d.dashboard.mortalityRate > 5) 1 else -1,
        )
    }
    fun byDay(type: String) = d.records.filter { it.type == type }.groupBy { it.recordedOn }
        .mapValues { e -> e.value.sumOf { it.quantity ?: 0.0 } }.entries.sortedBy { it.key }.takeLast(7)
    item {
        val feed = byDay("FEED")
        PigSection(t("Feed per day (kg)")) {
            if (feed.isEmpty()) DashMuted(t("No feeding recorded yet."))
            val max = feed.maxOfOrNull { it.value }?.toInt()?.coerceAtLeast(1) ?: 1
            feed.forEach { (day, kg) -> BarRow(day.takeLast(5), kg.toInt(), max) }
        }
    }
    item {
        val deaths = byDay("MORTALITY")
        PigSection(t("Chicks dead per day")) {
            if (deaths.isEmpty()) DashMuted(t("No death recorded. Well done."))
            val max = deaths.maxOfOrNull { it.value }?.toInt()?.coerceAtLeast(1) ?: 1
            deaths.forEach { (day, n) -> BarRow(day.takeLast(5), n.toInt(), max, warn = n >= 10) }
        }
    }
    if (layer) {
        item {
            val days = d.eggs?.days.orEmpty().sortedBy { it.date }.takeLast(7)
            PigSection(t("Eggs per day")) {
                if (days.isEmpty()) DashMuted(t("No eggs recorded yet."))
                val max = days.maxOfOrNull { it.collected }?.coerceAtLeast(1) ?: 1
                days.forEach { BarRow(it.date.takeLast(5), it.collected, max) }
            }
        }
    } else {
        item {
            val weights = d.records.filter { it.type == "WEIGHT" }.sortedBy { it.recordedOn }.takeLast(7)
            PigSection(t("Chick weight (kg)")) {
                if (weights.isEmpty()) DashMuted(t("No weighing recorded yet."))
                val max = ((weights.maxOfOrNull { it.quantity ?: 0.0 } ?: 1.0) * 100).toInt().coerceAtLeast(1)
                weights.forEach { BarRow(it.recordedOn.takeLast(5), ((it.quantity ?: 0.0) * 100).toInt(), max) }
                if (weights.isNotEmpty()) DashMuted(t("Bars in hundredths of a kg."))
            }
        }
    }
    item {
        val sales = d.sales?.sales.orEmpty().sortedByDescending { it.soldOn }
        PigSection(if (layer) t("Egg sales") else t("Chicks sold"), "${sales.size}") {
            if (sales.isEmpty()) DashMuted(t("No sale recorded yet."))
            sales.take(5).forEach { s -> Text("${s.soldOn} · ${s.customer}" + (if (s.kg > 0) " · ${dashDecimal(s.kg)} kg" else ""), fontSize = 14.sp, color = PigInk) }
        }
    }
}

// ---------- B5 / L6 Alerts ----------

private fun birdAlerts(d: BirdData, today: String): List<PigNotice> = buildList {
    d.concerns.filter { !it.status.equals("RESOLVED", true) && !it.status.equals("CLOSED", true) }.forEach {
        add(PigNotice("c-${it.id}", it.noticedOn, "${it.concern} · ${it.houseName ?: "${t("House")} ${it.house ?: ""}"}", "${it.birdsAffected} " + t("birds affected"), PigTone.BAD, null))
    }
    d.schedules.forEach { s ->
        s.doses.filter { it.givenOn == null && it.due.isNotBlank() && it.due < today }.forEach { dose ->
            add(PigNotice("v-${s.batchId}-${dose.key}", dose.due, t("Vaccine is late") + " · ${dose.name}", s.houseName ?: "${t("House")} ${s.house ?: ""}", PigTone.WARN, null))
        }
    }
    d.dashboard.batches.filter { it.currentChicks > 0 && it.mortalityRate > 5 }.forEach {
        add(PigNotice("m-${it.id}", today, t("Too many chicks died") + " · ${houseOf(it)}", "${dashDecimal(it.mortalityRate)}% · " + t("ask your vet"), PigTone.BAD, null))
    }
    d.feed?.stocks.orEmpty().filter { it.low }.forEach {
        add(PigNotice("f-${it.feedType}", today, t("Feed is running low") + " · ${it.feedType}", "${it.daysLeft ?: 0} " + t("days left"), PigTone.WARN, null))
    }
}.sortedByDescending { it.date }

// ---------- B7 / L8 More ----------

private fun LazyListScope.birdMore(
    farm: FarmDto,
    layer: Boolean,
    alerts: Int,
    pending: Int,
    fromCache: Boolean,
    loading: Boolean,
    d: BirdData,
    go: (BirdScreen) -> Unit,
    onSync: () -> Unit,
    onReports: () -> Unit,
    onVet: () -> Unit,
) {
    item {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White)) {
            buildList {
                add(Triple(t("Alerts"), alerts) { go(BirdScreen.ALERTS) })
                if (layer) add(Triple(t("Egg production"), 0) { go(BirdScreen.EGGS) })
                add(Triple(t("Government support"), 0) { go(BirdScreen.PROGRAMMES) })
                add(Triple(t("Monthly reports"), 0) { onReports() })
                add(Triple(t("Request a vet"), 0) { onVet() })
            }.forEachIndexed { i, (label, count, action) ->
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
    d.feed?.stocks?.takeIf { it.isNotEmpty() }?.let { stocks ->
        item {
            PigSection(t("Feed in store")) {
                stocks.forEach { s -> Text("${s.feedType}: ${dashDecimal(s.stockKg)} kg" + (s.daysLeft?.let { " · $it " + t("days left") } ?: ""), fontSize = 14.sp, color = if (s.low) Color(0xFFB42323) else PigInk) }
            }
        }
    }
    item {
        PigSection(t("My farm")) {
            Text(listOfNotNull(farm.name, farm.code, farm.association).joinToString(" · "), fontSize = 14.sp, color = PigInk)
            Text(if (farm.approved) "✓ " + t("Verified") else t("Waiting for approval"), fontSize = 13.sp, color = PigMuted)
        }
    }
    item { SyncRow(pending, fromCache, loading, onSync) }
}

// ---------- the parts the poultry app shares with the pig app ----------

@Composable
private fun FarmAppHeader(title: String, subtitle: String, alerts: Int, onBell: () -> Unit, onBack: (() -> Unit)?) {
    Column(Modifier.fillMaxWidth().background(PigNavy)) {
        Row(Modifier.fillMaxWidth().height(4.dp)) {
            Box(Modifier.weight(2f).fillMaxHeight().background(Color(0xFF02A1E3)))
            Box(Modifier.weight(1f).fillMaxHeight().background(Color(0xFFFAD201)))
            Box(Modifier.weight(1f).fillMaxHeight().background(Color(0xFF20603D)))
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            onBack?.let { Text("‹", fontSize = 30.sp, color = Color.White, modifier = Modifier.clickable(onClick = it).padding(end = 10.dp)) }
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                Text(subtitle, fontSize = 13.sp, color = Color(0xFFC9D6E6))
            }
            Box(
                Modifier.clip(RoundedCornerShape(8.dp)).border(BorderStroke(1.dp, Color(0xFF8FA9C7)), RoundedCornerShape(8.dp))
                    .clickable { Lang.select(if (Lang.code == "rw") "en" else "rw") }.padding(horizontal = 12.dp, vertical = 10.dp),
            ) { androidx.compose.material3.Text(if (Lang.code == "rw") "RW" else "EN", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White) }
            Spacer(Modifier.width(8.dp))
            Box(Modifier.clip(CircleShape).clickable(onClick = onBell).padding(6.dp)) {
                PigIcon("bell", Color.White, Modifier.size(26.dp))
                if (alerts > 0) {
                    Box(Modifier.align(Alignment.TopEnd).size(18.dp).background(Color(0xFFFAD201), CircleShape), contentAlignment = Alignment.Center) {
                        androidx.compose.material3.Text("$alerts", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = PigInk)
                    }
                }
            }
        }
    }
}

@Composable
private fun FarmAppNav(items: List<Triple<String, String, String>>, current: String, onSelect: (String) -> Unit) {
    Box(Modifier.fillMaxWidth().height(1.dp).background(PigLine))
    Row(Modifier.fillMaxWidth().background(Color.White).padding(vertical = 6.dp)) {
        items.forEach { (key, icon, label) ->
            val on = key == current
            Column(Modifier.weight(1f).clickable { onSelect(key) }, horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.clip(RoundedCornerShape(16.dp)).background(if (on) Color(0xFFE5ECF4) else Color.Transparent).padding(horizontal = 16.dp, vertical = 3.dp)) {
                    PigIcon(icon, if (on) PigNavy else PigMuted, Modifier.size(24.dp))
                }
                androidx.compose.material3.Text(label, fontSize = 12.sp, fontWeight = if (on) FontWeight.ExtraBold else FontWeight.SemiBold, color = if (on) PigNavy else PigMuted)
            }
        }
    }
}

@Composable
private fun VerifiedLine(approved: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(20.dp).border(BorderStroke(2.dp, Color(0xFF1D6B3B)), CircleShape), contentAlignment = Alignment.Center) {
            androidx.compose.material3.Text(if (approved) "✓" else "◷", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1D6B3B))
        }
        Text(if (approved) t("Farm registered and verified") else t("Waiting for approval"), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1D6B3B))
    }
}

@Composable
private fun TaskRow(title: String, tone: PigTone, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White).clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Dot(if (tone == PigTone.INFO) "◷" else "+", tone)
        Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = PigInk, modifier = Modifier.weight(1f))
        Text("›", fontSize = 20.sp, color = PigMuted)
    }
}

@Composable
private fun TextLink(text: String, onClick: () -> Unit) {
    Text(text, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = PigNavy, modifier = Modifier.clickable(onClick = onClick).padding(vertical = 4.dp))
}

@Composable
private fun SyncRow(pending: Int, fromCache: Boolean, loading: Boolean, onSync: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White).clickable(enabled = !loading, onClick = onSync).padding(16.dp),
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

/** Today's date in Kigali (UTC+2), YYYY-MM-DD, from the phone's clock. */
private fun kigaliToday(): String {
    val days = (rw.mworozi.mobile.platform.currentTimestampMillis() + 2 * 3_600_000L).floorDiv(86_400_000L)
    val z = days + 719_468
    val era = z.floorDiv(146_097L)
    val doe = z - era * 146_097
    val yoe = (doe - doe / 1_460 + doe / 36_524 - doe / 146_096) / 365
    val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
    val mp = (5 * doy + 2) / 153
    val d = (doy - (153 * mp + 2) / 5 + 1).toInt()
    val m = (if (mp < 10) mp + 3 else mp - 9).toInt()
    val y = (yoe + era * 400 + if (m <= 2) 1 else 0).toInt()
    return "${y.toString().padStart(4, '0')}-${m.toString().padStart(2, '0')}-${d.toString().padStart(2, '0')}"
}
