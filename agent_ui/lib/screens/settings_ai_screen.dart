import 'package:material_ui/material_ui.dart';
import '../theme/browtic_theme.dart';

class SettingsAiView extends StatelessWidget {
  const SettingsAiView({super.key, required this.data, required this.send});
  final Map<Object?, Object?> data;
  final void Function(String name, [String? value]) send;

  @override
  Widget build(BuildContext context) {
    final page = data['page'] as String? ?? 'settings_agent';
    final title = data['title'] as String? ?? 'Agentic AI';
    return Scaffold(
      appBar: AppBar(
        leading: IconButton(
          tooltip: 'Kembali',
          icon: const Icon(Icons.arrow_back),
          onPressed: () => send('back'),
        ),
        title: Text(title, maxLines: 1, overflow: TextOverflow.ellipsis),
      ),
      body: switch (page) {
        'settings_offline' => _OfflineModelsView(data: data, send: send),
        'settings_model_edit' => _ModelEditView(data: data, send: send),
        _ => _AgentSettingsHub(data: data, send: send),
      },
    );
  }
}

class _AgentSettingsHub extends StatefulWidget {
  const _AgentSettingsHub({required this.data, required this.send});
  final Map<Object?, Object?> data;
  final void Function(String name, [String? value]) send;

  @override
  State<_AgentSettingsHub> createState() => _AgentSettingsHubState();
}

class _AgentSettingsHubState extends State<_AgentSettingsHub> {
  final pairCtrl = TextEditingController();
  String? pairError;

  @override
  void dispose() {
    pairCtrl.dispose();
    super.dispose();
  }

  void submitPair() {
    final uri = pairCtrl.text.trim();
    if (!uri.startsWith('browtic-pair://')) {
      setState(() => pairError = 'Tautan harus diawali browtic-pair://');
      return;
    }
    setState(() => pairError = null);
    widget.send('pairShared', uri);
    pairCtrl.clear();
  }

