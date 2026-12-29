package com.revanthmukka.bambuflow.ui

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.revanthmukka.bambuflow.BuildConfig
import com.revanthmukka.bambuflow.data.AmsTray
import com.revanthmukka.bambuflow.data.BambuCloud
import com.revanthmukka.bambuflow.data.BridgeClient
import com.revanthmukka.bambuflow.data.BridgeDiscovery
import com.revanthmukka.bambuflow.data.CloudMqtt
import com.revanthmukka.bambuflow.data.DesignLookup
import com.revanthmukka.bambuflow.data.Device
import com.revanthmukka.bambuflow.data.Image3DJob
import com.revanthmukka.bambuflow.data.LibraryTask
import com.revanthmukka.bambuflow.data.PrinterStatus
import com.revanthmukka.bambuflow.data.SecureStore
import com.revanthmukka.bambuflow.data.SliceResult
import com.revanthmukka.bambuflow.data.Source
import com.revanthmukka.bambuflow.data.Updater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "BambuFlow"
const val MAC_NEEDED = "Opening, slicing and 3D preview run in BambuFlow on your Mac. Start it, or add its address in Settings."

enum class Connection { Searching, Connected, Offline }

enum class ThemeMode(val label: String) { System("System"), Light("Light"), Dark("Dark") }

data class UpdateState(val release: Updater.Release? = null, val apk: java.io.File? = null, val busy: Boolean = false, val checked: Boolean = false)

/** Second sign-in step: an emailed code, or an authenticator code when [tfaKey] is set. */
data class CodeStep(val email: String, val region: String, val tfaKey: String?, val message: String)

