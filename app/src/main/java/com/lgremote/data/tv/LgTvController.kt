package com.lgremote.data.tv

import android.content.Context
import com.lgremote.data.storage.TvProfileRepository
import com.lgremote.domain.ConnectionState
import com.lgremote.domain.LaunchPoint
import com.lgremote.domain.RemoteButton
import com.lgremote.domain.TvProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject

class LgTvController(
    private val context: Context,
    private val profileRepository: TvProfileRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Idle)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private var main: SsapClient? = null
    private var pointer: PointerClient? = null
    private var activeProfile: TvProfile? = null
    private var connectionMonitor: Job? = null
    private var reconnectJob: Job? = null

    suspend fun connect(profile: TvProfile): Boolean {
        val alreadyConnected = main?.connectionState?.value == ConnectionState.Connected &&
            activeProfile?.let {
                it.id == profile.id && it.ip == profile.ip &&
                    it.clientKey == profile.clientKey && it.secure == profile.secure
            } == true
        if (alreadyConnected) return true

        reconnectJob?.cancel()
        activeProfile = profile
        val connected = establish(profile)
        if (!connected && profile.clientKey != null && profile.autoConnect) {
            scheduleReconnect()
        }
        return connected
    }

    private suspend fun establish(profile: TvProfile): Boolean {
        connectionMonitor?.cancel()
        pointer?.close()
        pointer = null
        main?.close()

        _connectionState.value = ConnectionState.Connecting
        var usingSecure = profile.secure
        var client = SsapClient(profile.ip, usingSecure)
        main = client
        var registeredKey: String? = null
        var pinRequested = false
        var connected = client.connect(
            profile.clientKey,
            onPinRequired = {
                pinRequested = true
                if (main === client) _connectionState.value = ConnectionState.AwaitingPin
            },
            onRegistered = { registeredKey = it }
        )

        if (!connected && usingSecure && !pinRequested) {
            client.close()
            usingSecure = false
            client = SsapClient(profile.ip, secure = false)
            main = client
            connected = client.connect(
                profile.clientKey,
                onPinRequired = {
                    pinRequested = true
                    if (main === client) _connectionState.value = ConnectionState.AwaitingPin
                },
                onRegistered = { registeredKey = it }
            )
        }

        if (!connected) {
            val refreshed = refreshIpFromDiscovery(profile)
            if (refreshed != null && refreshed.ip != profile.ip) {
                activeProfile = refreshed
                profileRepository.save(refreshed)
                return establish(refreshed)
            }
            val failure = client.connectionState.value
            client.close()
            if (main === client) main = null
            _connectionState.value = failure as? ConnectionState.Failed
                ?: ConnectionState.Failed("TV unreachable or pairing was not accepted")
            return false
        }

        val updatedProfile = profile.copy(
            clientKey = registeredKey ?: profile.clientKey,
            secure = usingSecure,
            lastConnectedAt = System.currentTimeMillis()
        )
        activeProfile = updatedProfile
        profileRepository.save(updatedProfile)
        observeConnection(client)
        return true
    }

    private suspend fun refreshIpFromDiscovery(profile: TvProfile): TvProfile? {
        val discovered = mutableListOf<DiscoveredTv>()
        SsdpDiscovery(context).discover(3500).collect { discovered.add(it) }
        val match = discovered.firstOrNull { tv ->
            profile.uuid != null && tv.uuid.equals(profile.uuid, ignoreCase = true)
        } ?: discovered.firstOrNull { tv ->
            tv.name.equals(profile.name, ignoreCase = true)
        } ?: discovered.singleOrNull()
        return match?.takeIf { it.ip != profile.ip }?.let {
            profile.copy(ip = it.ip, name = it.name, uuid = it.uuid ?: profile.uuid)
        }
    }

    private fun observeConnection(client: SsapClient) {
        connectionMonitor?.cancel()
        connectionMonitor = scope.launch {
            client.connectionState.collect { state ->
                if (main !== client || activeProfile == null) return@collect
                _connectionState.value = state
                when (state) {
                    ConnectionState.Connected -> openPointer(client)
                    ConnectionState.Reconnecting, is ConnectionState.Failed -> {
                        pointer?.close()
                        pointer = null
                        scheduleReconnect()
                    }
                    else -> Unit
                }
            }
        }
    }

    private fun scheduleReconnect() {
        val profile = activeProfile ?: return
        if (profile.clientKey.isNullOrBlank() || !profile.autoConnect) return
        if (reconnectJob?.isActive == true) return

        reconnectJob = scope.launch {
            var waitMs = 1_000L
            while (true) {
                delay(waitMs)
                val latestProfile = activeProfile ?: break
                if (!latestProfile.autoConnect || latestProfile.clientKey.isNullOrBlank()) break
                if (main?.connectionState?.value == ConnectionState.Connected) break
                wake(latestProfile)
                if (establish(latestProfile)) break
                waitMs = (waitMs * 2).coerceAtMost(30_000L)
            }
        }
    }

    private suspend fun openPointer(client: SsapClient) {
        if (main !== client) return
        val response = client.request("ssap://com.webos.service.networkinput/getPointerInputSocket")
        val path = response?.get("socketPath")?.let { it as? JsonPrimitive }?.content
        if (!path.isNullOrBlank() && main === client) {
            pointer?.close()
            pointer = PointerClient(activeProfile?.ip ?: return).also { it.open(path) }
        }
    }

    suspend fun submitPairingPin(pin: String): Boolean {
        if (pin.isBlank() || pin.any { !it.isDigit() }) return false
        val response = main?.submitPin(pin) ?: return false
        return response["returnValue"]?.let { (it as? JsonPrimitive)?.booleanOrNull } ?: true
    }

    fun disconnect() {
        reconnectJob?.cancel()
        reconnectJob = null
        connectionMonitor?.cancel()
        connectionMonitor = null
        pointer?.close()
        pointer = null
        main?.close()
        main = null
        activeProfile = null
        _connectionState.value = ConnectionState.Idle
    }

    suspend fun press(button: RemoteButton) = pointer?.button(button.wireName)
    suspend fun move(dx: Int, dy: Int, down: Boolean = false) = pointer?.move(dx, dy, down)
    suspend fun click() = pointer?.click()
    suspend fun scroll(dx: Int, dy: Int) = pointer?.scroll(dx, dy)

    suspend fun volumeUp() = main?.request("ssap://audio/volumeUp")
    suspend fun volumeDown() = main?.request("ssap://audio/volumeDown")
    suspend fun getMuteStatus(): Boolean? {
        val status = main?.request("ssap://audio/getStatus") ?: return null
        return status["mute"]?.let { (it as? JsonPrimitive)?.booleanOrNull }
    }

    suspend fun setMute(mute: Boolean): Boolean {
        val response = main?.request(
            "ssap://audio/setMute",
            buildJsonObject { put("mute", kotlinx.serialization.json.JsonPrimitive(mute)) }
        ) ?: return false
        return response["returnValue"]?.let { (it as? JsonPrimitive)?.booleanOrNull } != false
    }
    suspend fun powerOff() = main?.request("ssap://system/turnOff")
    suspend fun launchApp(id: String) = main?.request(
        "ssap://system.launcher/launch",
        buildJsonObject { put("id", JsonPrimitive(id)) }
    )
    suspend fun play() = main?.request("ssap://media.controls/play")
    suspend fun pause() = main?.request("ssap://media.controls/pause")
    suspend fun rewind() = main?.request("ssap://media.controls/rewind")
    suspend fun fastForward() = main?.request("ssap://media.controls/fastForward")
    suspend fun toast(text: String) = main?.request(
        "ssap://system.notifications/createToast",
        buildJsonObject { put("message", JsonPrimitive(text)) }
    )
    suspend fun insertText(text: String) = main?.request(
        "ssap://com.webos.service.ime/insertText",
        buildJsonObject { put("text", JsonPrimitive(text)) }
    )
    suspend fun deleteCharacters(count: Int) = main?.request(
        "ssap://com.webos.service.ime/deleteCharacters",
        buildJsonObject { put("count", JsonPrimitive(count)) }
    )
    suspend fun enterText() = main?.request("ssap://com.webos.service.ime/sendEnterKey")

    suspend fun listLaunchPoints(): List<LaunchPoint> {
        val response = main?.request("ssap://com.webos.applicationManager/listLaunchPoints")
            ?: return emptyList()
        val returnValue = response["launchPoints"]
            ?: response["devices"]
            ?: response["result"]
            ?: return emptyList()
        val array = returnValue as? JsonArray ?: return emptyList()
        return array.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val id = obj["id"]?.let { (it as? JsonPrimitive)?.content } ?: return@mapNotNull null
            val title = obj["title"]?.let { (it as? JsonPrimitive)?.content } ?: id
            val icon = obj["icon"]?.let { (it as? JsonPrimitive)?.content }
            LaunchPoint(id, title, icon)
        }
    }

    suspend fun listInputs(): List<Pair<String, String>> {
        val response = main?.request("ssap://tv/getExternalInputList") ?: return emptyList()
        val array = response["devices"] as? JsonArray ?: return emptyList()
        return array.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val id = obj["id"]?.let { (it as? JsonPrimitive)?.content } ?: return@mapNotNull null
            val label = obj["label"]?.let { (it as? JsonPrimitive)?.content } ?: id
            id to label
        }
    }

    suspend fun switchInput(id: String) = main?.request(
        "ssap://tv/switchInput",
        buildJsonObject { put("inputId", JsonPrimitive(id)) }
    )

    fun wake(profile: TvProfile) {
        profile.mac?.let { scope.launch { WakeOnLan.wake(it) } }
    }
}
