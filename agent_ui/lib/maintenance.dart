part of 'browser.dart';

String _size(int value) {
  const units = ['B', 'KB', 'MB', 'GB', 'TB'];
  var bytes = value.toDouble();
  int i = 0;
  while (bytes >= 1024 && i < units.length - 1) {
    bytes /= 1024;
    i++;
  }
  return '${bytes.toStringAsFixed(i == 0 || bytes >= 10 ? 0 : 1)} ${units[i]}';
}

class _Downloads extends StatefulWidget {
  const _Downloads({required this.app});
  final BrowserApp app;
  @override
  State<_Downloads> createState() => _DownloadsState();
}

class _DownloadsState extends State<_Downloads> {
  String filter = 'Semua';
  bool active(Snapshot item) =>
      const ['PENDING', 'RUNNING', 'PAUSED'].contains(item['status']);

  Widget download(Snapshot item) {
    final c = Theme.of(context).colorScheme;
    final id = item['id'] as String;
    final status = item['status'];
    final done = item['done'] as int;
    final total = item['total'] as int;
    final speed = item['speed'] as int;
    final ratio = total <= 0 ? null : (done / total).clamp(0.0, 1.0);
    final label = switch (status) {
      'PENDING' => 'Menghubungkan…',
      'PAUSED' => 'Dijeda',
      'COMPLETED' => total > 0 ? 'Selesai · ${_size(total)}' : 'Selesai',
      'FAILED' => item['error'] == '' ? 'Gagal' : item['error'] as String,
      _ => [
        if (ratio != null) '${(ratio * 100).floor()}%',
        _size(done),
        if (total > 0) 'dari ${_size(total)}',
        if (speed > 0) '· ${_size(speed)}/s',
      ].join(' '),
    };
    Widget command(String action, String label, IconData icon) =>
        TextButton.icon(
          onPressed: () => widget.app.send(action, id),
          icon: Icon(icon, size: 18),
          label: Text(label),
        );
    return Card.filled(
      key: ValueKey(id),
      child: Padding(
        padding: const EdgeInsets.fromLTRB(16, 12, 12, 6),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                Icon(
                  active(item)
                      ? Icons.downloading_rounded
                      : Icons.insert_drive_file_outlined,
                  color: c.primary,
                ),
                const SizedBox(width: 10),
                Expanded(
                  child: Text(
                    item['name'] as String,
                    maxLines: 2,
                    overflow: TextOverflow.ellipsis,
                    style: Theme.of(context).textTheme.titleMedium,
                  ),
                ),
                if (!active(item))
                  IconButton(
                    tooltip: 'Hapus dari daftar',
                    icon: const Icon(Icons.close_rounded),
                    onPressed: () => widget.app.send('remove', id),
                  ),
              ],
            ),
            Text(
              item['domain'] as String,
              maxLines: 1,
              overflow: TextOverflow.ellipsis,
              style: Theme.of(context).textTheme.bodySmall,
            ),
            const SizedBox(height: 6),
            Text(
              label,
              style: TextStyle(
                color: status == 'FAILED' ? c.error : c.onSurfaceVariant,
              ),
            ),
            if (active(item))
              Padding(
                padding: const EdgeInsets.only(top: 10),
                child: LinearProgressIndicator(value: ratio),
              ),
            Wrap(
              children: [
                if (status == 'COMPLETED') ...[
                  command('open', 'Buka', Icons.open_in_new_rounded),
                  command('share', 'Bagikan', Icons.share_outlined),
                ] else if (status == 'FAILED')
                  command('retry', 'Ulangi', Icons.refresh_rounded)
                else
                  command('cancel', 'Batalkan', Icons.cancel_outlined),
              ],
            ),
          ],
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final entries = widget.app.items
        .where(
          (item) => switch (filter) {
            'Berjalan' => active(item),
            'Selesai' => item['status'] == 'COMPLETED',
            _ => true,
          },
        )
        .toList();
    return CustomScrollView(
      slivers: [
        SliverAppBar.large(
          title: const Text('Unduhan'),
          leading: IconButton(
            tooltip: 'Kembali',
            icon: const Icon(Icons.arrow_back),
            onPressed: () => widget.app.send('back'),
          ),
        ),
        SliverToBoxAdapter(
          child: Padding(
            padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 8),
            child: Wrap(
              spacing: 8,
              children: [
                for (final label in ['Semua', 'Berjalan', 'Selesai'])
                  ChoiceChip(
                    selected: label == filter,
                    label: Text(label),
                    onSelected: (_) => setState(() => filter = label),
                  ),
              ],
            ),
          ),
        ),
        if (entries.isEmpty)
          const SliverFillRemaining(
            hasScrollBody: false,
            child: Center(child: Text('Belum ada unduhan')),
          ),
        SliverPadding(
          padding: const EdgeInsets.symmetric(horizontal: 10),
          sliver: SliverList.builder(
            itemCount: entries.length,
            itemBuilder: (_, index) => download(entries[index]),
          ),
        ),
      ],
    );
  }
}

class _ClearData extends StatefulWidget {
  const _ClearData({required this.app});
  final BrowserApp app;
  @override
  State<_ClearData> createState() => _ClearDataState();
}

class _ClearDataState extends State<_ClearData> {
  final selected = <String>{'history', 'cache'};
  static const choices = {
    'history': 'Histori dan pintasan otomatis',
    'cache': 'Cache situs',
    'cookies': 'Cookie dan penyimpanan situs',
    'reports': 'Chat dan hasil AI sesi ini',
  };
  bool confirming = false;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final c = theme.colorScheme;
    return CustomScrollView(
      slivers: [
        SliverAppBar.large(
          title: const Text('Hapus data'),
          leading: IconButton(
            tooltip: 'Kembali',
            icon: const Icon(Icons.arrow_back),
            onPressed: () => widget.app.send('back'),
          ),
        ),
        SliverPadding(
          padding: const EdgeInsets.all(16),
          sliver: SliverList.list(
            children: [
              for (final entry in choices.entries)
                CheckboxListTile(
                  title: Text(entry.value),
                  value: selected.contains(entry.key),
                  controlAffinity: ListTileControlAffinity.leading,
                  subtitle: entry.key == 'cookies'
                      ? const Text(
                          'Semua tab akan ditutup dan Anda perlu masuk kembali.',
                        )
                      : null,
                  onChanged: (v) => setState(() {
                    confirming = false;
                    if (v == true) {
                      selected.add(entry.key);
                    } else {
                      selected.remove(entry.key);
                    }
                  }),
                ),
              const SizedBox(height: 16),
              if (confirming)
                Padding(
                  padding: const EdgeInsets.only(bottom: 12),
                  child: Text(
                    'Hapus ${selected.length} jenis data yang dipilih? Tindakan ini tidak bisa dibatalkan.',
                    style: theme.textTheme.bodyLarge?.copyWith(color: c.error),
                  ),
                ),
              FilledButton(
                style: FilledButton.styleFrom(
                  minimumSize: const Size.fromHeight(52),
                  backgroundColor: confirming ? c.error : c.primary,
                  foregroundColor: confirming ? c.onError : c.onPrimary,
                ),
                onPressed: selected.isEmpty
                    ? null
                    : () {
                        if (confirming) {
                          widget.app.send('confirmClear', selected.join(','));
                        } else {
                          setState(() => confirming = true);
                        }
                      },
                child: Text(confirming ? 'Ya, hapus' : 'Hapus data terpilih'),
              ),
              if (confirming)
                TextButton(
                  onPressed: () => setState(() => confirming = false),
                  child: const Text('Batal'),
                ),
            ],
          ),
        ),
      ],
    );
  }
}
