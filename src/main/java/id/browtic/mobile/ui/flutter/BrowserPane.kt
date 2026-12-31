package id.browtic.mobile.ui.flutter

import android.content.Context
import android.graphics.Bitmap
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.findViewTreeLifecycleOwner
import io.flutter.FlutterInjector
import io.flutter.embedding.android.FlutterTextureView
import io.flutter.embedding.android.FlutterView
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.embedding.engine.FlutterEngineGroup
import io.flutter.embedding.engine.dart.DartExecutor
import io.flutter.plugin.common.MethodChannel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/** Tracks attached embedded Flutter panes so overlays cleanly hand the single engine back to the pane beneath. */
internal class PaneOwnerStack<T : Any> {
    private val stack = mutableListOf<T>()
    val top: T? get() = stack.lastOrNull()

    fun push(owner: T): Pair<T?, T> {
        val prev = stack.lastOrNull()
        stack.removeAll { it === owner }
        stack.add(owner)
        return prev to owner
    }

    fun remove(owner: T): Pair<Boolean, T?> {
        val wasTop = stack.lastOrNull() === owner
        stack.removeAll { it === owner }
        return wasTop to stack.lastOrNull()
    }

    fun clear(): List<T> {
        val copy = stack.toList()
        stack.clear()
        return copy
    }
}

/** Ensures FlutterLoader is initialized before reading flutterApplicationInfo.flutterAssetsDir. */
internal fun initFlutterAndFindBundle(
    isInitialized: () -> Boolean,
    startInit: () -> Unit,
    finishInit: () -> Unit,
    ensureGroup: () -> Unit,
    findBundle: () -> String
): String {
    if (!isInitialized()) {
        startInit()
        finishInit()
    }
    ensureGroup()
    return findBundle()
}

/**
 * Process-wide engine group and single cached browser UI engine.
 * Android runs incognito tabs in a separate process, preserving strict isolation.
 */
internal object BrowserEngineHost {
    private var group: FlutterEngineGroup? = null
    private var browserEngine: FlutterEngine? = null
    private var browserChannel: MethodChannel? = null
    private val owners = PaneOwnerStack<PaneView>()
    private val activeOwner: PaneView? get() = owners.top
    var dartReady: Boolean = false
        private set

    private fun prepareEngineGroup(context: Context): Pair<FlutterEngineGroup, String> {
        val appCtx = context.applicationContext
        val loader = FlutterInjector.instance().flutterLoader()
        val appBundle = initFlutterAndFindBundle(
            isInitialized = { loader.initialized() },
            startInit = { loader.startInitialization(appCtx) },
            finishInit = { loader.ensureInitializationComplete(appCtx, null) },
            ensureGroup = {
                if (group == null) group = FlutterEngineGroup(appCtx)
            },
            findBundle = { loader.findAppBundlePath() }
        )
        return group!! to appBundle
    }

    fun ensureBrowserEngine(context: Context): FlutterEngine {
        browserEngine?.let { return it }
        val (grp, appBundle) = prepareEngineGroup(context)
        val eng = grp.createAndRunEngine(
            context.applicationContext,
            DartExecutor.DartEntrypoint(appBundle, "browserMain")
        )
        browserEngine = eng
        dartReady = false
        browserChannel = MethodChannel(eng.dartExecutor.binaryMessenger, "id.browtic.mobile/browser").also { ch ->
            ch.setMethodCallHandler { call, result ->
                val owner = activeOwner
                if (owner != null) {
                    owner.handleMethodCall(call.method, call.arguments, result)
                } else {
                    when (call.method) {
                        "ready" -> {
                            dartReady = true
                            result.success(emptyMap<String, Any?>())
                        }
                        "icon", "thumb" -> result.success(null)
                        else -> result.success(null)
                    }
                }
            }
        }
        return eng
    }

    fun markReady() {
        dartReady = true
    }

    private fun activateTop(owner: PaneView, engine: FlutterEngine) {
        if (!owner.flutterView.isAttachedToFlutterEngine) {
            owner.flutterView.attachToFlutterEngine(engine)
        }
        runCatching { engine.lifecycleChannel.appIsResumed() }
        pushStateIfReady(owner)
        pushIconsIfReady(owner)
        pushThumbsIfReady(owner)
    }

    fun attach(owner: PaneView) {
        val engine = ensureBrowserEngine(owner.context)
        val (prev, _) = owners.push(owner)
        if (prev != null && prev !== owner) {
            prev.detachSurfaceOnly()
        }
        activateTop(owner, engine)
    }

    fun detach(owner: PaneView) {
        val (wasTop, nextTop) = owners.remove(owner)
        if (!wasTop) return
        owner.detachSurfaceOnly()
        val engine = browserEngine ?: return
        if (nextTop != null) {
            activateTop(nextTop, engine)
        } else {
            runCatching { engine.lifecycleChannel.appIsInactive() }
        }
    }

    fun pushStateIfReady(owner: PaneView) {
        if (activeOwner === owner && dartReady) {
            browserChannel?.invokeMethod("update", owner.currentState)
        }
    }

    fun pushIconsIfReady(owner: PaneView) {
        if (activeOwner === owner && dartReady) {
            browserChannel?.invokeMethod("icons", null)
        }
    }

    fun pushThumbsIfReady(owner: PaneView) {
        if (activeOwner === owner && dartReady) {
            browserChannel?.invokeMethod("thumbs", null)
        }
    }

    fun popRoute() {
        browserEngine?.navigationChannel?.popRoute()
    }

