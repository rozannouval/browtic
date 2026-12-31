import 'package:material_ui/material_ui.dart';
import 'package:flutter/services.dart';
import 'browser.dart';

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
    ThemeData theme(Brightness light) => ThemeData(
      useMaterial3: true,
      colorScheme: ColorScheme.fromSeed(
        seedColor: const Color(0xff4257c7),
        brightness: light,
      ),
      inputDecorationTheme: InputDecorationTheme(
        filled: true,
        border: OutlineInputBorder(
          borderRadius: BorderRadius.circular(20),
          borderSide: BorderSide.none,
        ),
      ),
    );
    return MaterialApp(
      debugShowCheckedModeBanner: false,
      theme: theme(Brightness.light),
      darkTheme: theme(Brightness.dark),
      home: TaskScreen(info: info, send: send),
    );
  }
}

class TaskScreen extends StatefulWidget {
  const TaskScreen({super.key, required this.info, required this.send});
  final Map<String, String> info;
  final SendTask send;
  @override
  State<TaskScreen> createState() => _TaskState();
}

class _TaskState extends State<TaskScreen> {
  final prompt = TextEditingController();
  final backup = TextEditingController();
  final limit = TextEditingController();
  bool quiz = false, all = false, sending = false;
  String? error;
  bool get running => widget.info['running'] == 'true';
  @override
  void dispose() {
    for (final c in [prompt, backup, limit]) {
      c.dispose();
    }
    super.dispose();
  }

  Future<void> submit() async {
    if (sending) return;
    final n = limit.text.trim();
    final alt = backup.text.trim();
    String? issue;
    if (quiz &&
        n.isNotEmpty &&
        (!RegExp(r'^\d+$').hasMatch(n) ||
            (int.tryParse(n) ?? 0) <= 0 ||
            int.parse(n) > 2147483647)) {
      issue = 'Gunakan bilangan bulat positif atau kosongkan batas.';
    } else if (!quiz && prompt.text.trim().isEmpty) {
      issue = 'Masukkan alamat atau instruksi.';
    } else if (!quiz &&
        !running &&
        alt.isNotEmpty &&
        !RegExp(
          r'^(https://)?([a-zA-Z0-9-]+\.)+[a-zA-Z]{2,63}/?$',
        ).hasMatch(alt)) {
      issue = 'Masukkan nama domain tanpa path, akun atau parameter.';
    }
    setState(() {
      error = issue;
      sending = issue == null;
    });
    if (issue != null) return;
    try {
      await widget.send(
        quiz
            ? {'kind': 'quiz', 'limit': n, 'all': '$all'}
            : {
                'kind': running ? 'correct' : 'navigate',
                'goal': prompt.text.trim(),
                'backup': alt,
              },
      );
    } on PlatformException catch (e) {
      if (mounted)
        setState(() {
          sending = false;
          error = e.message;
        });
    }
  }

