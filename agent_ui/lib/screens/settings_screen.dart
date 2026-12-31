import 'package:material_ui/material_ui.dart';
import '../theme/browtic_theme.dart';

class SettingsPageView extends StatelessWidget {
  const SettingsPageView({super.key, required this.data, required this.send});
  final Map<Object?, Object?> data;
  final void Function(String name, [String? value]) send;

  @override
  Widget build(BuildContext context) {
    final page = data['page'] as String? ?? 'settings_root';
    final title = data['title'] as String? ?? 'Setelan';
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
        'settings_engine' => _EngineSettings(data: data, send: send),
        'settings_appearance' => _AppearanceSettings(data: data, send: send),
        'settings_privacy' => _PrivacySettings(data: data, send: send),
        'settings_storage' => _StorageSettings(data: data, send: send),
        'settings_profile' => _ProfileSettings(data: data, send: send),
        'settings_about' => _AboutSettings(data: data, send: send),
        _ => _RootSettings(data: data, send: send),
      },
    );
  }
}

class _RootSettings extends StatelessWidget {
  const _RootSettings({required this.data, required this.send});
  final Map<Object?, Object?> data;
  final void Function(String name, [String? value]) send;

  @override
  Widget build(BuildContext context) {
    final blocked = data['blockedAds'] as int? ?? 0;
    final profile = data['profile'] as String? ?? '';
    final incognito = data['private'] == true;
    final engine = data['engine'] as String? ?? 'Google';
    final autopilot = data['autopilotLabel'] as String? ?? 'Otomatis';
    return ListView(
      padding: const EdgeInsets.symmetric(vertical: 8),
      children: [
        ListTile(
          leading: const Icon(Icons.person_outline_rounded),
          title: const Text('Profil lokal'),
          subtitle: Text(incognito ? 'Samaran' : profile.isEmpty ? 'Belum dipilih' : profile),
          trailing: const Icon(Icons.chevron_right_rounded),
          onTap: () => send('nav', 'PROFILE'),
        ),
        ListTile(
          leading: const Icon(Icons.auto_awesome_rounded),
          title: const Text('Agentic AI & Shared AI'),
          subtitle: Text('Autopilot: $autopilot'),
          trailing: const Icon(Icons.chevron_right_rounded),
          onTap: () => send('nav', 'AGENT'),
        ),
        ListTile(
          leading: const Icon(Icons.search_rounded),
          title: const Text('Mesin telusur'),
          subtitle: Text(engine),
          trailing: const Icon(Icons.chevron_right_rounded),
          onTap: () => send('nav', 'ENGINE'),
        ),
        ListTile(
          leading: const Icon(Icons.palette_outlined),
          title: const Text('Tampilan'),
          subtitle: Text('${data['theme'] ?? 'Sistem'} · Zoom ${data['zoom'] ?? 100}%'),
          trailing: const Icon(Icons.chevron_right_rounded),
          onTap: () => send('nav', 'APPEARANCE'),
        ),
        ListTile(
          leading: const Icon(Icons.shield_outlined),
          title: const Text('Privasi & keamanan'),
          subtitle: Text('Pemblokir iklan · $blocked diblokir'),
          trailing: const Icon(Icons.chevron_right_rounded),
          onTap: () => send('nav', 'PRIVACY'),
        ),
        ListTile(
          leading: const Icon(Icons.storage_outlined),
          title: const Text('Penyimpanan & cache'),
          subtitle: const Text('Cache web, ikon, shader AI & model offline'),
          trailing: const Icon(Icons.chevron_right_rounded),
          onTap: () => send('nav', 'STORAGE'),
        ),
        const Divider(height: 24),
        ListTile(
          leading: const Icon(Icons.public_rounded),
          title: const Text('Jadikan browser default'),
          onTap: () => send('setDefaultBrowser'),
        ),
        ListTile(
          leading: const Icon(Icons.password_outlined),
          title: const Text('Layanan isi otomatis sistem'),
          onTap: () => send('openAutofill'),
        ),
        ListTile(
          leading: const Icon(Icons.notifications_outlined),
          title: const Text('Notifikasi aplikasi'),
          onTap: () => send('openNotifications'),
        ),
        ListTile(
          leading: const Icon(Icons.info_outline_rounded),
          title: const Text('Tentang Browtic'),
          subtitle: Text('${data['version'] ?? '0.9.0-alpha.4'}'),
          trailing: const Icon(Icons.chevron_right_rounded),
          onTap: () => send('nav', 'ABOUT'),
        ),
      ],
    );
  }
}

class _EngineSettings extends StatefulWidget {
  const _EngineSettings({required this.data, required this.send});
  final Map<Object?, Object?> data;
  final void Function(String name, [String? value]) send;
  @override
  State<_EngineSettings> createState() => _EngineSettingsState();
}

