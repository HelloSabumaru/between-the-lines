package com.betweenthelines

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betweenthelines.game.Match
import kotlin.math.abs
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    private val room by viewModels<NearbyRoom>()

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            val wanted = room.permissionsFor ?: return@registerForActivityResult
            if (missingPermissions().isEmpty()) room.start(wanted) else room.permissionsDenied()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val inRoom = room.mode != RoomMode.HOME
            LaunchedEffect(inRoom) {
                if (inRoom) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
            MaterialTheme(colorScheme = GameColors) {
                GameScreen(room, ::enterRoom, ::openNearbySettings)
            }
        }
    }

    private fun enterRoom(mode: RoomMode) {
        if (Match.cleanName(room.nickname).isBlank()) return
        val missing = missingPermissions()
        if (missing.isEmpty()) {
            room.start(mode)
        } else {
            room.permissionsFor = mode
            // Android 12+ needs both location permissions in the same request for precise access.
            permissionLauncher.launch(NearbyRoom.requiredPermissions())
        }
    }

    private fun missingPermissions() = NearbyRoom.requiredPermissions().filter {
        checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED
    }

    private fun openNearbySettings(target: NearbySettings) {
        val intent = if (target == NearbySettings.LOCATION) {
            Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
        } else {
            val settingsPackage = if (target == NearbySettings.GAME) packageName else "com.google.android.gms"
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", settingsPackage, null))
        }
        startActivity(intent)
    }
}

private val Ink = Color(0xFF171825)
private val Card = Color(0xFF232437)
private val Lilac = Color(0xFFC5AEFF)
private val Apricot = Color(0xFFFFCF88)
private val Cloud = Color(0xFFF9F3FF)
private val Mist = Color(0xFFCBC5DD)
private val GameColors = darkColorScheme(
    primary = Lilac, onPrimary = Ink, secondary = Apricot, onSecondary = Ink,
    background = Ink, onBackground = Cloud, surface = Card, onSurface = Cloud,
    onSurfaceVariant = Mist, outline = Color(0xFF858099)
)

@Composable
private fun GameScreen(room: NearbyRoom, start: (RoomMode) -> Unit, settings: (NearbySettings) -> Unit) {
    var confirmLeave by rememberSaveable { mutableStateOf(false) }
    val view = room.snapshot
    fun leave() {
        if (view != null && view.phase() in setOf(Match.Phase.CLUE, Match.Phase.GUESS, Match.Phase.REVEAL)) {
            confirmLeave = true
        } else {
            room.leave()
        }
    }

    BackHandler(room.mode != RoomMode.HOME) { leave() }
    Surface(color = Ink, modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier.fillMaxSize().safeDrawingPadding().imePadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            val scroll = rememberScrollState()
            LaunchedEffect(room.mode, view?.phase(), view?.round()) { scroll.scrollTo(0) }
            Column(
                modifier = Modifier.widthIn(max = 540.dp).fillMaxWidth().verticalScroll(scroll)
                    .padding(horizontal = 24.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                if (room.mode != RoomMode.HOME) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Between the Lines", fontWeight = FontWeight.SemiBold)
                        TextButton(onClick = ::leave) { Text("Leave") }
                    }
                    HorizontalDivider(color = Color(0xFF3F3C54))
                }

                room.message?.let { Status(it) }
                room.settingsTarget?.let { target ->
                    OutlinedButton(onClick = { settings(target) }) { Text(target.label) }
                }

                when {
                    room.mode == RoomMode.HOME -> Home(room, start)
                    room.mode == RoomMode.LOCAL && view == null -> LocalSetup(room)
                    view == null -> Discover(room)
                    view.phase() == Match.Phase.LOBBY -> Lobby(room, view)
                    view.phase() == Match.Phase.RESULTS -> Results(room, view)
                    else -> Round(room, view)
                }
            }
        }
    }

    val pending = room.pairing
    if (pending?.digits != null && !pending.accepted) {
        AlertDialog(
            onDismissRequest = { room.answerPairing(false) },
            title = { Text("Pair with ${pending.name}?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(pending.digits, color = Lilac, style = MaterialTheme.typography.headlineLarge)
                    Text("Check that the code matches on both phones.")
                }
            },
            confirmButton = {
                Button(onClick = { room.answerPairing(true) }) { Text("Codes match") }
            },
            dismissButton = {
                TextButton(onClick = { room.answerPairing(false) }) { Text("Decline") }
            }
        )
    }

    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text("Leave the match?") },
            text = { Text("The current match will end for everyone.") },
            confirmButton = {
                Button(onClick = {
                    confirmLeave = false
                    room.leave()
                }) { Text("Leave match") }
            },
            dismissButton = {
                TextButton(onClick = { confirmLeave = false }) { Text("Keep playing") }
            }
        )
    }
}

