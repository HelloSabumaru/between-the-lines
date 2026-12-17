package com.betweenthelines

import com.betweenthelines.game.Match
import com.betweenthelines.game.Prompts
import org.json.JSONArray
import org.json.JSONObject

internal object Protocol {
    const val SERVICE_ID = "com.betweenthelines.nearby.v1"
    private const val VERSION = 1
    private const val MAX_BYTES = 8192

    sealed interface Message {
        data class Move(
            val revision: Long,
            val round: Int,
            val action: Match.Action,
            val position: Int?
        ) : Message

        data class State(val snapshot: Match.Snapshot) : Message
    }

    fun move(revision: Long, round: Int, action: Match.Action, position: Int?): ByteArray =
        envelope("move")
            .put("revision", revision)
            .put("round", round)
            .put("action", action.name)
            .put("position", position)
            .bytes()

    fun state(snapshot: Match.Snapshot): ByteArray = with(snapshot) {
        val roster = JSONArray()
        players().forEach { player ->
            roster.put(JSONObject().put("id", player.id()).put("name", player.name()))
        }
        envelope("state")
            .put("revision", revision())
            .put("viewer", viewerId())
            .put("players", roster)
            .put("phase", phase().name)
            .put("round", round())
            .put("totalRounds", totalRounds())
            .put("score", score())
            .put("giver", giverId())
            .put("guesser", guesserId())
            .put("left", prompt()?.left())
            .put("right", prompt()?.right())
            .put("target", target())
            .put("guess", guess())
            .put("points", points())
            .put("notice", notice())
            .bytes()
    }

    fun decode(bytes: ByteArray): Message? {
        if (bytes.size !in 1..MAX_BYTES) return null
        return runCatching {
            val json = JSONObject(bytes.toString(Charsets.UTF_8))
            require(json.integer("version") == VERSION.toLong())
            when (json.getString("type")) {
                "move" -> Message.Move(
                    json.integer("revision").also { require(it >= 0) },
                    json.integer("round").also { require(it in 0L..12L) }.toInt(),
                    Match.Action.valueOf(json.getString("action")),
                    json.optionalInt("position", 0..100)
                )
                "state" -> Message.State(json.toSnapshot())
                else -> error("Unknown message type")
            }
        }.getOrNull()
    }

    private fun JSONObject.toSnapshot(): Match.Snapshot {
        val roster = getJSONArray("players")
        require(roster.length() in 1..Match.MAX_PLAYERS)
        val players = List(roster.length()) { index ->
            val player = roster.getJSONObject(index)
            Match.Player(player.getString("id"), player.getString("name"))
        }
        val viewer = getString("viewer")
        val phase = Match.Phase.valueOf(getString("phase"))
        val giver = optionalString("giver")
        val target = optionalInt("target", 0..100)
        require(players.first().id() == Match.HOST_ID && viewer != Match.HOST_ID)
        require(players.any { it.id() == viewer })
        require(target == null || phase == Match.Phase.REVEAL || viewer == giver)
        val prompt = optionalString("left")?.let { Prompts.Prompt(it, getString("right")) }
        return Match.Snapshot(
            integer("revision").also { require(it >= 0) }, viewer, players, phase,
            integer("round").also { require(it in 0L..12L) }.toInt(),
            integer("totalRounds").also { require(it in 0L..12L) }.toInt(),
            integer("score").also { require(it in 0L..36L) }.toInt(),
            giver, optionalString("guesser"), prompt, target,
            optionalInt("guess", 0..100), optionalInt("points", 0..3), optionalString("notice")
        )
    }

    private fun envelope(type: String) = JSONObject().put("version", VERSION).put("type", type)
    private fun JSONObject.bytes() = toString().toByteArray(Charsets.UTF_8)
    private fun JSONObject.optionalString(key: String) = if (isNull(key)) null else getString(key)
    private fun JSONObject.optionalInt(key: String, range: IntRange): Int? =
        if (isNull(key)) null else integer(key)
            .also { require(it in range.first.toLong()..range.last.toLong()) }.toInt()

    private fun JSONObject.integer(key: String): Long = when (val value = get(key)) {
        is Int -> value.toLong()
        is Long -> value
        else -> error("Expected an integer")
    }
}