  @override
  Widget build(BuildContext context) {
    final data = widget.data;
    final send = widget.send;
    final c = Theme.of(context).colorScheme;
    final mode = data['autopilot'] as String? ?? 'AUTO';
    final models = (data['models'] as List? ?? []).cast<Map<Object?, Object?>>();
    final roles = (data['roles'] as List? ?? []).cast<Map<Object?, Object?>>();
    final offlineCount = data['offlineCount'] as int? ?? 0;
    final testStatus = data['testStatus'] as String? ?? '';
    final sharedHosts = models.where((m) => m['shared'] == true).toList();

    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        Text('Mode Autopilot', style: Theme.of(context).textTheme.titleMedium),
        const SizedBox(height: 8),
        SegmentedButton<String>(
          segments: const [
            ButtonSegment(value: 'CONFIRM', label: Text('Tanya')),
            ButtonSegment(value: 'AUTO', label: Text('Otomatis')),
            ButtonSegment(value: 'TURBO', label: Text('Turbo')),
          ],
          selected: {mode},
          showSelectedIcon: false,
          onSelectionChanged: (s) => send('setAutopilot', s.first),
        ),
        const SizedBox(height: 12),
        SwitchListTile(
          contentPadding: EdgeInsets.zero,
          title: const Text('Isi otomatis soal terverifikasi'),
          subtitle: const Text('Tidak pernah mengirim akhir otomatis.'),
          value: data['autoFillQuiz'] == true,
          onChanged: (v) => send('toggle', 'autoFillQuiz:$v'),
        ),
        SwitchListTile(
          contentPadding: EdgeInsets.zero,
          title: const Text('Tampilkan tab saat riset paralel'),
          value: data['watchAgent'] == true,
          onChanged: (v) => send('toggle', 'watchAgent:$v'),
        ),
        const Divider(height: 28),
        ListTile(
          contentPadding: EdgeInsets.zero,
          leading: const Icon(Icons.memory_rounded),
          title: const Text('Model offline (LiteRT-LM)'),
          subtitle: Text('$offlineCount model terunduh di perangkat'),
          trailing: const Icon(Icons.chevron_right_rounded),
          onTap: () => send('nav', 'OFFLINE_MODELS'),
        ),
        const Divider(height: 28),
        Text('Shared AI (Laptop Windows)', style: Theme.of(context).textTheme.titleMedium),
        const SizedBox(height: 6),
        Text(
          'Jalankan `npm run shared:setup` di laptop, lalu tempel tautan pairing sekali pakai.',
          style: Theme.of(context).textTheme.bodySmall?.copyWith(color: c.onSurfaceVariant),
        ),
        const SizedBox(height: 10),
        TextField(
          controller: pairCtrl,
          autocorrect: false,
          decoration: InputDecoration(
            labelText: 'Tautan pairing laptop',
            hintText: 'browtic-pair://pair?host=...',
            errorText: pairError,
          ),
        ),
        const SizedBox(height: 8),
        FilledButton.tonalIcon(
          onPressed: submitPair,
          icon: const Icon(Icons.link_rounded),
          label: const Text('Hubungkan laptop'),
        ),
        for (final sh in sharedHosts)
          ListTile(
            contentPadding: EdgeInsets.zero,
            leading: const Icon(Icons.laptop_windows_rounded),
            title: Text(sh['name'] as String? ?? 'Laptop'),
            subtitle: Text('${sh['model']} · TLS Pin aktif'),
            trailing: Wrap(
              children: [
                IconButton(
                  tooltip: 'Uji koneksi',
                  icon: const Icon(Icons.network_check_rounded),
                  onPressed: () => send('testModel', sh['id'] as String?),
                ),
                IconButton(
                  tooltip: 'Putuskan',
                  icon: const Icon(Icons.link_off_rounded),
                  onPressed: () => send('deleteModel', sh['id'] as String?),
                ),
              ],
            ),
          ),
        const Divider(height: 28),
        Row(
          mainAxisAlignment: MainAxisAlignment.spaceBetween,
          children: [
            Text('Model Cloud & Kustom', style: Theme.of(context).textTheme.titleMedium),
            TextButton.icon(
              onPressed: () => send('editModel', ''),
              icon: const Icon(Icons.add_rounded, size: 18),
              label: const Text('Tambah'),
            ),
          ],
        ),
        if (testStatus.isNotEmpty)
          Padding(
            padding: const EdgeInsets.only(bottom: 8),
            child: Text(testStatus, style: TextStyle(color: c.primary)),
          ),
        if (models.isEmpty)
          const Padding(
            padding: EdgeInsets.symmetric(vertical: 8),
            child: Text('Belum ada model cloud atau lokal.'),
          ),
        for (final m in models.where((e) => e['local'] != true && e['shared'] != true))
          ListTile(
            contentPadding: EdgeInsets.zero,
            leading: const Icon(Icons.cloud_outlined),
            title: Text(m['name'] as String? ?? ''),
            subtitle: Text(m['model'] as String? ?? ''),
            trailing: Row(
              mainAxisSize: MainAxisSize.min,
              children: [
                IconButton(
                  tooltip: 'Uji koneksi',
                  icon: const Icon(Icons.network_check_rounded),
                  onPressed: () => send('testModel', m['id'] as String?),
                ),
                IconButton(
                  tooltip: 'Ubah',
                  icon: const Icon(Icons.edit_outlined),
                  onPressed: () => send('editModel', m['id'] as String?),
                ),
              ],
            ),
          ),
        const Divider(height: 28),
        Text('Penugasan Model per Peran', style: Theme.of(context).textTheme.titleMedium),
        const SizedBox(height: 8),
        for (final role in roles) ...[
          Padding(
            padding: const EdgeInsets.only(top: 10, bottom: 4),
            child: Text(role['label'] as String? ?? '', style: Theme.of(context).textTheme.labelLarge),
          ),
          DropdownButtonFormField<String>(
            initialValue: (models.any((m) => m['id'] == role['primary'])) ? role['primary'] as String : '',
            isExpanded: true,
            decoration: const InputDecoration(labelText: 'Utama'),
            items: [
              const DropdownMenuItem(value: '', child: Text('Otomatis / Kosong')),
              for (final m in models)
                DropdownMenuItem(value: m['id'] as String, child: Text(m['name'] as String? ?? '')),
            ],
            onChanged: (v) => send('setRole', '${role['index']}:${v ?? ''}'),
          ),
          const SizedBox(height: 6),
          Align(
            alignment: Alignment.centerLeft,
            child: Wrap(
              spacing: 6,
              children: [
                for (final b in (role['backups'] as List? ?? []).cast<Map<Object?, Object?>>())
                  InputChip(
                    label: Text('Cadangan: ${b['name']}'),
                    onDeleted: () => send('removeBackup', '${role['index']}:${b['id']}'),
                  ),
                if (models.isNotEmpty)
                  PopupMenuButton<String>(
                    onSelected: (id) => send('addBackup', '${role['index']}:$id'),
                    itemBuilder: (_) => [
                      for (final m in models)
                        PopupMenuItem(value: m['id'] as String, child: Text(m['name'] as String? ?? '')),
                    ],
                    child: const Chip(
                      avatar: Icon(Icons.add_rounded, size: 16),
                      label: Text('Tambah cadangan'),
                    ),
                  ),
              ],
            ),
          ),
        ],
        const SizedBox(height: 18),
        OutlinedButton.icon(
          onPressed: () => send('openDemoQuiz'),
          icon: const Icon(Icons.checklist_rounded),
          label: const Text('Buka Demo Soal lokal'),
        ),
      ],
    );
  }
}