@Composable
private fun Home(room: NearbyRoom, start: (RoomMode) -> Unit) {
    Spacer(Modifier.height(20.dp))
    Headline("Between the\nLines")
    PositionTrack(target = 63)
    Text(
        "Give a clue. Guess where it lands.",
        style = MaterialTheme.typography.titleLarge,
        color = Mist
    )
    Text(
        "Play with 2–6 people on one phone or on nearby phones.",
        style = MaterialTheme.typography.bodyLarge,
        color = Mist
    )
    Primary("Play on one phone", onClick = room::openLocal)
    Spacer(Modifier.height(6.dp))
    OutlinedTextField(
        value = room.nickname,
        onValueChange = room::editName,
        label = { Text("Your nickname for nearby play") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
        modifier = Modifier.fillMaxWidth()
    )
    val named = Match.cleanName(room.nickname).isNotBlank()
    OutlinedButton(
        onClick = { start(RoomMode.HOST) },
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        enabled = named
    ) { Text("Host a room") }
    OutlinedButton(
        onClick = { start(RoomMode.JOIN) },
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        enabled = named
    ) { Text("Find a nearby room") }
}

@Composable
private fun LocalSetup(room: NearbyRoom) {
    var players by rememberSaveable { mutableIntStateOf(2) }
    Headline("Play on one phone")
    Text("Sit in turn order and pass the phone when prompted.", color = Mist)
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedButton(
            onClick = { players-- },
            enabled = players > 2,
            modifier = Modifier.semantics { contentDescription = "Remove a player" }
        ) { Text("−") }
        Text("$players players", style = MaterialTheme.typography.titleLarge)
        OutlinedButton(
            onClick = { players++ },
            enabled = players < Match.MAX_PLAYERS,
            modifier = Modifier.semantics { contentDescription = "Add a player" }
        ) { Text("+") }
    }
    Primary("Start match") { room.startLocal(players) }
}

@Composable
private fun Discover(room: NearbyRoom) {
    val pending = room.pairing
    Headline("Nearby rooms")
    if (pending != null && (pending.accepted || pending.digits == null)) {
        Status("Connecting…")
    } else if (room.hosts.isEmpty() && room.searching) {
        Text("Looking for rooms… Ask a friend to host and keep Bluetooth and Wi-Fi on.", color = Mist)
    } else if (!room.searching && room.message == null) {
        Text("Waiting for the host to send the lobby…", color = Mist)
    }
    room.hosts.forEach { host ->
        OutlinedButton(
            onClick = { room.selectHost(host) },
            enabled = room.pairing == null,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
        ) { Text("${host.name}’s room") }
    }
    if (room.pairing == null && room.hosts.isEmpty() && (room.searching || room.message != null)) {
        TextButton(onClick = room::retrySearch) { Text("Search again") }
    }
}