class _EngineSettingsState extends State<_EngineSettings> {
  late final custom = TextEditingController(text: widget.data['customTemplate'] as String? ?? '');
  @override
  void dispose() {
    custom.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final current = widget.data['engineId'] as String? ?? 'Google';
    final engines = (widget.data['engines'] as List? ?? []).cast<Map<Object?, Object?>>();
    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        for (final e in engines)
          ListTile(
            leading: Icon(
              e['id'] == current ? Icons.radio_button_checked_rounded : Icons.radio_button_off_rounded,
              color: e['id'] == current ? Theme.of(context).colorScheme.primary : null,
            ),
            title: Text(e['label'] as String? ?? ''),
            subtitle: Text(e['hint'] as String? ?? ''),
            onTap: () => widget.send('setEngine', e['id'] as String?),
          ),
        if (current == 'Kustom') ...[
          const SizedBox(height: 12),
          TextField(
            controller: custom,
            decoration: const InputDecoration(
              labelText: 'Template HTTPS (wajib memuat %s)',
              hintText: 'https://contoh.org/search?q=%s',
            ),
          ),
          const SizedBox(height: 10),
          FilledButton(
            onPressed: () => widget.send('setCustomEngine', custom.text.trim()),
            child: const Text('Simpan template'),
          ),
        ],
      ],
    );
  }
}

class _AppearanceSettings extends StatelessWidget {
  const _AppearanceSettings({required this.data, required this.send});
  final Map<Object?, Object?> data;
  final void Function(String name, [String? value]) send;

  @override
  Widget build(BuildContext context) {
    final theme = data['theme'] as String? ?? 'Sistem';
    final zoom = (data['zoom'] as int? ?? 100).toDouble();
    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        Text('Tema', style: Theme.of(context).textTheme.titleMedium),
        const SizedBox(height: 10),
        SegmentedButton<String>(
          segments: const [
            ButtonSegment(value: 'Sistem', label: Text('Sistem')),
            ButtonSegment(value: 'Terang', label: Text('Terang')),
            ButtonSegment(value: 'Gelap', label: Text('Gelap')),
          ],
          selected: {theme},
          showSelectedIcon: false,
          onSelectionChanged: (s) => send('setTheme', s.first),
        ),
        const SizedBox(height: 16),
        SwitchListTile(
          contentPadding: EdgeInsets.zero,
          title: const Text('Warna dinamis (Material You)'),
          value: data['dynamicColor'] == true,
          onChanged: (v) => send('toggle', 'dynamicColor:$v'),
        ),
        SwitchListTile(
          contentPadding: EdgeInsets.zero,
          title: const Text('Kurangi animasi'),
          value: data['reduceMotion'] == true,
          onChanged: (v) => send('toggle', 'reduceMotion:$v'),
        ),
        const SizedBox(height: 12),
        Text('Ukuran teks halaman: ${zoom.round()}%'),
        Slider(
          min: 75,
          max: 200,
          divisions: 25,
          value: zoom.clamp(75, 200),
          onChanged: (v) => send('setZoom', '${v.round()}'),
        ),
      ],
    );
  }
}

class _PrivacySettings extends StatelessWidget {
  const _PrivacySettings({required this.data, required this.send});
  final Map<Object?, Object?> data;
  final void Function(String name, [String? value]) send;

  @override
  Widget build(BuildContext context) {
    final blocked = data['blockedAds'] as int? ?? 0;
    return ListView(
      padding: const EdgeInsets.symmetric(vertical: 8),
      children: [
        SwitchListTile(
          title: const Text('Pemblokir iklan & popup'),
          subtitle: Text('$blocked diblokir sesi ini'),
          value: data['adBlock'] == true,
          onChanged: (v) => send('toggle', 'adBlock:$v'),
        ),
        SwitchListTile(
          title: const Text('Simpan histori penjelajahan'),
          value: data['saveHistory'] == true,
          onChanged: (v) => send('toggle', 'saveHistory:$v'),
        ),
        SwitchListTile(
          title: const Text('Pulihkan tab terakhir'),
          value: data['restoreTabs'] == true,
          onChanged: (v) => send('toggle', 'restoreTabs:$v'),
        ),
        SwitchListTile(
          title: const Text('Cookie pihak ketiga'),
          value: data['thirdPartyCookies'] == true,
          onChanged: (v) => send('toggle', 'thirdPartyCookies:$v'),
        ),
        SwitchListTile(
          title: const Text('JavaScript'),
          value: data['javaScript'] == true,
          onChanged: (v) => send('toggle', 'javaScript:$v'),
        ),
        SwitchListTile(
          title: const Text('Safe Browsing'),
          value: data['safeBrowsing'] == true,
          onChanged: (v) => send('toggle', 'safeBrowsing:$v'),
        ),
        SwitchListTile(
          title: const Text('Isi otomatis sistem'),
          value: data['systemAutofill'] == true,
          onChanged: (v) => send('toggle', 'systemAutofill:$v'),
        ),
        SwitchListTile(
          title: const Text('Konfirmasi sebelum mengunduh'),
          value: data['confirmDownload'] == true,
          onChanged: (v) => send('toggle', 'confirmDownload:$v'),
        ),
        SwitchListTile(
          title: const Text('Notifikasi saat AI selesai'),
          value: data['notifyOnDone'] == true,
          onChanged: (v) => send('toggle', 'notifyOnDone:$v'),
        ),
        const Divider(),
        ListTile(
          leading: const Icon(Icons.delete_sweep_outlined),
          title: const Text('Hapus data penjelajahan'),
          onTap: () => send('openClearData'),
        ),
      ],
    );
  }
}