    fun onLifecycleEvent(owner: PaneView, event: Lifecycle.Event) {
        if (activeOwner !== owner) return
        val eng = browserEngine ?: return
        runCatching {
            when (event) {
                Lifecycle.Event.ON_RESUME -> eng.lifecycleChannel.appIsResumed()
                Lifecycle.Event.ON_PAUSE -> eng.lifecycleChannel.appIsInactive()
                Lifecycle.Event.ON_STOP -> eng.lifecycleChannel.appIsPaused()
                else -> Unit
            }
        }
    }

    /** Creates a lightweight group-shared engine for modal AgentActivity (shares Dart VM snapshot). */
    fun createAgentEngine(context: Context): FlutterEngine {
        val (grp, appBundle) = prepareEngineGroup(context)
        return grp.createAndRunEngine(
            context,
            DartExecutor.DartEntrypoint(appBundle, "main")
        )
    }

    fun release() {
        owners.clear().forEach { it.detachSurfaceOnly() }
        browserChannel?.setMethodCallHandler(null)
        browserChannel = null
        dartReady = false
        browserEngine?.let { eng ->
            runCatching {
                eng.lifecycleChannel.appIsDetached()
                eng.destroy()
            }
        }
        browserEngine = null
        group = null
    }
}

/** Flutter owns layout and editing. The native host validates actions against its current snapshot. */
@Composable
internal fun BrowserPane(
    state: Map<String, Any?>,
    icons: Map<String, Bitmap>,
    modifier: Modifier = Modifier,
    thumbnails: Map<String, Bitmap> = emptyMap(),
    onAction: (String, String) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val snapshot = remember(state, colors) {
        state + mapOf(
            "dark" to (colors.background.luminance() < 0.5f),
            "background" to colors.background.toArgb(),
            "primary" to colors.primary.toArgb()
        )
    }
    // FlutterView is embedded, so FlutterActivity cannot forward system Back for us.
    var popSheet by remember { mutableStateOf<(() -> Unit)?>(null) }
    BackHandler(enabled = popSheet != null) {
        val pop = popSheet
        popSheet = null
        pop?.invoke()
    }
    AndroidView(
        factory = { context -> PaneView(context) { popSheet = it } },
        modifier = modifier.fillMaxSize().background(colors.background),
        onRelease = { it.dispose() },
        update = { it.bind(snapshot, icons, thumbnails, onAction) }
    )
}

internal class PaneView(
    context: Context,
    private val setBackAction: ((() -> Unit)?) -> Unit
) : FrameLayout(context) {
    // Texture rendering keeps the toolbar, HUD and overlays above the embedded surface.
    internal val flutterView = FlutterView(context, FlutterTextureView(context))
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    var currentState: Map<String, Any?> = emptyMap()
        private set
    private var icons: Map<String, Bitmap> = emptyMap()
    private var thumbnails: Map<String, Bitmap> = emptyMap()
    private var action: ((String, String) -> Unit)? = null
    private var lifecycle: Lifecycle? = null
    private val observer = LifecycleEventObserver { _, event ->
        BrowserEngineHost.onLifecycleEvent(this, event)
    }

    init {
        isFocusable = false
        isFocusableInTouchMode = false
        addView(flutterView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    internal fun detachSurfaceOnly() {
        if (flutterView.isAttachedToFlutterEngine) {
            flutterView.detachFromFlutterEngine()
        }
    }

    internal fun handleMethodCall(method: String, arguments: Any?, result: MethodChannel.Result) {
        val value = arguments as? String ?: ""
        when (method) {
            "ready" -> {
                BrowserEngineHost.markReady()
                result.success(currentState)
            }
            "sheet" -> {
                setBackAction(if (value == "open") ({ BrowserEngineHost.popRoute() }) else null)
                result.success(null)
            }
            "icon" -> encodeBitmapAsync(icons[value], Bitmap.CompressFormat.PNG, 100, result)
            "thumb" -> encodeBitmapAsync(thumbnails[value], Bitmap.CompressFormat.JPEG, 78, result)
            else -> {
                result.success(null)
                action?.invoke(method, value)
            }
        }
    }

    private fun encodeBitmapAsync(
        bitmap: Bitmap?,
        format: Bitmap.CompressFormat,
        quality: Int,
        result: MethodChannel.Result
    ) {
        if (bitmap == null || bitmap.isRecycled) {
            result.success(null)
            return
        }
        scope.launch {
            val bytes = withContext(Dispatchers.Default) {
                runCatching {
                    val out = ByteArrayOutputStream()
                    if (!bitmap.isRecycled && bitmap.compress(format, quality, out)) out.toByteArray() else null
                }.getOrNull()
            }
            result.success(bytes)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        BrowserEngineHost.attach(this)
        lifecycle = findViewTreeLifecycleOwner()?.lifecycle
        lifecycle?.addObserver(observer)
    }

    override fun onDetachedFromWindow() {
        lifecycle?.removeObserver(observer)
        lifecycle = null
        BrowserEngineHost.detach(this)
        super.onDetachedFromWindow()
    }

    fun bind(
        next: Map<String, Any?>,
        iconCache: Map<String, Bitmap>,
        thumbCache: Map<String, Bitmap>,
        handler: (String, String) -> Unit
    ) {
        action = handler
        val changed = currentState != next
        val iconsChanged = iconCache !== icons
        val thumbsChanged = thumbCache !== thumbnails
        icons = iconCache
        thumbnails = thumbCache
        currentState = next
        if (changed) BrowserEngineHost.pushStateIfReady(this)
        if (iconsChanged) BrowserEngineHost.pushIconsIfReady(this)
        if (thumbsChanged) BrowserEngineHost.pushThumbsIfReady(this)
    }

    fun dispose() {
        lifecycle?.removeObserver(observer)
        lifecycle = null
        setBackAction(null)
        scope.cancel()
        action = null
        BrowserEngineHost.detach(this)
    }
}
