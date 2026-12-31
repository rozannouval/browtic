import 'package:material_ui/material_ui.dart';
import 'package:flutter/services.dart';
import 'screens/chat_screen.dart';
import 'screens/settings_ai_screen.dart';
import 'screens/settings_screen.dart';
import 'screens/tabs_screen.dart';
import 'theme/browtic_theme.dart';

part 'maintenance.dart';

typedef Send = void Function(String name, [String? value]);
typedef Snapshot = Map<Object?, Object?>;
const bridge = MethodChannel('id.browtic.mobile/browser');

class BrowserBridge extends StatefulWidget {
  const BrowserBridge({super.key});
  @override
  State<BrowserBridge> createState() => _BrowserBridgeState();
}

class _BrowserBridgeState extends State<BrowserBridge> {
  Snapshot data = {};
  final icons = <String, Future<Uint8List?>>{};
  final thumbs = <String, Future<Uint8List?>>{};
  int epoch = 0;
  int thumbEpoch = 0;

  @override
  void initState() {
    super.initState();
    bridge.setMethodCallHandler((call) async {
      if (!mounted) return;
      if (call.method == 'update') {
        setState(() => data = call.arguments as Snapshot);
      } else if (call.method == 'icons') {
        icons.clear();
        setState(() => epoch++);
      } else if (call.method == 'thumbs') {
        thumbs.clear();
        setState(() => thumbEpoch++);
      }
    });
    bridge.invokeMapMethod<Object?, Object?>('ready').then((first) {
      if (mounted && data.isEmpty && first != null) {
        setState(() => data = first);
      }
    });
  }

  @override
  void dispose() {
    bridge.setMethodCallHandler(null);
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    if (data.isEmpty) return const SizedBox.shrink();
    return BrowserApp(
      data: data,
      send: (name, [value]) => bridge.invokeMethod<void>(name, value),
      icon: (host) => icons.putIfAbsent(
        host,
        () => bridge.invokeMethod<Uint8List>('icon', host),
      ),
      iconEpoch: epoch,
      thumb: (tabId) => thumbs.putIfAbsent(
        tabId,
        () => bridge.invokeMethod<Uint8List>('thumb', tabId),
      ),
      thumbEpoch: thumbEpoch,
    );
  }
}

typedef IconLoader = Future<Uint8List?> Function(String host);

class BrowserApp extends StatelessWidget {
  const BrowserApp({
    super.key,
    required this.data,
    required this.send,
    this.icon,
    this.iconEpoch = 0,
    this.thumb,
    this.thumbEpoch = 0,
  });
  final Snapshot data;
  final Send send;
  final IconLoader? icon;
  final int iconEpoch;
  final IconLoader? thumb;
  final int thumbEpoch;

  @override
  Widget build(BuildContext context) {
    final dark = data['dark'] == true;
    final primary = Color(data['primary'] as int? ?? 0xff4358bf);
    final bg = data['background'] == null ? null : Color(data['background'] as int);
    final page = data['page'] as String? ?? '';
    return MaterialApp(
      debugShowCheckedModeBanner: false,
      theme: buildBrowticTheme(
        brightness: dark ? Brightness.dark : Brightness.light,
        seed: primary,
        primaryOverride: primary,
        scaffoldBackground: bg,
      ),
      // The Android host has already applied system bar and keyboard insets.
      home: Scaffold(
        resizeToAvoidBottomInset: false,
        body: switch (page) {
          'home' => _Home(app: this),
          'history' || 'bookmarks' => _Library(app: this),
          'downloads' => _Downloads(app: this),
          'clear' => _ClearData(app: this),
          'tabs' => TabsScreen(
              data: data,
              send: send,
              thumb: thumb,
              thumbEpoch: thumbEpoch,
              favicon: favicon,
            ),
          'chat' => ChatScreen(data: data, send: send),
          'settings_agent' || 'settings_offline' || 'settings_model_edit' =>
            SettingsAiView(data: data, send: send),
          _ when page.startsWith('settings_') => SettingsPageView(data: data, send: send),
          _ => const SizedBox.shrink(),
        },
      ),
    );
  }