@Composable
private fun Lobby(room: NearbyRoom, view: Match.Snapshot) {
    Headline("The lobby")
    Text("${view.players().size} of ${Match.MAX_PLAYERS} players", color = Mist)
    view.notice()?.let { Status(it) }
    Panel {
        view.players().forEachIndexed { index, player ->
            if (index > 0) HorizontalDivider(color = Color(0xFF3F3C54))
            val suffix = buildList {
                if (player.id() == Match.HOST_ID) add("Host")
                if (player.id() == view.viewerId()) add("You")
            }.joinToString(" · ")
            Text(
                text = if (suffix.isBlank()) player.name() else "${player.name()} · $suffix",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(vertical = 5.dp)
            )
        }
    }
    if (view.viewerId() == Match.HOST_ID) {
        if (room.pairing?.accepted == true) Status("Waiting for pairing to finish…")
        if (room.advertisingFailed) {
            TextButton(onClick = room::retryAdvertising) { Text("Retry opening the room") }
        }
        Text("Ask friends to choose Find a nearby room on their phones.", color = Mist)
        Primary("Start match", view.players().size >= 2 && room.pairing == null) {
            room.move(Match.Action.START)
        }
    } else {
        Text("Waiting for the host to start the match.", color = Mist)
    }
}

@Composable
private fun Round(room: NearbyRoom, view: Match.Snapshot) {
    val prompt = view.prompt() ?: return
    val onePhone = room.mode == RoomMode.LOCAL
    val isGiver = view.viewerId() == view.giverId()
    val isGuesser = view.viewerId() == view.guesserId()
    val giver = view.players().firstOrNull { it.id() == view.giverId() }?.name().orEmpty()
    val guesser = view.players().firstOrNull { it.id() == view.guesserId() }?.name().orEmpty()
    val revealed = view.phase() == Match.Phase.REVEAL
    var guess by rememberSaveable(view.round(), view.giverId()) { mutableIntStateOf(50) }

    Text(
        "Round ${view.round()} / ${view.totalRounds()}   ·   ${view.score()} points",
        color = Lilac,
        fontWeight = FontWeight.SemiBold
    )
    if (onePhone && view.phase() == Match.Phase.CLUE && !isGiver) {
        Headline("Pass to $giver")
        Text("Only the clue giver should look at the screen when the target appears.", color = Mist)
        Primary("Show secret target", onClick = room::showLocalClue)
        return
    }
    Headline(
        when (view.phase()) {
            Match.Phase.CLUE -> if (isGiver) "Give a clue" else "Listen for the clue"
            Match.Phase.GUESS -> if (isGuesser) "Place your guess" else "Discuss the clue"
            Match.Phase.REVEAL -> when (view.points()) {
                1 -> "1 point"
                else -> "${view.points()} points"
            }
            else -> ""
        }
    )
    Panel {
        SpectrumLabels(prompt.left(), prompt.right())
        if (view.phase() == Match.Phase.GUESS && isGuesser) {
            Slider(
                value = guess.toFloat(),
                onValueChange = { guess = it.roundToInt() },
                valueRange = 0f..100f,
                enabled = !room.sendingMove,
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Guess position" }
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = { guess = (guess - 1).coerceAtLeast(0) },
                    enabled = guess > 0 && !room.sendingMove,
                    modifier = Modifier.semantics { contentDescription = "Decrease guess by one" }
                ) { Text("−") }
                Text("$guess / 100", fontWeight = FontWeight.Bold)
                TextButton(
                    onClick = { guess = (guess + 1).coerceAtMost(100) },
                    enabled = guess < 100 && !room.sendingMove,
                    modifier = Modifier.semantics { contentDescription = "Increase guess by one" }
                ) { Text("+") }
            }
        } else {
            PositionTrack(view.target(), view.guess())
            val target = view.target()
            if (target != null) {
                Text(if (revealed) "Target $target" else "Secret target $target / 100", color = Apricot)
            }
            val lockedGuess = view.guess()
            if (lockedGuess != null && target != null) {
                Text("Guess $lockedGuess", color = Lilac)
                val distance = abs(lockedGuess - target)
                Text(if (distance == 1) "1 position apart" else "$distance positions apart", color = Mist)
            }
        }
    }

    when (view.phase()) {
        Match.Phase.CLUE -> if (isGiver) {
            val instruction = if (onePhone) {
                "Say your clue, hide the target, then pass the phone to $guesser."
            } else {
                "Say a clue that fits the marked spot, then pass the turn to $guesser."
            }
            Text(instruction, color = Mist)
            val label = if (onePhone) "Hide target and pass" else "Clue given"
            Primary(label, !room.sendingMove) { room.move(Match.Action.CLUE_GIVEN) }
        } else {
            Text("$giver is choosing a clue.", color = Mist)
        }
        Match.Phase.GUESS -> if (isGuesser) {
            if (onePhone) Text("$guesser, place the group’s guess.", color = Mist)
            else Text("Move the marker to where the clue fits. Lock the group’s guess when you agree.", color = Mist)
            Primary("Lock guess", !room.sendingMove) { room.move(Match.Action.LOCK_GUESS, guess) }
        } else {
            Text("$guesser will place and lock the group’s guess.", color = Mist)
        }
        Match.Phase.REVEAL -> if (onePhone || view.viewerId() == Match.HOST_ID) {
            val label = if (view.round() == view.totalRounds()) "See final score" else "Next round"
            Primary(label) { room.move(Match.Action.NEXT) }
        } else {
            Text("Waiting for the host to continue.", color = Mist)
        }
        else -> Unit
    }
}

