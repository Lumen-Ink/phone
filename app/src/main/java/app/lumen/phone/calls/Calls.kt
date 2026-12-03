package app.lumen.phone.calls

import android.content.Context
import android.os.Build
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telecom.VideoProfile
import app.lumen.phone.data.Contacts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Laufende Anrufe der App. Gefüttert von [LumenInCallService], gelesen von der Oberfläche.
 * Alles auf dem Hauptthread. Nummern und Namen werden weder gespeichert noch protokolliert.
 */
object Calls {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private class Entry(val id: String, val call: Call, var name: String? = null, var phase: CallPhase? = null)

    private val entries = ArrayList<Entry>()
    private val ids = CallIds(java.util.UUID.randomUUID().toString().take(8))
    private var service: LumenInCallService? = null

    private val _state = MutableStateFlow(CallsState())
    val state: StateFlow<CallsState> = _state.asStateFlow()

    // ---------- Aktionen ----------

    fun answer(id: String) = onCall(id) { it.answer(VideoProfile.STATE_AUDIO_ONLY) }

    fun reject(id: String) = onCall(id) { it.reject(false, null) }

    fun hangUp(id: String) = onCall(id) { it.disconnect() }

    fun setHold(id: String, on: Boolean) = onCall(id) { if (on) it.hold() else it.unhold() }

    /** Tastenton im Gespräch; beim Loslassen [stopTone]. */
    fun startTone(id: String, key: Char) = onCall(id) { if (isDtmf(key)) it.playDtmfTone(key) }

    fun stopTone(id: String) = onCall(id) { it.stopDtmfTone() }

    fun selectAccount(id: String, accountId: String) = onCall(id) { call ->
        accountHandles(call).firstOrNull { it.id == accountId }?.let { call.phoneAccountSelected(it, false) }
    }

    fun setMuted(muted: Boolean) {
        service?.setMuted(muted)
    }

    @Suppress("DEPRECATION")
    fun setRoute(route: AudioRoute) {
        service?.setAudioRoute(
            when (route) {
                AudioRoute.EARPIECE -> CallAudioState.ROUTE_EARPIECE
                AudioRoute.SPEAKER -> CallAudioState.ROUTE_SPEAKER
                AudioRoute.BLUETOOTH -> CallAudioState.ROUTE_BLUETOOTH
                AudioRoute.WIRED -> CallAudioState.ROUTE_WIRED_HEADSET
            }
        )
    }

    private fun onCall(id: String, action: (Call) -> Unit) {
        entries.firstOrNull { it.id == id }?.let { action(it.call) }
    }

    // ---------- Vom Dienst ----------

    internal fun attach(service: LumenInCallService) {
        this.service = service
    }

    internal fun detach(service: LumenInCallService) {
        if (this.service !== service) return
        this.service = null
        entries.forEach { it.call.unregisterCallback(callback) }
        entries.clear()
        _state.value = CallsState()
        service.ear.set(false)
    }

    private val callback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) = publish()
        override fun onDetailsChanged(call: Call, details: Call.Details) = publish()
    }

    internal fun add(context: Context, call: Call) {
        if (entries.any { it.call === call }) return
        val entry = Entry(ids.next(), call)
        entries += entry
        call.registerCallback(callback)
        publish()
        // Der Name darf den Anruf nie aufhalten: erst anzeigen, dann nachschlagen.
        val number = numberOf(call) ?: return
        val app = context.applicationContext
        scope.launch {
            val name = withContext(Dispatchers.IO) { Contacts.nameFor(app, number) } ?: return@launch
            if (entry !in entries) return@launch
            entry.name = name
            publish()
        }
    }

    internal fun remove(call: Call) {
        call.unregisterCallback(callback)
        entries.removeAll { it.call === call }
        publish()
    }

    @Suppress("DEPRECATION")
    internal fun audioChanged(audio: CallAudioState) {
        fun has(flag: Int) = audio.supportedRouteMask and flag != 0
        _state.value = _state.value.copy(
            audio = CallAudio(
                muted = audio.isMuted,
                route = when (audio.route) {
                    CallAudioState.ROUTE_SPEAKER -> AudioRoute.SPEAKER
                    CallAudioState.ROUTE_BLUETOOTH -> AudioRoute.BLUETOOTH
                    CallAudioState.ROUTE_WIRED_HEADSET -> AudioRoute.WIRED
                    else -> AudioRoute.EARPIECE
                },
                available = buildSet {
                    if (has(CallAudioState.ROUTE_EARPIECE)) add(AudioRoute.EARPIECE)
                    if (has(CallAudioState.ROUTE_SPEAKER)) add(AudioRoute.SPEAKER)
                    if (has(CallAudioState.ROUTE_BLUETOOTH)) add(AudioRoute.BLUETOOTH)
                    if (has(CallAudioState.ROUTE_WIRED_HEADSET)) add(AudioRoute.WIRED)
                },
            )
        )
        service?.let { it.ear.set(needsProximity(_state.value)) }
    }

    private fun publish() {
        _state.value = _state.value.copy(calls = entries.map { info(it) })
        val calls = _state.value.calls
        val service = service ?: return
        CallNotifications.update(service, _state.value)
        service.ear.set(needsProximity(_state.value))
        // Nach dem Anruf richten, der sich geändert hat – nicht nach dem wichtigsten.
        var open = false
        entries.zip(calls).forEach { (entry, info) ->
            val before = entry.phase
            if (before == info.phase) return@forEach
            entry.phase = info.phase
            val others = calls.any { it.id != info.id && it.phase != CallPhase.ENDED }
            if (shouldOpenCallScreen(before, info.phase, others, CallNotifications.canShowFullScreen(service))) open = true
        }
        if (open) service.showCallScreen()
    }

    private fun info(entry: Entry): CallInfo {
        val call = entry.call
        val details = call.details
        val state = stateOf(call)
        val phase = phaseOf(state)
        val networkName = details.callerDisplayName?.takeIf {
            it.isNotBlank() && details.callerDisplayNamePresentation == TelecomManager.PRESENTATION_ALLOWED
        }
        return CallInfo(
            id = entry.id,
            phase = phase,
            number = numberOf(call),
            name = entry.name ?: networkName,
            incoming = details.callDirection == Call.Details.DIRECTION_INCOMING,
            connectedAt = details.connectTimeMillis,
            canHold = details.can(Call.Details.CAPABILITY_HOLD),
            accounts = if (phase == CallPhase.NEEDS_ACCOUNT) accounts(call) else emptyList(),
        )
    }

    private fun accounts(call: Call): List<CallAccount> {
        val telecom = service?.getSystemService(TelecomManager::class.java)
        return accountHandles(call).map { handle ->
            val label = runCatching { telecom?.getPhoneAccount(handle)?.label?.toString() }.getOrNull()
            CallAccount(handle.id, label ?: handle.id)
        }
    }

    private fun numberOf(call: Call): String? {
        val details = call.details
        if (details.handlePresentation != TelecomManager.PRESENTATION_ALLOWED) return null
        return details.handle?.schemeSpecificPart?.takeIf { it.isNotEmpty() }
    }

    @Suppress("DEPRECATION")
    private fun stateOf(call: Call): Int = if (Build.VERSION.SDK_INT >= 31) call.details.state else call.state

    @Suppress("DEPRECATION")
    private fun accountHandles(call: Call): List<PhoneAccountHandle> =
        call.details.intentExtras?.getParcelableArrayList<PhoneAccountHandle>(Call.AVAILABLE_PHONE_ACCOUNTS).orEmpty()
}
