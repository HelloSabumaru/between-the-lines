package com.betweenthelines

import android.Manifest.permission
import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import com.betweenthelines.game.Match
import com.betweenthelines.game.PassAndPlay
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionsStatusCodes
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import java.util.Random

enum class RoomMode { HOME, HOST, JOIN, LOCAL }

enum class NearbySettings(val label: String) {
    GAME("Open game settings"),
    PLAY_SERVICES("Open Google Play services settings"),
    LOCATION("Open location settings")
}

data class NearbyHost(val id: String, val name: String)
data class Pairing(val id: String, val name: String, val digits: String?, val accepted: Boolean = false)

class NearbyRoom(application: Application) : AndroidViewModel(application) {
    private val client by lazy { Nearby.getConnectionsClient(application) }
    private val handler = Handler(Looper.getMainLooper())
    private var generation = 0
    private var attempt = 0
    private var advertising = false
    private var advertisement = 0
    private var match: Match? = null
    private var passAndPlay: PassAndPlay? = null
    private var hostId: String? = null
    private var moveInFlight = 0

    var mode by mutableStateOf(RoomMode.HOME)
        private set
    var nickname by mutableStateOf("")
        private set
    var hosts by mutableStateOf(emptyList<NearbyHost>())
        private set
    var pairing by mutableStateOf<Pairing?>(null)
        private set
    var snapshot by mutableStateOf<Match.Snapshot?>(null)
        private set
    var message by mutableStateOf<String?>(null)
        private set
    var settingsTarget by mutableStateOf<NearbySettings?>(null)
        private set
    var searching by mutableStateOf(false)
        private set
    var advertisingFailed by mutableStateOf(false)
        private set
    var sendingMove by mutableStateOf(false)
        private set
    var permissionsFor: RoomMode? = null

    fun editName(value: String) {
        val count = value.codePointCount(0, value.length).coerceAtMost(Match.MAX_NAME_LENGTH)
        nickname = value.substring(0, value.offsetByCodePoints(0, count))
    }

    fun permissionsDenied() {
        permissionsFor = null
        settingsTarget = NearbySettings.GAME
        message = if (Build.VERSION.SDK_INT <= 32) {
            "Allow the requested permissions in Settings to use Nearby. Choose precise location if that option appears."
        } else {
            "Allow Nearby devices in Settings to find and connect to other phones."
        }
    }

    fun start(wanted: RoomMode, notice: String? = null) {
        require(wanted == RoomMode.HOST || wanted == RoomMode.JOIN)
        permissionsFor = null
        leave()
        val name = Match.cleanName(nickname)
        if (name.isEmpty()) {
            message = "Enter a nickname first."
            return
        }
        val services = GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(getApplication())
        if (services != ConnectionResult.SUCCESS) {
            message = "Enable or update Google Play services on this phone, then try again."
            return
        }
        mode = wanted
        message = notice
        if (wanted == RoomMode.HOST) {
            match = Match(name, Random())
            publish()
            updateAdvertising()
        } else {
            discover()
        }
    }

    fun openLocal() {
        leave()
        mode = RoomMode.LOCAL
    }

    fun startLocal(playerCount: Int) {
        if (mode != RoomMode.LOCAL || passAndPlay != null) return
        val game = PassAndPlay(playerCount, Random())
        passAndPlay = game
        snapshot = game.snapshot()
    }

    fun showLocalClue() {
        val game = passAndPlay ?: return
        game.showClue()
        snapshot = game.snapshot()
    }

    fun selectHost(host: NearbyHost) {
        if (mode != RoomMode.JOIN || pairing != null || hostId != null || host !in hosts) return
        message = null
        pairing = Pairing(host.id, host.name, null)
        val session = generation
        val request = ++attempt
        client.requestConnection(Match.cleanName(nickname), host.id, lifecycle(session, request))
            .addOnFailureListener {
                if (current(session, request)) failPairing(host.id, "Couldn’t reach this room. Try again.")
            }
        expirePairing(host.id, session, request)
    }