  List<Snapshot> get items => (data['items'] as List? ?? []).cast<Snapshot>();
  Widget favicon(Snapshot item, double size) {
    final host = item['host'] as String;
    final label = (item['title'] as String).trim();
    final letter = (label.isEmpty ? host : label).characters
        .take(1)
        .toString()
        .toUpperCase();
    return Builder(
      builder: (context) {
        final c = Theme.of(context).colorScheme;
        final fallback = host == 'demo.invalid'
            ? Icon(Icons.checklist_rounded, color: c.primary, size: size * .54)
            : Text(
                letter,
                style: TextStyle(
                  fontWeight: FontWeight.w600,
                  fontSize: size * .42,
                  color: c.onSecondaryContainer,
                ),
              );
        return ExcludeSemantics(
          child: Container(
            height: size,
            width: size,
            alignment: Alignment.center,
            decoration: BoxDecoration(
              color: c.secondaryContainer,
              shape: BoxShape.circle,
            ),
            child: icon == null || host.isEmpty
                ? fallback
                : FutureBuilder<Uint8List?>(
                    key: ValueKey((host, iconEpoch)),
                    future: icon!(host),
                    builder: (context, snapshot) => snapshot.data == null
                        ? fallback
                        : Image.memory(
                            snapshot.data!,
                            width: size * .58,
                            height: size * .58,
                            errorBuilder: (_, _, _) => fallback,
                          ),
                  ),
          ),
        );
      },
    );
  }
}

class _Home extends StatefulWidget {
  const _Home({required this.app});
  final BrowserApp app;
  @override
  State<_Home> createState() => _HomeState();
}

class _HomeState extends State<_Home> {
  final query = TextEditingController();
  bool ai = false;
  bool get private => widget.app.data['private'] == true;
  bool get agent => ai && !private;

