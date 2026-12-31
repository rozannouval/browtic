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
import io.flutter.embedding.engine.FlutterEngineGroup
import io.flutter.embedding.engine.dart.DartExecutor
import io.flutter.plugin.common.MethodChannel
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// One engine group per process. Android runs private tabs in a separate process.
private object BrowserEngines {
    private var group: FlutterEngineGroup? = null
    fun create(context: Context) = (group ?: FlutterEngineGroup(context.applicationContext).also { group = it })
        .createAndRunEngine(context, DartExecutor.DartEntrypoint(
            FlutterInjector.instance().flutterLoader().findAppBundlePath(), "browserMain"
        ))
}

/** Flutter owns layout and editing. The native host validates actions against its current snapshot. */
@Composable
internal fun BrowserPane(
    state: Map<String, Any?>,
    icons: Map<String, Bitmap>,
    modifier: Modifier = Modifier,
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
        update = { it.bind(snapshot, icons, onAction) }
    )
}

private class PaneView(
    context: Context,
    private val setBackAction: ((() -> Unit)?) -> Unit
) : FrameLayout(context) {
    private val engine = BrowserEngines.create(context)
    // Texture rendering keeps the toolbar, HUD and overlays above the embedded surface.
    private val view = FlutterView(context, FlutterTextureView(context))
    private val channel = MethodChannel(engine.dartExecutor.binaryMessenger, "id.browtic.mobile/browser")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var ready = false
    private var state: Map<String, Any?> = emptyMap()
    private var icons: Map<String, Bitmap> = emptyMap()
    private var action: ((String, String) -> Unit)? = null
    private var lifecycle: Lifecycle? = null
    private val observer = LifecycleEventObserver { _, event ->
        when (event) {
            Lifecycle.Event.ON_RESUME -> engine.lifecycleChannel.appIsResumed()
            Lifecycle.Event.ON_PAUSE -> engine.lifecycleChannel.appIsInactive()
            Lifecycle.Event.ON_STOP -> engine.lifecycleChannel.appIsPaused()
            else -> Unit
        }
    }

    init {
        addView(view, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        view.attachToFlutterEngine(engine)
        channel.setMethodCallHandler { call, result ->
            val value = call.arguments as? String ?: ""
            when (call.method) {
                "ready" -> {
                    ready = true
                    result.success(state)
                }
                "sheet" -> {
                    setBackAction(if (value == "open") ({ engine.navigationChannel.popRoute() }) else null)
                    result.success(null)
                }
                "icon" -> {
                    val bitmap = icons[value]
                    if (bitmap == null) result.success(null)
                    else scope.launch {
                        val bytes = withContext(Dispatchers.Default) {
                            runCatching {
                                val out = ByteArrayOutputStream()
                                if (bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) out.toByteArray() else null
                            }.getOrNull()
                        }
                        result.success(bytes)
                    }
                }
                else -> {
                    result.success(null)
                    action?.invoke(call.method, value)
                }
            }
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        lifecycle = findViewTreeLifecycleOwner()?.lifecycle
        lifecycle?.addObserver(observer) ?: engine.lifecycleChannel.appIsResumed()
    }

    override fun onDetachedFromWindow() {
        lifecycle?.removeObserver(observer)
        lifecycle = null
        super.onDetachedFromWindow()
    }

    fun bind(next: Map<String, Any?>, cache: Map<String, Bitmap>, handler: (String, String) -> Unit) {
        action = handler
        val changed = state != next
        val iconsChanged = cache !== icons
        icons = cache
        state = next
        if (ready && changed) channel.invokeMethod("update", state)
        if (ready && iconsChanged) channel.invokeMethod("icons", null)
    }

    fun dispose() {
        lifecycle?.removeObserver(observer)
        setBackAction(null)
        scope.cancel()
        action = null
        channel.setMethodCallHandler(null)
        view.detachFromFlutterEngine()
        engine.lifecycleChannel.appIsDetached()
        engine.destroy()
    }
}
