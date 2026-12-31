package id.browtic.mobile

import android.app.Activity
import android.content.Context
import android.content.Intent
import id.browtic.mobile.agent.Domains
import id.browtic.mobile.ui.flutter.BrowserEngineHost
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel

/** A separate, unexported Flutter surface sharing the browser Dart VM snapshot. */
class AgentActivity : FlutterActivity() {
    override fun provideFlutterEngine(context: Context): FlutterEngine =
        BrowserEngineHost.createAgentEngine(context)

    override fun shouldDestroyEngineWithHost(): Boolean = true

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, "id.browtic.mobile/agent")
            .setMethodCallHandler { call, result ->
                when (call.method) {
                    "context" -> result.success(listOf("running", "host", "provider", "autoFill").mapNotNull { name ->
                        intent.getStringExtra(name)?.let { name to it }
                    }.toMap())
                    "run" -> {
                        val backup = call.argument<String>("backup").orEmpty()
                        val url = Domains.preferred(backup)
                        if (backup.isNotBlank() && url == null) {
                            result.error("invalid", "Alamat cadangan tidak valid.", null)
                            return@setMethodCallHandler
                        }
                        val data = Intent().putExtra("tab", intent.getIntExtra("tab", -1))
                            .putExtra("epoch", intent.getLongExtra("epoch", -1L))
                            .putExtra("backup", url)
                        for (key in listOf("kind", "goal", "all", "limit", "write")) {
                            data.putExtra(key, call.argument<String>(key))
                        }
                        setResult(Activity.RESULT_OK, data)
                        result.success(null)
                        finish()
                    }
                    else -> result.notImplemented()
                }
            }
    }
}