  void receiveVoice() {
    final text = widget.app.data['voice'] as String?;
    if (text == null || text.isEmpty) return;
    query.value = TextEditingValue(
      text: text,
      selection: TextSelection.collapsed(offset: text.length),
    );
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted && widget.app.data['voice'] == text)
        widget.app.send('consumed', text);
    });
  }

  @override
  void initState() {
    super.initState();
    receiveVoice();
  }

  @override
  void didUpdateWidget(_Home old) {
    super.didUpdateWidget(old);
    final tabChanged = widget.app.data['tabId'] != old.app.data['tabId'];
    final profileChanged = widget.app.data['profile'] != old.app.data['profile'];
    if (private != (old.app.data['private'] == true) || tabChanged || profileChanged) {
      query.clear();
      ai = false;
    }
    if (widget.app.data['voice'] != old.app.data['voice']) receiveVoice();
  }

  @override
  void dispose() {
    query.dispose();
    super.dispose();
  }

  void submit() {
    final text = query.text.trim();
    if (text.isEmpty) return;
    FocusScope.of(context).unfocus();
    query.clear();
    widget.app.send(agent ? 'submit' : 'search', text);
  }

  Future<void> shortcutMenu(Snapshot item) async {
    widget.app.send('sheet', 'open');
    final op = await showModalBottomSheet<String>(
      context: context,
      showDragHandle: true,
      builder: (sheet) => SafeArea(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            ListTile(
              title: Text(item['title'] as String),
              subtitle: Text(item['host'] as String),
            ),
            ListTile(
              leading: const Icon(Icons.push_pin_outlined),
              title: Text(
                item['pinned'] == true ? 'Lepas sematan' : 'Sematkan',
              ),
              onTap: () => Navigator.pop(sheet, 'pin'),
            ),
            ListTile(
              leading: const Icon(Icons.remove_circle_outline),
              title: const Text('Hapus pintasan'),
              onTap: () => Navigator.pop(sheet, 'remove'),
            ),
          ],
        ),
      ),
    );
    if (!mounted) return;
    widget.app.send('sheet', 'close');
    if (!private && op != null) widget.app.send(op, item['host'] as String);
  }

  Widget shortcut(Snapshot item, double width) {
    final c = Theme.of(context).colorScheme;
    return SizedBox(
      width: width,
      child: InkWell(
        onTap: () => widget.app.send('open', item['host'] as String),
        onLongPress: () => shortcutMenu(item),
        borderRadius: BorderRadius.circular(20),
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 4, vertical: 10),
          child: Column(
            children: [
              Stack(
                clipBehavior: Clip.none,
                children: [
                  widget.app.favicon(item, 50),
                  if (item['pinned'] == true)
                    Positioned(
                      right: -3,
                      bottom: -2,
                      child: CircleAvatar(
                        radius: 10,
                        backgroundColor: c.primary,
                        child: Icon(
                          Icons.push_pin_rounded,
                          semanticLabel: 'Disematkan',
                          color: c.onPrimary,
                          size: 13,
                        ),
                      ),
                    ),
                ],
              ),
              const SizedBox(height: 9),
              Text(
                item['title'] as String,
                style: Theme.of(context).textTheme.labelMedium,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
              ),
            ],
          ),
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final app = widget.app;
    final data = app.data;
    final theme = Theme.of(context);
    final c = theme.colorScheme;
    return LayoutBuilder(
      builder: (context, bounds) {
        final compact = bounds.maxHeight < 440;
        return SingleChildScrollView(
          keyboardDismissBehavior: ScrollViewKeyboardDismissBehavior.onDrag,
          child: Center(
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 640),
              child: Padding(
                padding: EdgeInsets.fromLTRB(18, compact ? 16 : 56, 18, 28),
                child: Column(
                  children: [
                    Row(
                      mainAxisAlignment: MainAxisAlignment.center,
                      children: [
                        Icon(
                          private
                              ? Icons.visibility_off_outlined
                              : Icons.explore_rounded,
                          size: compact ? 30 : 42,
                          color: c.primary,
                        ),
                        const SizedBox(width: 10),
                        Flexible(
                          child: Text(
                            private ? 'Samaran' : 'Browtic',
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                            style: theme.textTheme.displaySmall?.copyWith(
                              fontSize: compact ? 28 : 39,
                              fontWeight: FontWeight.w600,
                              letterSpacing: -1.6,
                            ),
                          ),
                        ),
                      ],
                    ),
                    if (private)
                      const Padding(
                        padding: EdgeInsets.only(top: 10),
                        child: Text(
                          'Riwayat tab ini tidak disimpan.',
                          textAlign: TextAlign.center,
                        ),
                      ),
                    SizedBox(height: compact ? 18 : 32),
                    Material(
                      color: agent
                          ? c.primaryContainer
                          : c.surfaceContainerHigh,
                      borderRadius: BorderRadius.circular(32),
                      child: Row(
                        children: [
                          Padding(
                            padding: const EdgeInsets.only(left: 18, right: 12),
                            child: Icon(
                              agent
                                  ? Icons.auto_awesome_rounded
                                  : Icons.search_rounded,
                              color: c.onSurfaceVariant,
                            ),
                          ),
                          Expanded(
                            child: TextField(
                              controller: query,
                              enableSuggestions: !private,
                              autocorrect: !private,
                              enableIMEPersonalizedLearning: !private,
                              textInputAction: TextInputAction.go,
                              onSubmitted: (_) => submit(),
                              decoration: InputDecoration(
                                border: InputBorder.none,
                                hintMaxLines: 1,
                                hintText: agent
                                    ? 'Beri instruksi ke agen'
                                    : 'Cari di ${data['engine']} atau ketik URL',
                                hintStyle: TextStyle(
                                  color: c.onSurfaceVariant,
                                  fontSize: 15,
                                  overflow: TextOverflow.ellipsis,
                                ),
                                contentPadding: const EdgeInsets.symmetric(
                                  vertical: 19,
                                ),
                              ),
                            ),
                          ),
                          ValueListenableBuilder<TextEditingValue>(
                            valueListenable: query,
                            builder: (_, value, _) => value.text.trim().isEmpty
                                ? IconButton(
                                    tooltip: 'Suara',
                                    onPressed: () => app.send('voice'),
                                    icon: const Icon(Icons.mic_none_rounded),
                                  )
                                : IconButton.filled(
                                    tooltip: agent ? 'Jalankan tugas' : 'Buka',
                                    onPressed: submit,
                                    icon: const Icon(
                                      Icons.arrow_upward_rounded,
                                    ),
                                  ),
                          ),
                          const SizedBox(width: 6),
                        ],
                      ),
                    ),
                    const SizedBox(height: 14),
                    Wrap(
                      spacing: 8,
                      runSpacing: 4,
                      alignment: WrapAlignment.center,
                      children: [
                        if (!private)
                          FilterChip(
                            showCheckmark: false,
                            avatar: const Icon(
                              Icons.auto_awesome_rounded,
                              size: 18,
                            ),
                            selected: agent,
                            label: Text(
                              agent ? 'AI · ${data['mode']}' : 'Mode AI',
                            ),
                            onSelected: (v) => setState(() => ai = v),
                          ),
                        ActionChip(
                          avatar: Icon(
                            private
                                ? Icons.public_rounded
                                : Icons.visibility_off_outlined,
                            size: 18,
                          ),
                          label: Text(private ? 'Biasa' : 'Samaran'),
                          onPressed: () => app.send('switch'),
                        ),
                        ActionChip(
                          avatar: const Icon(Icons.download_rounded, size: 18),
                          label: const Text('Unduhan'),
                          onPressed: () => app.send('downloads'),
                        ),
                      ],
                    ),
                    if (!private) ...[
                      const SizedBox(height: 16),
                      Row(
                        children: [
                          Expanded(
                            child: TextButton.icon(
                              onPressed: () => app.send('tasks'),
                              icon: const Icon(
                                Icons.add_circle_outline_rounded,
                              ),
                              label: const Text('Tugas baru'),
                            ),
                          ),
                          if (data['chat'] == true)
                            Expanded(
                              child: TextButton.icon(
                                onPressed: () => app.send('chat'),
                                icon: const Icon(Icons.forum_outlined),
                                label: const Text('Chat AI'),
                              ),
                            ),
                        ],
                      ),
                      const SizedBox(height: 16),
                      LayoutBuilder(
                        builder: (_, box) {
                          final cols =
                              (box.maxWidth /
                                      (82 *
                                          MediaQuery.textScalerOf(
                                            context,
                                          ).scale(1)))
                                  .floor()
                                  .clamp(2, 6);
                          return Wrap(
                            alignment: WrapAlignment.start,
                            children: [
                              for (final item in app.items)
                                shortcut(item, box.maxWidth / cols),
                            ],
                          );
                        },
                      ),
                    ],
                  ],
                ),
              ),
            ),
          ),
        );
      },
    );
  }
}

