import 'package:material_ui/material_ui.dart';
import 'package:flutter/services.dart';
import 'browser.dart';
import 'screens/task_screen.dart';
import 'theme/browtic_theme.dart';

export 'screens/task_screen.dart';

@pragma('vm:entry-point')
void browserMain() {
  WidgetsFlutterBinding.ensureInitialized();
  runApp(const BrowserBridge());
}

const channel = MethodChannel('id.browtic.mobile/agent');

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  final info = await channel.invokeMapMethod<String, String>('context') ?? {};
  runApp(
    AgentApp(
      info: info,
      send: (data) => channel.invokeMethod<void>('run', data),
    ),
  );
}

typedef SendTask = Future<void> Function(Map<String, String> data);

class AgentApp extends StatelessWidget {
  const AgentApp({super.key, required this.info, required this.send});
  final Map<String, String> info;
  final SendTask send;

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      debugShowCheckedModeBanner: false,
      theme: buildBrowticTheme(brightness: Brightness.light),
      darkTheme: buildBrowticTheme(brightness: Brightness.dark),
      home: TaskScreen(info: info, send: send),
    );
  }
}
