package id.allonline.prematch

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.lightColorScheme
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            PreMatchTheme { SelectorScreen() }
        }
    }
}

private val Teal = Color(0xFF00695C)
private val Good = Color(0xFF2E7D32)
private val Even = Color(0xFFB26A00)
private val Bad = Color(0xFFC62828)

@Composable
fun PreMatchTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Teal,
            primaryContainer = Color(0xFFB2DFDB),
            onPrimaryContainer = Color(0xFF00201C),
            secondary = Color(0xFFEF6C00),
            background = Color(0xFFF1F5F4),
            surface = Color.White
        ),
        content = content
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectorScreen(vm: SelectorViewModel = viewModel()) {
    val s = vm.state
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(s.message) {
        s.message?.let {
            snackbar.showSnackbar(it)
            vm.consumeMessage()
        }
    }
    val games = remember(s.opponents) { vm.gameList() }
    val visible = remember(s) { filterOpponents(s) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { TopAppBar(title = { Text("AllOnline Pre-Match Selector") }) },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { pad ->
        LazyColumn(
            modifier = Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { ActivationCard(s, vm) }
            item { StatusCard(s, vm) }
            item { SyncCard(s, vm) }
            item { ProfileCard(s, vm) }
            item { GameFilterCard(s, games, vm) }
            item { CriteriaCard(s, vm) }
            item {
                Button(onClick = { vm.autoPick() }, modifier = Modifier.fillMaxWidth()) {
                    Text("Pilih Otomatis (Bot / Skill & Level di Bawah Saya)")
                }
            }
            item { AddOpponentCard(games, vm) }
            item {
                Text(
                    "Kandidat lawan / bot (${visible.size})",
                    style = MaterialTheme.typography.titleMedium
                )
            }
            if (visible.isEmpty()) {
                item { Text("Tidak ada kandidat. Longgarkan filter atau tambah lawan/bot baru.") }
            }
            items(visible, key = { it.id }) { OpponentCard(it, s, vm) }
            item { HistoryCard(s) }
        }
    }
}

@Composable
fun SectionCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content
        )
    }
}

@Composable
fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun ActivationCard(s: SelectorState, vm: SelectorViewModel) {
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "Aktifkan Mode Sebelum Main Online",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    "Nyalakan sebelum membuka game, lalu kunci lawan/bot pilihan Anda.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Switch(
                checked = s.profile.preMatchActive,
                onCheckedChange = { vm.setPreMatchActive(it) }
            )
        }
    }
}

