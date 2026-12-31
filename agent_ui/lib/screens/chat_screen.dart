import 'package:material_ui/material_ui.dart';
import 'package:flutter/services.dart';

class ChatScreen extends StatefulWidget {
  const ChatScreen({super.key, required this.data, required this.send});
  final Map<Object?, Object?> data;
  final void Function(String name, [String? value]) send;

  @override
  State<ChatScreen> createState() => _ChatScreenState();
}

class _ChatScreenState extends State<ChatScreen> {
  final draft = TextEditingController();
  final scroll = ScrollController();

  @override
  void dispose() {
    draft.dispose();
    scroll.dispose();
    super.dispose();
  }

  void submit() {
    final text = draft.text.trim();
    if (text.isEmpty) return;
    draft.clear();
    widget.send('sendPrompt', text);
  }

  @override
  Widget build(BuildContext context) {
    final c = Theme.of(context).colorScheme;
    final items = (widget.data['items'] as List? ?? []).cast<Map<Object?, Object?>>();
    final lang = widget.data['lang'] as String? ?? 'Indonesia';
    final hasPage = widget.data['hasPage'] == true;
    final checkpoints = (widget.data['checkpoints'] as List? ?? []).cast<Map<Object?, Object?>>();

    return Column(
      children: [
        AppBar(
          leading: IconButton(
            tooltip: 'Kembali',
            icon: const Icon(Icons.arrow_back),
            onPressed: () => widget.send('back'),
          ),
          title: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              const Text('Browtic AI'),
              Text(
                'Bahasa: $lang',
                style: Theme.of(context).textTheme.labelSmall?.copyWith(color: c.onSurfaceVariant),
              ),
            ],
          ),
          actions: [
            if (items.isNotEmpty)
              IconButton(
                tooltip: 'Bersihkan chat',
                icon: const Icon(Icons.delete_sweep_outlined),
                onPressed: () => widget.send('clearChat'),
              ),
          ],
        ),
        if (checkpoints.isNotEmpty)
          Material(
            color: c.secondaryContainer,
            child: ListTile(
              dense: true,
              leading: Icon(Icons.restore_rounded, color: c.onSecondaryContainer),
              title: Text(
                'Tugas tertunda: ${checkpoints.first['goal']}',
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
              ),
              trailing: Row(
                mainAxisSize: MainAxisSize.min,
                children: [
                  TextButton(
                    onPressed: () => widget.send('resumeCheckpoint', '${checkpoints.first['runId']}'),
                    child: const Text('Lanjutkan'),
                  ),
                  IconButton(
                    tooltip: 'Abaikan',
                    icon: const Icon(Icons.close_rounded, size: 18),
                    onPressed: () => widget.send('dismissCheckpoint', '${checkpoints.first['runId']}'),
                  ),
                ],
              ),
            ),
          ),
        Expanded(
          child: items.isEmpty
              ? Center(
                  child: Padding(
                    padding: const EdgeInsets.all(28),
                    child: Column(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        Icon(Icons.auto_awesome_rounded, size: 46, color: c.primary),
                        const SizedBox(height: 12),
                        Text('Ada yang bisa dibantu?', style: Theme.of(context).textTheme.headlineSmall),
                        const SizedBox(height: 6),
                        Text(
                          'Semua perintah AI, ringkasan, laporan soal, dan riset tampil rapi di sini.',
                          textAlign: TextAlign.center,
                          style: Theme.of(context).textTheme.bodyMedium?.copyWith(color: c.onSurfaceVariant),
                        ),
                      ],
                    ),
                  ),
                )
              : ListView.separated(
                  controller: scroll,
                  padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 12),
                  itemCount: items.length,
                  separatorBuilder: (_, _) => const SizedBox(height: 12),
                  itemBuilder: (context, index) {
                    final msg = items[index];
                    final isUser = msg['role'] == 'USER';
                    final text = msg['text'] as String? ?? '';
                    final working = msg['working'] == true;
                    final sources = (msg['sources'] as List? ?? []).cast<String>();
                    if (isUser) {
                      return Align(
                        alignment: Alignment.centerRight,
                        child: ConstrainedBox(
                          constraints: const BoxConstraints(maxWidth: 320),
                          child: Container(
                            padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 10),
                            decoration: BoxDecoration(
                              color: c.primaryContainer,
                              borderRadius: const BorderRadius.only(
                                topLeft: Radius.circular(20),
                                topRight: Radius.circular(6),
                                bottomLeft: Radius.circular(20),
                                bottomRight: Radius.circular(20),
                              ),
                            ),
                            child: Text(text, style: TextStyle(color: c.onPrimaryContainer)),
                          ),
                        ),
                      );
                    }
                    return Row(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Padding(
                          padding: const EdgeInsets.only(top: 4, right: 10),
                          child: Icon(Icons.auto_awesome_rounded, size: 20, color: c.primary),
                        ),
                        Expanded(
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              SelectableText(text),
                              if (working)
                                const Padding(
                                  padding: EdgeInsets.only(top: 6),
                                  child: SizedBox(
                                    width: 14,
                                    height: 14,
                                    child: CircularProgressIndicator(strokeWidth: 2),
                                  ),
                                ),
                              if (sources.isNotEmpty)
                                Padding(
                                  padding: const EdgeInsets.only(top: 8),
                                  child: Wrap(
                                    spacing: 6,
                                    runSpacing: 4,
                                    children: [
                                      for (final url in sources.take(5))
                                        ActionChip(
                                          avatar: const Icon(Icons.open_in_new_rounded, size: 14),
                                          label: Text(
                                            url.replaceFirst('https://', '').split('/').first,
                                            maxLines: 1,
                                            overflow: TextOverflow.ellipsis,
                                          ),
                                          onPressed: () => widget.send('openUrl', url),
                                        ),
                                    ],
                                  ),
                                ),
                              if (!working && text.isNotEmpty)
                                IconButton(
                                  tooltip: 'Salin',
                                  iconSize: 16,
                                  visualDensity: VisualDensity.compact,
                                  onPressed: () {
                                    Clipboard.setData(ClipboardData(text: text));
                                    widget.send('copied');
                                  },
                                  icon: const Icon(Icons.content_copy_rounded),
                                ),
                            ],
                          ),
                        ),
                      ],
                    );
                  },
                ),
        ),
        Padding(
          padding: const EdgeInsets.fromLTRB(12, 6, 12, 10),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              if (hasPage)
                Padding(
                  padding: const EdgeInsets.only(bottom: 8),
                  child: Wrap(
                    spacing: 8,
                    children: [
                      ActionChip(
                        label: const Text('Ringkas tab ini'),
                        onPressed: () => widget.send('summarize'),
                      ),
                      ActionChip(
                        label: const Text('Kerjakan soal'),
                        onPressed: () => widget.send('solveQuiz'),
                      ),
                    ],
                  ),
                ),
              Material(
                color: c.surfaceContainerHigh,
                borderRadius: BorderRadius.circular(28),
                child: Row(
                  children: [
                    Expanded(
                      child: TextField(
                        controller: draft,
                        textInputAction: TextInputAction.send,
                        onSubmitted: (_) => submit(),
                        decoration: const InputDecoration(
                          filled: false,
                          border: InputBorder.none,
                          hintText: 'Tanya atau beri instruksi…',
                          contentPadding: EdgeInsets.symmetric(horizontal: 18, vertical: 14),
                        ),
                      ),
                    ),
                    IconButton.filled(
                      tooltip: 'Kirim',
                      onPressed: submit,
                      icon: const Icon(Icons.arrow_upward_rounded),
                    ),
                    const SizedBox(width: 6),
                  ],
                ),
              ),
            ],
          ),
        ),
      ],
    );
  }
}
