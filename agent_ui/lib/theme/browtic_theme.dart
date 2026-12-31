import 'package:material_ui/material_ui.dart';

ThemeData buildBrowticTheme({
  required Brightness brightness,
  Color seed = const Color(0xff4257c7),
  Color? primaryOverride,
  Color? scaffoldBackground,
}) {
  final base = ColorScheme.fromSeed(seedColor: seed, brightness: brightness);
  final scheme = primaryOverride == null ? base : base.copyWith(primary: primaryOverride);
  return ThemeData(
    useMaterial3: true,
    colorScheme: scheme,
    scaffoldBackgroundColor: scaffoldBackground ?? scheme.surface,
    inputDecorationTheme: InputDecorationTheme(
      filled: true,
      fillColor: scheme.surfaceContainerHigh,
      border: OutlineInputBorder(
        borderRadius: BorderRadius.circular(20),
        borderSide: BorderSide.none,
      ),
    ),
  );
}

String formatBytes(int value) {
  const units = ['B', 'KB', 'MB', 'GB', 'TB'];
  var bytes = value.toDouble();
  var i = 0;
  while (bytes >= 1024 && i < units.length - 1) {
    bytes /= 1024;
    i++;
  }
  return '${bytes.toStringAsFixed(i == 0 || bytes >= 10 ? 0 : 1)} ${units[i]}';
}