class _ModelEditView extends StatefulWidget {
  const _ModelEditView({required this.data, required this.send});
  final Map<Object?, Object?> data;
  final void Function(String name, [String? value]) send;
  @override
  State<_ModelEditView> createState() => _ModelEditViewState();
}

class _ModelEditViewState extends State<_ModelEditView> {
  late final name = TextEditingController(text: widget.data['modelName'] as String? ?? '');
  late final endpoint = TextEditingController(text: widget.data['endpoint'] as String? ?? '');
  late final modelId = TextEditingController(text: widget.data['modelId'] as String? ?? '');
  final apiKey = TextEditingController();

  @override
  void dispose() {
    name.dispose();
    endpoint.dispose();
    modelId.dispose();
    apiKey.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final existingId = widget.data['id'] as String? ?? '';
    final presets = (widget.data['presets'] as List? ?? []).cast<Map<Object?, Object?>>();
    final discovered = (widget.data['discovered'] as List? ?? []).cast<String>();
    final hasKey = widget.data['hasKey'] == true;
    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        Wrap(
          spacing: 8,
          runSpacing: 6,
          children: [
            for (final p in presets)
              ActionChip(
                label: Text(p['label'] as String? ?? ''),
                onPressed: () => setState(() {
                  name.text = p['label'] as String? ?? '';
                  endpoint.text = p['endpoint'] as String? ?? '';
                  modelId.text = p['modelHint'] as String? ?? '';
                }),
              ),
          ],
        ),
        const SizedBox(height: 16),
        TextField(controller: name, decoration: const InputDecoration(labelText: 'Nama tampilan')),
        const SizedBox(height: 12),
        TextField(controller: endpoint, decoration: const InputDecoration(labelText: 'Endpoint HTTPS')),
        const SizedBox(height: 12),
        TextField(controller: modelId, decoration: const InputDecoration(labelText: 'ID Model')),
        const SizedBox(height: 12),
        TextField(
          controller: apiKey,
          obscureText: true,
          autocorrect: false,
          decoration: InputDecoration(
            labelText: 'API Key',
            hintText: hasKey ? 'Biarkan kosong untuk memakai kunci lama' : 'Masukkan API Key',
          ),
        ),
        const SizedBox(height: 10),
        OutlinedButton.icon(
          onPressed: () => widget.send(
            'discoverModels',
            '${endpoint.text.trim()}\n${apiKey.text.trim()}',
          ),
          icon: const Icon(Icons.radar_rounded),
          label: const Text('Deteksi daftar model'),
        ),
        if (discovered.isNotEmpty) ...[
          const SizedBox(height: 8),
          Wrap(
            spacing: 6,
            runSpacing: 4,
            children: [
              for (final id in discovered)
                ActionChip(
                  label: Text(id),
                  onPressed: () => setState(() => modelId.text = id),
                ),
            ],
          ),
        ],
        const SizedBox(height: 20),
        FilledButton(
          onPressed: () => widget.send(
            'saveModel',
            '$existingId\n${name.text.trim()}\n${endpoint.text.trim()}\n${modelId.text.trim()}\n${apiKey.text.trim()}',
          ),
          child: const Text('Simpan model'),
        ),
        if (existingId.isNotEmpty) ...[
          const SizedBox(height: 8),
          TextButton(
            onPressed: () => widget.send('deleteModel', existingId),
            child: Text('Hapus model', style: TextStyle(color: Theme.of(context).colorScheme.error)),
          ),
        ],
      ],
    );
  }
}