data class AppState(
    val bridgeUrl: String = "",
    val connection: Connection = Connection.Searching,
    val account: String? = null,
    val codeStep: CodeStep? = null,
    val showAccount: Boolean = false,
    val devices: List<Device> = emptyList(),
    val device: Device? = null,
    val status: PrinterStatus? = null,
    val library: List<LibraryTask> = emptyList(),
    val lookup: DesignLookup? = null,
    val busy: String? = null,
    val message: String? = null,
    val error: String? = null,
    val source: Source? = null,
    val plate: Int = 1,
    val slice: SliceResult? = null,
    val image3d: Image3DJob? = null,
    val cameraTick: Long = 0,
    val theme: ThemeMode = ThemeMode.System,
    val update: UpdateState = UpdateState(),
)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx = app.applicationContext
    val bridge = BridgeClient(BridgeDiscovery.savedUrl(ctx) ?: BridgeDiscovery.EMULATOR_URL)
    private val cloud = BambuCloud(SecureStore(ctx))
    private val mqtt = CloudMqtt(cloud)
    private val prefs = app.getSharedPreferences("app", android.content.Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(AppState(
        bridgeUrl = bridge.baseUrl,
        account = cloud.session?.let { it.name.ifBlank { it.email } },
        theme = runCatching { ThemeMode.valueOf(prefs.getString("theme", "System")!!) }.getOrDefault(ThemeMode.System),
    ))
    val state: StateFlow<AppState> = _state.asStateFlow()
    private var pollJob: Job? = null
    private val signedIn get() = cloud.session != null

    init {
        viewModelScope.launch {
            mqtt.status.collect { s -> if (s != null && signedIn) _state.update { it.copy(status = s, cameraTick = System.currentTimeMillis()) } }
        }
        if (signedIn) startCloud()
        connect()
        checkForUpdates(manual = false)
    }

    fun setTheme(mode: ThemeMode) {
        prefs.edit().putString("theme", mode.name).apply()
        _state.update { it.copy(theme = mode) }
    }

    // region Updates

    /** Looks for a newer GitHub release; downloads it in the background so "Install" is one tap. */
    fun checkForUpdates(manual: Boolean) = viewModelScope.launch {
        _state.update { it.copy(update = it.update.copy(busy = manual)) }
        val r = withContext(Dispatchers.IO) { Updater.latest() }?.takeIf { Updater.isNewer(it.version, BuildConfig.VERSION_NAME) }
        _state.update { it.copy(update = it.update.copy(release = r, busy = false, checked = true)) }
        if (r != null) downloadUpdate(r)
        else if (manual) _state.update { it.copy(message = "BambuFlow ${BuildConfig.VERSION_NAME} is the latest version") }
    }

    private suspend fun downloadUpdate(r: Updater.Release) {
        _state.update { it.copy(update = it.update.copy(busy = true)) }
        val apk = withContext(Dispatchers.IO) { Updater.download(ctx, r) }
        _state.update { it.copy(update = it.update.copy(apk = apk, busy = false), error = if (apk == null) "The update download failed. Try again." else it.error) }
    }

    fun installUpdate() {
        val u = _state.value.update
        val apk = u.apk
        if (apk != null) Updater.install(ctx, apk) else u.release?.let { r -> viewModelScope.launch { downloadUpdate(r) } }
    }

    // endregion
    // region Bambu Lab account

    fun showAccount(show: Boolean) = _state.update { it.copy(showAccount = show, codeStep = if (show) it.codeStep else null) }

    fun signIn(email: String, password: String, region: String) = work("Signing in to Bambu Lab…") {
        when (val r = cloud.login(email, password, region)) {
            is BambuCloud.LoginStep.SignedIn -> onSignedIn()
            is BambuCloud.LoginStep.NeedsEmailCode -> _state.update { it.copy(codeStep = CodeStep(r.email, region, null, r.message)) }
            is BambuCloud.LoginStep.NeedsTfa -> _state.update { it.copy(codeStep = CodeStep(r.email, region, r.tfaKey, "Enter the 6-digit code from your authenticator app.")) }
        }
    }

    fun sendCode(email: String, region: String) = work("Asking Bambu Lab for a code…") {
        val r = cloud.sendEmailCode(email, region)
        _state.update { it.copy(codeStep = CodeStep(r.email, region, null, r.message)) }
    }

    fun verifyCode(code: String) = work("Checking the code…") {
        val step = _state.value.codeStep ?: return@work
        if (step.tfaKey != null) cloud.verifyTfa(step.email, step.tfaKey, code, step.region)
        else cloud.verifyEmailCode(step.email, code, step.region)
        onSignedIn()
    }

    fun cancelCode() = _state.update { it.copy(codeStep = null) }

    private fun onSignedIn() {
        val s = cloud.session ?: return
        val who = s.name.ifBlank { s.email }
        pollJob?.cancel()
        _state.update { it.copy(account = who, codeStep = null, showAccount = false, message = "Signed in as $who") }
        startCloud()
    }

    fun signOut() {
        mqtt.stop()
        cloud.signOut()
        _state.update { it.copy(account = null, devices = emptyList(), device = null, status = null, library = emptyList(), showAccount = false) }
        if (_state.value.connection == Connection.Connected) viewModelScope.launch { refreshDevices(); refreshLibrary(); startPolling() }
    }

    /** Printer list and print history from the account; live status over Bambu Cloud MQTT. */
    private fun startCloud() = viewModelScope.launch {
        runCatching { cloud.devices() }.onSuccess { devs ->
            val dev = devs.firstOrNull { it.dev_id == _state.value.device?.dev_id } ?: devs.firstOrNull()
            _state.update { it.copy(devices = devs, device = dev) }
            dev?.let { mqtt.start(viewModelScope, it.dev_id) }
        }.onFailure(::cloudFailed)
        refreshLibrary()
    }

    private fun cloudFailed(e: Throwable) {
        Log.w(TAG, "Bambu Cloud request failed", e)
        _state.update { it.copy(error = e.message, account = if (signedIn) it.account else null) }
    }

    // endregion
    // region Mac bridge

    fun connect(manualUrl: String? = null) {
        if (manualUrl != null) BridgeDiscovery.saveUrl(ctx, manualUrl)
        viewModelScope.launch {
            _state.update { it.copy(connection = Connection.Searching) }
            val found = firstReachable(BridgeDiscovery.candidates(ctx))
                ?: BridgeDiscovery.findOnNetwork(ctx)?.takeIf { probe(it) }
            if (found == null) {
                Log.w(TAG, "Mac bridge not found")
                _state.update { it.copy(connection = Connection.Offline) }
                return@launch
            }
            bridge.baseUrl = found
            _state.update { it.copy(connection = Connection.Connected, bridgeUrl = found) }
            if (!signedIn) {
                refreshDevices()
                refreshLibrary()
                startPolling()
            }
        }
    }

    private suspend fun probe(url: String): Boolean = runCatching { bridge.healthAt(url) }
        .onSuccess { h -> BridgeDiscovery.remember(ctx, url, h.tailscale_ip) }
        .onFailure { e -> Log.w(TAG, "Bridge health failed at $url: $e") }
        .isSuccess

    /** Tries every known address at once (Wi-Fi, Tailscale, emulator) and takes the first that answers. */
    private suspend fun firstReachable(candidates: List<String>): String? = coroutineScope {
        if (candidates.isEmpty()) return@coroutineScope null
        val results = Channel<String?>(candidates.size)
        val jobs = candidates.map { c -> launch { results.send(c.takeIf { probe(it) }) } }
        var found: String? = null
        for (i in candidates.indices) { found = results.receive(); if (found != null) break }
        jobs.forEach { it.cancel() }
        found
    }

    private suspend fun refreshDevices() {
        runCatching { bridge.devices() }.onSuccess { r ->
            val dev = r.devices.firstOrNull { it.dev_id == _state.value.device?.dev_id } ?: r.devices.firstOrNull()
            _state.update { it.copy(devices = r.devices, device = dev, error = r.error ?: it.error) }
        }.onFailure { e -> Log.w(TAG, "Bridge devices failed", e); _state.update { it.copy(error = e.message) } }
    }

    fun refreshLibrary() = viewModelScope.launch {
        if (signedIn) runCatching { cloud.tasks() }.onSuccess { t -> _state.update { it.copy(library = t) } }.onFailure(::cloudFailed)
        else runCatching { bridge.library() }.onSuccess { r -> _state.update { it.copy(library = r.tasks) } }
    }

    private fun startPolling() {
        pollJob?.cancel()
        pollJob = viewModelScope.launch {
            while (isActive) {
                val dev = _state.value.device
                if (dev != null) {
                    runCatching { bridge.status(dev.dev_id) }.onSuccess { s ->
                        _state.update { it.copy(status = s, cameraTick = System.currentTimeMillis()) }
                    }
                }
                delay(if (_state.value.status?.isActive == true) 4000 else 10000)
            }
        }
    }

    // endregion

    /** Live updates only while the app is on screen. */
    fun onForeground() {
        val dev = _state.value.device ?: return
        if (signedIn) mqtt.start(viewModelScope, dev.dev_id) else if (_state.value.connection == Connection.Connected) startPolling()
    }

    fun onBackground() { mqtt.stop(); pollJob?.cancel() }

    override fun onCleared() = mqtt.stop()

    fun selectDevice(d: Device) {
        _state.update { it.copy(device = d, status = null) }
        if (signedIn) mqtt.start(viewModelScope, d.dev_id) else startPolling()
    }

    fun dismissMessage() = _state.update { it.copy(message = null, error = null) }

    /** Pause, resume and the chamber light are the only printer commands; starting a print needs a confirmation. */
    fun control(action: String, lightOn: Boolean? = null) = viewModelScope.launch {
        val dev = _state.value.device ?: return@launch
        if (signedIn) {
            runCatching { mqtt.publish(dev.dev_id, CloudMqtt.controlPayload(action, lightOn)) }
                .onSuccess { _state.update { it.copy(message = "Sent", error = null) } }
                .onFailure { e -> _state.update { it.copy(error = e.message) } }
            return@launch
        }
        runCatching { bridge.control(dev.dev_id, action, lightOn) }
            .onSuccess { r -> _state.update { it.copy(message = if (r.ok) r.message ?: "Sent" else null, error = if (r.ok) null else r.error) } }
            .onFailure { e -> _state.update { it.copy(error = e.message) } }
    }

    fun lookup(query: String) = work("Looking up the model…") {
        val r = if (signedIn) cloud.lookupDesign(query.trim()) else { requireMac(); bridge.lookupDesign(query.trim()) }
        _state.update { it.copy(lookup = r) }
    }

    fun clearLookup() = _state.update { it.copy(lookup = null) }

    fun openTask(task: LibraryTask, onOpened: () -> Unit) = work("Downloading ${task.title}…") {
        requireMac()
        val src = bridge.fetchModel(task.design_id, task.instance_id, task.title)
        open(src); onOpened()
    }

    fun openInstance(designId: String, instanceId: String, title: String, onOpened: () -> Unit) = work("Downloading $title…") {
        requireMac()
        val src = bridge.fetchModel(designId, instanceId, title)
        _state.update { it.copy(lookup = null) }
        open(src); onOpened()
    }

    fun importFile(uri: Uri, onOpened: () -> Unit) = work("Sending the file to the Mac…") {
        requireMac()
        val src = bridge.upload(ctx.contentResolver, uri)
        open(src); onOpened()
    }

    fun openSource(src: Source) = open(src)

    private fun open(src: Source) = _state.update { it.copy(source = src, plate = 1, slice = null) }

    fun setPlate(p: Int) = _state.update { it.copy(plate = p, slice = null) }

    fun slice() = work("Slicing on the Mac…") {
        requireMac()
        val st = _state.value
        val src = st.source ?: return@work
        val trays: List<AmsTray> = st.status?.ams_trays ?: emptyList()
        val r = bridge.slice(src, trays)
        if (!r.ok) throw IllegalStateException(r.error ?: "Slicing failed.")
        _state.update { it.copy(slice = r, message = "Sliced: ${r.estimated_time_str}, ${"%.0f".format(r.total_weight_g)} g") }
    }

    fun print() = work("Sending to the printer…") {
        requireMac()
        val st = _state.value
        val dev = st.device ?: throw IllegalStateException("No printer found on your Bambu account.")
        val sl = st.slice ?: throw IllegalStateException("Slice the model first.")
        val r = bridge.print(dev, sl)
        if (!r.ok) throw IllegalStateException(r.error ?: "The printer didn't accept the job.")
        _state.update { it.copy(message = r.message ?: "Sent to ${dev.name}") }
    }

    fun imageTo3D(image: ByteArray, title: String, heightMm: Double, engine: String) = viewModelScope.launch {
        _state.update { it.copy(image3d = Image3DJob(state = "queued", message = "Starting…"), error = null) }
        try {
            requireMac()
            val started = bridge.startImageTo3D(image, title, heightMm, engine)
            if (!started.ok) throw IllegalStateException(started.error ?: "Couldn't start.")
            while (isActive) {
                val job = bridge.imageTo3DJob(started.job_id)
                _state.update { it.copy(image3d = job) }
                if (job.isFinished) break
                delay(1500)
            }
        } catch (e: Exception) {
            _state.update { it.copy(image3d = Image3DJob(state = "error", error = e.message ?: "Failed")) }
        }
    }

    fun resetImage3D() = _state.update { it.copy(image3d = null) }

    private fun requireMac() { if (_state.value.connection != Connection.Connected) throw IllegalStateException(MAC_NEEDED) }

    private fun work(label: String, block: suspend () -> Unit) = viewModelScope.launch {
        _state.update { it.copy(busy = label, error = null) }
        try { block() } catch (e: Exception) {
            Log.w(TAG, "$label failed", e)
            _state.update { it.copy(error = e.message ?: "Something went wrong.") }
        } finally { _state.update { it.copy(busy = null) } }
    }
}