    fun answerPairing(accept: Boolean) {
        val pending = pairing ?: return
        if (pending.digits == null || pending.accepted) return
        if (!accept) {
            client.rejectConnection(pending.id)
            failPairing(pending.id, "Pairing declined.", disconnect = false)
            return
        }
        pairing = pending.copy(accepted = true)
        val session = generation
        val request = attempt
        client.acceptConnection(pending.id, payloads(session))
            .addOnFailureListener {
                if (current(session, request)) failPairing(pending.id, "Pairing failed. Try again.")
            }
    }

    fun retrySearch() = start(RoomMode.JOIN)

    fun retryAdvertising() {
        message = null
        settingsTarget = null
        updateAdvertising()
    }

    fun move(action: Match.Action, position: Int? = null) {
        val local = passAndPlay
        if (local != null) {
            if (local.move(action, position)) snapshot = local.snapshot()
            return
        }
        val view = snapshot ?: return
        val engine = match
        if (engine != null) {
            if (action == Match.Action.START && pairing != null) return
            if (engine.apply(Match.HOST_ID, view.revision(), view.round(), action, position)) {
                publish()
                updateAdvertising()
            }
            return
        }
        val endpoint = hostId ?: return
        if (sendingMove) return
        sendingMove = true
        val request = ++moveInFlight
        val session = generation
        send(endpoint, Protocol.move(view.revision(), view.round(), action, position))
        handler.postDelayed({
            if (session == generation && request == moveInFlight && sendingMove) {
                lostConnection(endpoint, "The host stopped responding. Join the room again.")
            }
        }, 12_000)
    }

    fun leave() {
        val wasNearby = mode == RoomMode.HOST || mode == RoomMode.JOIN
        generation++
        attempt++
        advertisement++
        if (wasNearby) {
            client.stopAdvertising()
            client.stopDiscovery()
            client.stopAllEndpoints()
        }
        match = null
        passAndPlay = null
        hostId = null
        mode = RoomMode.HOME
        advertising = false
        advertisingFailed = false
        searching = false
        sendingMove = false
        hosts = emptyList()
        pairing = null
        snapshot = null
        message = null
        settingsTarget = null
    }

    override fun onCleared() {
        leave()
        handler.removeCallbacksAndMessages(null)
        super.onCleared()
    }