class _OfflineModelsView extends StatelessWidget {
  const _OfflineModelsView({required this.data, required this.send});
  final Map<Object?, Object?> data;
  final void Function(String name, [String? value]) send;

  @override
  Widget build(BuildContext context) {
    final c = Theme.of(context).colorScheme;
    final catalog = (data['catalog'] as List? ?? []).cast<Map<Object?, Object?>>();
    final activeId = data['activeDownloadId'] as String?;
    final dlDone = data['dlDone'] as int? ?? 0;
    final dlTotal = data['dlTotal'] as int? ?? 0;
    final dlSpeed = data['dlSpeed'] as int? ?? 0;
    final loaded = data['loadedId'] as String? ?? '';
    final backend = data['backend'] as String? ?? '';

    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        SwitchListTile(
          contentPadding: EdgeInsets.zero,
          title: const Text('Gunakan akselerasi GPU (eksperimental)'),
          subtitle: Text(loaded.isNotEmpty ? 'Aktif: $loaded ($backend)' : 'Otomatis turun ke CPU saat panas/gagal.'),
          value: data['useGpu'] == true,
          onChanged: (v) => send('toggle', 'localGpu:$v'),
        ),
        OutlinedButton.icon(
          onPressed: () => send('importLocal'),
          icon: const Icon(Icons.folder_open_rounded),
          label: const Text('Impor file .litertlm'),
        ),
        const SizedBox(height: 12),
        for (final m in catalog) ...[
          Builder(
            builder: (_) {
              final id = m['id'] as String;
              final downloaded = m['downloaded'] == true;
              final isDownloading = activeId == id;
              final ratio = dlTotal > 0 ? (dlDone / dlTotal).clamp(0.0, 1.0) : null;
              return Card.filled(
                margin: const EdgeInsets.only(bottom: 10),
                child: Padding(
                  padding: const EdgeInsets.all(14),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(m['name'] as String? ?? '', style: Theme.of(context).textTheme.titleMedium),
                      Text(
                        '${m['size']} · ${m['badge']}',
                        style: Theme.of(context).textTheme.labelMedium?.copyWith(color: c.primary),
                      ),
                      const SizedBox(height: 4),
                      Text(m['description'] as String? ?? ''),
                      if (isDownloading) ...[
                        const SizedBox(height: 8),
                        LinearProgressIndicator(value: ratio),
                        const SizedBox(height: 4),
                        Text('${formatBytes(dlDone)} / ${formatBytes(dlTotal)} · ${formatBytes(dlSpeed)}/s'),
                      ],
                      const SizedBox(height: 8),
                      Wrap(
                        spacing: 8,
                        children: [
                          if (downloaded) ...[
                            FilledButton.tonal(
                              onPressed: () => send('useLocalAll', 'local:$id'),
                              child: const Text('Pakai semua peran'),
                            ),
                            TextButton(
                              onPressed: () => send('deleteLocal', id),
                              child: const Text('Hapus'),
                            ),
                          ] else if (isDownloading)
                            TextButton(
                              onPressed: () => send('cancelLocal'),
                              child: const Text('Batalkan'),
                            )
                          else
                            FilledButton(
                              onPressed: () => send('downloadLocal', id),
                              child: const Text('Unduh'),
                            ),
                        ],
                      ),
                    ],
                  ),
                ),
              );
            },
          ),
        ],
      ],
    );
  }
}