class _Library extends StatefulWidget {
  const _Library({required this.app});
  final BrowserApp app;
  @override
  State<_Library> createState() => _LibraryState();
}

class _LibraryState extends State<_Library> {
  String query = '';
  @override
  Widget build(BuildContext context) {
    final app = widget.app;
    final history = app.data['page'] == 'history';
    final c = Theme.of(context).colorScheme;
    final entries = app.items
        .where(
          (item) => [
            'title',
            'url',
          ].any((key) => (item[key] as String).toLowerCase().contains(query)),
        )
        .toList();
    return CustomScrollView(
      keyboardDismissBehavior: ScrollViewKeyboardDismissBehavior.onDrag,
      slivers: [
        SliverAppBar.large(
          title: Text(history ? 'Histori' : 'Bookmark'),
          leading: IconButton(
            tooltip: 'Kembali',
            icon: const Icon(Icons.arrow_back),
            onPressed: () => app.send('back'),
          ),
          actions: [
            if (history)
              IconButton(
                tooltip: 'Hapus data',
                icon: const Icon(Icons.delete_sweep_outlined),
                onPressed: () => app.send('clear'),
              ),
          ],
        ),
        SliverPadding(
          padding: const EdgeInsets.fromLTRB(16, 6, 16, 16),
          sliver: SliverToBoxAdapter(
            child: TextField(
              onChanged: (s) => setState(() => query = s.trim().toLowerCase()),
              textInputAction: TextInputAction.search,
              decoration: InputDecoration(
                filled: true,
                fillColor: c.surfaceContainerHigh,
                prefixIcon: const Icon(Icons.search),
                hintText: history ? 'Cari histori' : 'Cari bookmark',
                border: OutlineInputBorder(
                  borderRadius: BorderRadius.circular(28),
                  borderSide: BorderSide.none,
                ),
              ),
            ),
          ),
        ),
        if (entries.isEmpty)
          SliverFillRemaining(
            hasScrollBody: false,
            child: Center(
              child: Text(
                query.isNotEmpty
                    ? 'Tidak ada hasil'
                    : history
                    ? 'Histori kosong'
                    : 'Belum ada bookmark',
              ),
            ),
          ),
        SliverPadding(
          padding: const EdgeInsets.symmetric(horizontal: 14),
          sliver: SliverList.builder(
            itemCount: entries.length,
            itemBuilder: (context, index) {
              final e = entries[index];
              final url = e['url'] as String;
              return ListTile(
                key: ValueKey(url),
                contentPadding: const EdgeInsets.only(left: 10, right: 4),
                leading: app.favicon(e, 38),
                title: Text(
                  e['title'] as String,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                ),
                subtitle: Text(
                  url,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                ),
                onTap: () => app.send('open', url),
                trailing: IconButton(
                  tooltip: 'Hapus',
                  icon: const Icon(Icons.close_rounded, size: 20),
                  onPressed: () => app.send('remove', url),
                ),
              );
            },
          ),
        ),
      ],
    );
  }
}