@Composable
fun StatusCard(s: SelectorState, vm: SelectorViewModel) {
    val p = s.profile
    SectionCard {
        Text("Pre-Match Status", style = MaterialTheme.typography.titleMedium)
        Text("Mode: ${if (p.preMatchActive) "AKTIF" else "Nonaktif"}")
        Text(
            "Profil Anda: playerLevel ${p.playerLevel}, playerSkillScore ${p.playerSkillScore}, " +
                "playerTier ${p.playerTier.label}"
        )
        val locked = s.lockedOpponent
        if (locked == null) {
            Text("Lawan terkunci: belum ada")
        } else {
            Text("Lawan terkunci: ${locked.name} (${locked.gameTitle})")
            Text(
                "${if (locked.isBot) "Bot" else "Pemain"}, level ${locked.level}, " +
                    "skill ${locked.skillScore}, tier ${locked.tier.label}"
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { vm.logMatch("Menang") }, modifier = Modifier.weight(1f)) { Text("Menang") }
                Button(onClick = { vm.logMatch("Kalah") }, modifier = Modifier.weight(1f)) { Text("Kalah") }
                OutlinedButton(onClick = { vm.unlock() }, modifier = Modifier.weight(1f)) { Text("Lepas") }
            }
        }
        Text(
            "Aplikasi pendamping: tidak terhubung ke server atau matchmaking game mana pun. " +
                "Pilihan hanya tersimpan di aplikasi ini sebagai acuan Anda.",
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
fun SyncCard(s: SelectorState, vm: SelectorViewModel) {
    var code by rememberSaveable { mutableStateOf(s.syncCode) }
    SectionCard {
        Text("Sinkronisasi Cloud", style = MaterialTheme.typography.titleMedium)
        Text(
            if (s.cloud) "Status: Cloud (Firestore)" else "Status: Lokal / demo",
            color = if (s.cloud) Good else Even
        )
        OutlinedTextField(
            value = code,
            onValueChange = { code = it },
            label = { Text("Kode sinkron (sama dengan di web)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Button(onClick = { vm.connect(code) }, modifier = Modifier.fillMaxWidth()) {
            Text("Hubungkan")
        }
        Text(s.syncNote, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun ProfileCard(s: SelectorState, vm: SelectorViewModel) {
    val p = s.profile
    SectionCard {
        Text("Profil Saya", style = MaterialTheme.typography.titleMedium)
        Text("Level Saya: ${p.playerLevel}")
        Slider(
            value = p.playerLevel.toFloat(),
            onValueChange = { vm.setPlayerLevel(it.roundToInt()) },
            onValueChangeFinished = { vm.commitProfile() },
            valueRange = 1f..100f
        )
        Text("Skor Skill Saya: ${p.playerSkillScore} (tier ${p.playerTier.label})")
        Slider(
            value = p.playerSkillScore.toFloat(),
            onValueChange = { vm.setPlayerSkill(it.roundToInt()) },
            onValueChangeFinished = { vm.commitProfile() },
            valueRange = 1f..100f
        )
    }
}

@Composable
fun GameFilterCard(s: SelectorState, games: List<String>, vm: SelectorViewModel) {
    SectionCard {
        Text("Game Online", style = MaterialTheme.typography.titleMedium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(games) { g ->
                FilterChip(
                    selected = s.selectedGame == g,
                    onClick = { vm.selectGame(g) },
                    label = { Text(g) }
                )
            }
        }
    }
}

@Composable
fun CriteriaCard(s: SelectorState, vm: SelectorViewModel) {
    SectionCard {
        Text("Kriteria Lawan", style = MaterialTheme.typography.titleMedium)
        SwitchRow("Bot saja", s.onlyBots) { vm.setOnlyBots(it) }
        SwitchRow("Skill di bawah saya", s.skillBelowMe) { vm.setSkillBelow(it) }
        SwitchRow("Level di bawah saya", s.levelBelowMe) { vm.setLevelBelow(it) }
        SwitchRow("Pemain baru main", s.newPlayerOnly) { vm.setNewPlayerOnly(it) }
        Text("Level maksimal lawan: ${s.maxLevel}")
        Slider(
            value = s.maxLevel.toFloat(),
            onValueChange = { vm.setMaxLevel(it.roundToInt()) },
            valueRange = 1f..100f
        )
        Text("Tier / rank (kosong = semua)")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(Tier.values().toList()) { t ->
                FilterChip(
                    selected = t in s.tierFilter,
                    onClick = { vm.toggleTier(t) },
                    label = { Text(t.label) }
                )
            }
        }
        TextButton(onClick = { vm.resetFilters() }) { Text("Reset filter") }
    }
}

@Composable
fun AddOpponentCard(games: List<String>, vm: SelectorViewModel) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var game by rememberSaveable { mutableStateOf("") }
    var genre by rememberSaveable { mutableStateOf(Genres.list.first()) }
    var isBot by rememberSaveable { mutableStateOf(false) }
    var isNew by rememberSaveable { mutableStateOf(false) }
    var level by rememberSaveable { mutableStateOf(20) }
    var skill by rememberSaveable { mutableStateOf(20) }
    var notes by rememberSaveable { mutableStateOf("") }

    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Tambah / Catat Lawan atau Bot",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = { expanded = !expanded }) {
                Text(if (expanded) "Tutup" else "Buka")
            }
        }
        if (expanded) {
            OutlinedTextField(
                value = name, onValueChange = { name = it },
                label = { Text("Nama lawan / bot") },
                singleLine = true, modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = game, onValueChange = { game = it },
                label = { Text("Game online (pilih atau ketik)") },
                singleLine = true, modifier = Modifier.fillMaxWidth()
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(games.filter { it != Genres.ALL }) { g ->
                    AssistChip(
                        onClick = {
                            game = g
                            vm.genreOf(g)?.let { genre = it }
                        },
                        label = { Text(g) }
                    )
                }
            }
            Text("Genre online")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(Genres.list) { g ->
                    FilterChip(
                        selected = genre == g,
                        onClick = { genre = g },
                        label = { Text(g) }
                    )
                }
            }
            SwitchRow("Bot", isBot) { isBot = it }
            SwitchRow("Pemain baru main", isNew) { isNew = it }
            Text("Level: $level")
            Slider(
                value = level.toFloat(),
                onValueChange = { level = it.roundToInt() },
                valueRange = 1f..100f
            )
            Text("Skill: $skill (tier otomatis ${tierForSkill(skill).label})")
            Slider(
                value = skill.toFloat(),
                onValueChange = { skill = it.roundToInt() },
                valueRange = 1f..100f
            )
            OutlinedTextField(
                value = notes, onValueChange = { notes = it },
                label = { Text("Catatan (opsional)") },
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    if (vm.addOpponent(name, game, genre, isBot, isNew, level, skill, notes)) {
                        name = ""
                        game = ""
                        notes = ""
                        isBot = false
                        isNew = false
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Tambah ke Daftar") }
        }
    }
}

@Composable
fun Badge(text: String, color: Color) {
    Surface(shape = RoundedCornerShape(8.dp), color = color) {
        Text(
            text,
            color = Color.White,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}

private fun colorFor(c: Comparison): Color = when (c) {
    Comparison.LOWER -> Good
    Comparison.EQUAL -> Even
    Comparison.HIGHER -> Bad
}

@Composable
fun OpponentCard(o: Opponent, s: SelectorState, vm: SelectorViewModel) {
    val locked = s.profile.lockedId == o.id
    val skillCmp = compareTo(o.skillScore, s.profile.playerSkillScore)
    val levelCmp = compareTo(o.level, s.profile.playerLevel)
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (locked) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surface
        )
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    o.name,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (o.isBot) Badge("Bot", Teal)
                if (o.isNewPlayer) Badge("Baru main", Color(0xFFEF6C00))
            }
            Text("${o.gameTitle} - ${o.onlineGenre}", style = MaterialTheme.typography.bodySmall)
            Text("Tier ${o.tier.label}")
            Text("Level ${o.level}: ${levelCmp.label}", color = colorFor(levelCmp))
            Text("Skill ${o.skillScore}: ${skillCmp.label}", color = colorFor(skillCmp))
            if (o.notes.isNotBlank()) {
                Text("Catatan: ${o.notes}", style = MaterialTheme.typography.bodySmall)
            }
            if (locked) {
                OutlinedButton(onClick = { vm.unlock() }) { Text("Terkunci - Lepas") }
            } else {
                Button(onClick = { vm.lock(o.id) }) { Text("Kunci Lawan Ini") }
            }
        }
    }
}

@Composable
fun HistoryCard(s: SelectorState) {
    val fmt = remember { SimpleDateFormat("dd MMM HH:mm", Locale("id", "ID")) }
    SectionCard {
        Text("Riwayat Pertandingan", style = MaterialTheme.typography.titleMedium)
        if (s.matches.isEmpty()) {
            Text("Belum ada catatan. Kunci lawan, main, lalu catat hasilnya.")
        }
        s.matches.take(10).forEach { m ->
            Text(
                "${m.result} vs ${m.opponentName} (${m.gameTitle}) - ${fmt.format(Date(m.createdAt))}",
                color = if (m.result == "Menang") Good else Bad
            )
        }
    }
}