class _StorageSettings extends StatelessWidget {
  const _StorageSettings({required this.data, required this.send});
  final Map<Object?, Object?> data;
  final void Function(String name, [String? value]) send;

  @override
  Widget build(BuildContext context) {
    final web = data['webBytes'] as int? ?? 0;
    final shader = data['shaderBytes'] as int? ?? 0;
    final fav = data['faviconBytes'] as int? ?? 0;
    final models = data['modelBytes'] as int? ?? 0;
    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        Text(
          'Total terpakai: ${formatBytes(web + shader + fav + models)}',
          style: Theme.of(context).textTheme.titleLarge,
        ),
        const SizedBox(height: 12),
        ListTile(
          contentPadding: EdgeInsets.zero,
          title: const Text('Cache web & aplikasi'),
          subtitle: Text(formatBytes(web)),
          trailing: TextButton(onPressed: () => send('clearCache', 'web'), child: const Text('Hapus')),
        ),
        ListTile(
          contentPadding: EdgeInsets.zero,
          title: const Text('Cache shader AI'),
          subtitle: Text(formatBytes(shader)),
          trailing: TextButton(onPressed: () => send('clearCache', 'shader'), child: const Text('Hapus')),
        ),
        ListTile(
          contentPadding: EdgeInsets.zero,
          title: const Text('Cache ikon situs'),
          subtitle: Text(formatBytes(fav)),
          trailing: TextButton(onPressed: () => send('clearCache', 'favicon'), child: const Text('Hapus')),
        ),
        ListTile(
          contentPadding: EdgeInsets.zero,
          title: const Text('Model AI offline'),
          subtitle: Text(formatBytes(models)),
          trailing: TextButton(onPressed: () => send('nav', 'OFFLINE_MODELS'), child: const Text('Kelola')),
        ),
        const SizedBox(height: 16),
        FilledButton.icon(
          onPressed: () => send('clearCache', 'all'),
          icon: const Icon(Icons.cleaning_services_outlined),
          label: const Text('Hapus semua cache'),
        ),
      ],
    );
  }
}

class _ProfileSettings extends StatelessWidget {
  const _ProfileSettings({required this.data, required this.send});
  final Map<Object?, Object?> data;
  final void Function(String name, [String? value]) send;

  @override
  Widget build(BuildContext context) {
    final profile = data['profile'] as String? ?? '';
    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        ListTile(
          contentPadding: EdgeInsets.zero,
          leading: const Icon(Icons.account_circle_outlined, size: 36),
          title: Text(profile.isEmpty ? 'Profil lokal bawaan' : profile),
          subtitle: const Text('Histori, markah, dan checkpoint terpisah per profil.'),
        ),
        const SizedBox(height: 12),
        FilledButton(onPressed: () => send('chooseProfile'), child: const Text('Pilih akun profil')),
        if (profile.isNotEmpty) ...[
          const SizedBox(height: 8),
          OutlinedButton(onPressed: () => send('logoutProfile'), child: const Text('Lepas profil')),
        ],
      ],
    );
  }
}

class _AboutSettings extends StatelessWidget {
  const _AboutSettings({required this.data, required this.send});
  final Map<Object?, Object?> data;
  final void Function(String name, [String? value]) send;

  @override
  Widget build(BuildContext context) {
    final version = data['version'] as String? ?? '0.9.0-alpha.4';
    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        Icon(Icons.explore_rounded, size: 52, color: Theme.of(context).colorScheme.primary),
        const SizedBox(height: 12),
        Text('Browtic $version', textAlign: TextAlign.center, style: Theme.of(context).textTheme.headlineSmall),
        const SizedBox(height: 6),
        const Text(
          'Browser Agentic AI dengan UI Flutter, runtime inti Rust lintas platform, WebView Android, dan dukungan Shared AI lokal terenkripsi.',
          textAlign: TextAlign.center,
        ),
        const SizedBox(height: 20),
        ListTile(
          leading: const Icon(Icons.checklist_rounded),
          title: const Text('Buka Demo Soal lokal'),
          subtitle: const Text('Uji deteksi & verifikasi tanpa API key'),
          onTap: () => send('openDemoQuiz'),
        ),
        ListTile(
          leading: const Icon(Icons.code_rounded),
          title: const Text('Repositori GitHub'),
          subtitle: const Text('github.com/rozannouval/browtic'),
          onTap: () => send('openExternal', 'https://github.com/rozannouval/browtic'),
        ),
      ],
    );
  }
}