@Composable
private fun Results(room: NearbyRoom, view: Match.Snapshot) {
    Headline("Final score")
    Panel {
        Text(
            "${view.score()} / ${view.totalRounds() * 3}",
            color = Apricot,
            style = MaterialTheme.typography.displayMedium,
            fontFamily = FontFamily.Serif
        )
        Text("${view.totalRounds()} rounds with ${view.players().size} players", color = Mist)
    }
    if (room.mode == RoomMode.LOCAL || view.viewerId() == Match.HOST_ID) {
        Primary("Play again") { room.move(Match.Action.START) }
    } else {
        Text("The host can start a rematch.", color = Mist)
    }
}

@Composable
private fun SpectrumLabels(left: String, right: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        Text(left, Modifier.weight(1f), color = Lilac, fontWeight = FontWeight.SemiBold)
        Text(right, Modifier.weight(1f), color = Apricot, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End)
    }
}

@Composable
private fun PositionTrack(target: Int?, guess: Int? = null) {
    Canvas(Modifier.fillMaxWidth().height(50.dp)) {
        val edge = 9.dp.toPx()
        val trackWidth = size.width - edge * 2
        val center = size.height / 2f
        val bar = 8.dp.toPx()
        val rtl = layoutDirection == LayoutDirection.Rtl
        fun offset(position: Int): Float {
            val fromLeft = if (rtl) 100 - position else position
            return edge + fromLeft * trackWidth / 100f
        }
        if (trackWidth <= 0f) return@Canvas
        val colors = listOf(Lilac, Color(0xFFDB8EA9), Apricot)
        drawRoundRect(
            brush = Brush.horizontalGradient(if (rtl) colors.reversed() else colors),
            topLeft = Offset(edge, center - bar / 2),
            size = Size(trackWidth, bar),
            cornerRadius = CornerRadius(bar / 2f)
        )
        if (target != null) {
            val x = offset(target)
            drawLine(Apricot, Offset(x, center - 17.dp.toPx()), Offset(x, center + 17.dp.toPx()), 2.dp.toPx())
            drawCircle(Apricot, radius = 8.dp.toPx(), center = Offset(x, center))
        }
        if (guess != null) {
            val point = Offset(offset(guess), center)
            drawCircle(Ink, radius = 6.dp.toPx(), center = point)
            drawCircle(Lilac, radius = 4.dp.toPx(), center = point)
        }
    }
}

@Composable
private fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().background(Card, RoundedCornerShape(22.dp)).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content
    )
}

@Composable
private fun Headline(label: String) {
    Text(
        label,
        modifier = Modifier.semantics { heading() },
        style = MaterialTheme.typography.displaySmall,
        fontFamily = FontFamily.Serif,
        lineHeight = 43.sp
    )
}

@Composable
private fun Primary(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick, Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = enabled) { Text(label) }
}

@Composable
private fun Status(text: String) {
    Panel { Text(text, color = Mist) }
}