  @override
  Widget build(BuildContext context) {
    final colors = Theme.of(context).colorScheme;
    final text = Theme.of(context).textTheme;
    final info = widget.info;
    return Scaffold(
      appBar: AppBar(
        leading: IconButton(
          icon: const Icon(Icons.close),
          tooltip: 'Tutup',
          onPressed: SystemNavigator.pop,
        ),
        title: const Text('Browtic'),
        centerTitle: false,
      ),
      body: SafeArea(
        child: Align(
          alignment: Alignment.topCenter,
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 620),
            child: ListView(
              padding: const EdgeInsets.fromLTRB(22, 12, 22, 32),
              children: [
                Icon(
                  Icons.auto_awesome_rounded,
                  color: colors.primary,
                  size: 38,
                ),
                const SizedBox(height: 16),
                Text(
                  running ? 'Ubah arahan' : 'Tugas baru',
                  style: text.headlineMedium,
                  textAlign: TextAlign.center,
                ),
                const SizedBox(height: 6),
                Text(
                  info['host'] ?? 'Tab baru',
                  textAlign: TextAlign.center,
                  style: text.bodyMedium,
                  overflow: TextOverflow.ellipsis,
                  maxLines: 1,
                ),
                const SizedBox(height: 26),
                if (!running && info['host'] != null) ...[
                  SegmentedButton<bool>(
                    segments: const [
                      ButtonSegment(
                        value: false,
                        label: Text('Navigasi'),
                        icon: Icon(Icons.explore_outlined),
                      ),
                      ButtonSegment(
                        value: true,
                        label: Text('Soal'),
                        icon: Icon(Icons.checklist_rounded),
                      ),
                    ],
                    selected: {quiz},
                    showSelectedIcon: false,
                    onSelectionChanged: (s) => setState(() {
                      quiz = s.first;
                      error = null;
                    }),
                  ),
                  const SizedBox(height: 20),
                ],
                if (quiz) ...[
                  SwitchListTile(
                    contentPadding: EdgeInsets.zero,
                    title: const Text('Semua halaman dari sini'),
                    subtitle: Text(
                      all
                          ? 'Ikuti tombol Berikutnya yang aman.'
                          : 'Hanya halaman ini.',
                    ),
                    value: all,
                    onChanged: (v) => setState(() => all = v),
                  ),
                  TextField(
                    controller: limit,
                    keyboardType: TextInputType.number,
                    decoration: const InputDecoration(
                      labelText: 'Maksimal soal kosong',
                      hintText: 'Semua',
                    ),
                  ),
                  const SizedBox(height: 16),
                  Text(
                    info['provider'] ?? 'Pilih model',
                    style: text.titleMedium,
                  ),
                  Text(
                    RegExp(r'^(Cloud|Laptop)').hasMatch(info['provider'] ?? '')
                        ? 'Teks, pilihan dan gambar soal akan dikirim ke model ini. Periksa hasil sebelum mengirim sendiri.'
                        : 'Jawaban yang sudah ada dilewati. Periksa hasil sebelum mengirim sendiri.',
                  ),
                ] else ...[
                  TextField(
                    controller: prompt,
                    minLines: 3,
                    maxLines: 6,
                    maxLength: 1000,
                    decoration: InputDecoration(
                      labelText: running ? 'Arahan baru' : 'Tujuan',
                      hintText: running
                          ? 'Ganti domain ke contoh.org'
                          : 'Buka situs atau cari halaman tertentu',
                      alignLabelWithHint: true,
                    ),
                  ),
                  if (!running)
                    TextField(
                      controller: backup,
                      autocorrect: false,
                      keyboardType: TextInputType.url,
                      decoration: const InputDecoration(
                        labelText: 'Domain cadangan (opsional)',
                        hintText: 'contoh.org',
                        prefixIcon: Icon(Icons.alt_route_rounded),
                      ),
                    ),
                  const SizedBox(height: 18),
                  Text(
                    running
                        ? 'Tugas tetap berjalan di tab ini. Alamat baru menggantikan domain lama.'
                        : 'Jika situs gagal dimuat, Browtic dapat membuka cadangan pilihan Anda. Alamat baru dari pencarian memerlukan konfirmasi.',
                    style: text.bodyMedium?.copyWith(
                      color: colors.onSurfaceVariant,
                    ),
                  ),
                  const SizedBox(height: 8),
                  const Text('Masukkan data login langsung di situs.'),
                ],
                if (error != null)
                  Padding(
                    padding: const EdgeInsets.only(top: 12),
                    child: Text(error!, style: TextStyle(color: colors.error)),
                  ),
                const SizedBox(height: 24),
                FilledButton.icon(
                  onPressed: sending ? null : submit,
                  style: FilledButton.styleFrom(
                    minimumSize: const Size.fromHeight(56),
                  ),
                  label: Text(
                    running
                        ? 'Perbarui tugas'
                        : (quiz ? 'Mulai mengerjakan' : 'Mulai navigasi'),
                  ),
                  icon: const Icon(Icons.arrow_forward_rounded),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}