    private fun discover() {
        val session = generation
        searching = true
        client.startDiscovery(
            Protocol.SERVICE_ID,
            object : EndpointDiscoveryCallback() {
                override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) =
                    dispatch(session) {
                        if (hostId == null) {
                            val name = Match.cleanName(info.endpointName).ifBlank { "Nearby room" }
                            hosts = hosts.filterNot { it.id == endpointId } + NearbyHost(endpointId, name)
                        }
                    }

                override fun onEndpointLost(endpointId: String) = dispatch(session) {
                    hosts = hosts.filterNot { it.id == endpointId }
                }
            },
            DiscoveryOptions.Builder().setStrategy(Strategy.P2P_STAR).build()
        ).addOnFailureListener { error ->
            if (session == generation && hostId == null) {
                searching = false
                reportSetupFailure("Couldn’t search for rooms", error)
            }
        }
    }

    private fun updateAdvertising() {
        val view = snapshot ?: return
        if (mode != RoomMode.HOST) return
        val shouldAdvertise = view.phase() == Match.Phase.LOBBY
        if (advertising == shouldAdvertise) return
        val sequence = ++advertisement
        advertising = shouldAdvertise
        advertisingFailed = false
        if (!shouldAdvertise) {
            client.stopAdvertising()
            return
        }
        val session = generation
        client.startAdvertising(
            view.players().first().name(),
            Protocol.SERVICE_ID,
            lifecycle(session),
            AdvertisingOptions.Builder().setStrategy(Strategy.P2P_STAR).build()
        ).addOnFailureListener { error ->
            if (session == generation && sequence == advertisement) {
                advertising = false
                advertisingFailed = true
                reportSetupFailure("Couldn’t open the room", error)
            }
        }
    }

    private fun reportSetupFailure(title: String, error: Exception) {
        val code = (error as? ApiException)?.statusCode
        val status = code?.let { "${ConnectionsStatusCodes.getStatusCodeString(it)} ($it)" }
        Log.w("BetweenTheLines", "$title. ${status ?: error.javaClass.simpleName}")

        val app = getApplication<Application>()
        val missingPermission = requiredPermissions().any {
            app.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED
        }
        val help = when {
            missingPermission -> {
                settingsTarget = NearbySettings.GAME
                "Allow the requested permissions for Between the Lines in Settings."
            }
            code == ConnectionsStatusCodes.MISSING_SETTING_LOCATION_MUST_BE_ON -> {
                settingsTarget = NearbySettings.LOCATION
                "Turn on Location on this phone, then retry."
            }
            error is SecurityException || code in permissionErrors -> {
                settingsTarget = NearbySettings.PLAY_SERVICES
                "Check that Google Play services has Nearby devices permission, then retry."
            }
            code == ConnectionsStatusCodes.STATUS_RADIO_ERROR ||
                code == ConnectionsStatusCodes.STATUS_NETWORK_NOT_CONNECTED -> {
                settingsTarget = NearbySettings.PLAY_SERVICES
                "Turn on Bluetooth and Wi-Fi. Check that Google Play services has Nearby devices permission."
            }
            else -> "Check Bluetooth and Wi-Fi, then retry."
        }
        val codeHint = code?.let { " (Nearby code $it)" }.orEmpty()
        message = "$title$codeHint. $help"
    }

    private fun lifecycle(session: Int, request: Int? = null) = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) =
            dispatch(session) {
                if (!current(session, request)) return@dispatch
                val name = Match.cleanName(info.endpointName)
                val allowed = if (mode == RoomMode.HOST) {
                    pairing == null && name.isNotEmpty() &&
                        snapshot?.let { it.phase() == Match.Phase.LOBBY && it.players().size < Match.MAX_PLAYERS } == true
                } else {
                    mode == RoomMode.JOIN && pairing?.id == endpointId
                }
                if (!allowed) {
                    client.rejectConnection(endpointId)
                    return@dispatch
                }
                val digits = info.authenticationDigits
                if (digits.isNullOrBlank()) {
                    client.rejectConnection(endpointId)
                    failPairing(endpointId, "No pairing code was available. Try again.", disconnect = false)
                    return@dispatch
                }
                pairing = Pairing(endpointId, name.ifBlank { "Nearby room" }, digits)
                if (mode == RoomMode.HOST) expirePairing(endpointId, session, ++attempt)
            }

        override fun onConnectionResult(endpointId: String, resolution: ConnectionResolution) =
            dispatch(session) {
                if (!current(session, request)) return@dispatch
                val pending = pairing?.takeIf { it.id == endpointId } ?: return@dispatch
                if (!resolution.status.isSuccess || !pending.accepted) {
                    failPairing(endpointId, "Couldn’t pair. Check the code on both phones and try again.")
                    return@dispatch
                }
                pairing = null
                message = null
                val engine = match
                if (engine != null) {
                    if (engine.addGuest(endpointId, pending.name)) publish()
                    else client.disconnectFromEndpoint(endpointId)
                } else {
                    hostId = endpointId
                    client.stopDiscovery()
                    searching = false
                    hosts = emptyList()
                    handler.postDelayed({
                        if (session == generation && hostId == endpointId && snapshot == null) {
                            lostConnection(endpointId, "The room didn’t respond. Try joining again.")
                        }
                    }, 10_000)
                }
            }

        override fun onDisconnected(endpointId: String) = dispatch(session) {
            if (current(session, request)) lostConnection(endpointId)
        }
    }

    private fun payloads(session: Int) = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) = dispatch(session) {
            val bytes = payload.asBytes() ?: return@dispatch
            val engine = match
            val incoming = Protocol.decode(bytes)
            if (engine != null && engine.contains(endpointId)) {
                if (incoming is Protocol.Message.Move) {
                    if (engine.apply(endpointId, incoming.revision, incoming.round, incoming.action, incoming.position)) {
                        publish()
                    } else {
                        send(endpointId, Protocol.state(engine.snapshot(endpointId)))
                    }
                }
            } else if (mode == RoomMode.JOIN && incoming is Protocol.Message.State &&
                (endpointId == hostId || (pairing?.id == endpointId && pairing?.accepted == true))) {
                // A host can send its initial snapshot as soon as its connection callback completes.
                val previous = snapshot
                val next = incoming.snapshot
                if (previous != null && next.viewerId() != previous.viewerId()) return@dispatch
                if (previous == null || next.revision() >= previous.revision()) {
                    sendingMove = false
                    snapshot = next
                }
            }
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) =
            dispatch(session) {
                if (update.status == PayloadTransferUpdate.Status.FAILURE ||
                    update.status == PayloadTransferUpdate.Status.CANCELED) {
                    lostConnection(endpointId, "The connection dropped.")
                }
            }
    }

    private fun publish() {
        val engine = match ?: return
        val local = engine.snapshot(Match.HOST_ID)
        snapshot = local
        local.players().drop(1).forEach { guest ->
            send(guest.id(), Protocol.state(engine.snapshot(guest.id())))
        }
    }

    private fun send(endpointId: String, bytes: ByteArray) {
        val session = generation
        client.sendPayload(endpointId, Payload.fromBytes(bytes)).addOnFailureListener {
            if (session == generation) lostConnection(endpointId, "The connection dropped.")
        }
    }

    private fun lostConnection(endpointId: String, notice: String = "The host closed or left the room.") {
        val engine = match
        when {
            pairing?.id == endpointId -> failPairing(endpointId, "The connection dropped. Try again.")
            engine != null && engine.removeGuest(endpointId) -> {
                publish()
                updateAdvertising()
                client.disconnectFromEndpoint(endpointId)
            }
            endpointId == hostId -> start(RoomMode.JOIN, notice)
        }
    }

    private fun failPairing(endpointId: String, explanation: String, disconnect: Boolean = true) {
        if (pairing?.id != endpointId) return
        pairing = null
        if (mode == RoomMode.JOIN) snapshot = null
        attempt++
        if (disconnect) client.disconnectFromEndpoint(endpointId)
        message = explanation
    }

    private fun expirePairing(endpointId: String, session: Int, request: Int) {
        handler.postDelayed({
            if (current(session, request)) failPairing(endpointId, "Pairing timed out. Try again.")
        }, 30_000)
    }

    private fun current(session: Int, request: Int?): Boolean =
        session == generation && (request == null || request == attempt)

    private fun dispatch(session: Int, action: () -> Unit) {
        handler.post { if (session == generation) action() }
    }

    companion object {
        private val permissionErrors = setOf(
            ConnectionsStatusCodes.MISSING_PERMISSION_BLUETOOTH,
            ConnectionsStatusCodes.MISSING_PERMISSION_BLUETOOTH_ADMIN,
            ConnectionsStatusCodes.MISSING_PERMISSION_BLUETOOTH_ADVERTISE,
            ConnectionsStatusCodes.MISSING_PERMISSION_BLUETOOTH_CONNECT,
            ConnectionsStatusCodes.MISSING_PERMISSION_BLUETOOTH_SCAN,
            ConnectionsStatusCodes.MISSING_PERMISSION_ACCESS_WIFI_STATE,
            ConnectionsStatusCodes.MISSING_PERMISSION_CHANGE_WIFI_STATE,
            ConnectionsStatusCodes.MISSING_PERMISSION_NEARBY_WIFI_DEVICES,
            ConnectionsStatusCodes.MISSING_PERMISSION_ACCESS_COARSE_LOCATION,
            ConnectionsStatusCodes.MISSING_PERMISSION_ACCESS_FINE_LOCATION
        )

        fun requiredPermissions(): Array<String> = buildList {
            if (Build.VERSION.SDK_INT <= 32) {
                add(permission.ACCESS_COARSE_LOCATION)
                if (Build.VERSION.SDK_INT >= 29) add(permission.ACCESS_FINE_LOCATION)
            }
            if (Build.VERSION.SDK_INT >= 31) {
                add(permission.BLUETOOTH_SCAN)
                add(permission.BLUETOOTH_CONNECT)
                add(permission.BLUETOOTH_ADVERTISE)
            }
            if (Build.VERSION.SDK_INT >= 33) add(permission.NEARBY_WIFI_DEVICES)
        }.toTypedArray()
    }
}
