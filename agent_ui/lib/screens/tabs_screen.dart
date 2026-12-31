import 'package:material_ui/material_ui.dart';
import 'package:flutter/services.dart';

class TabsScreen extends StatefulWidget {
  const TabsScreen({
    super.key,
    required this.data,
    required this.send,
    this.thumb,
    this.thumbEpoch = 0,
    required this.favicon,
  });

  final Map<Object?, Object?> data;
  final void Function(String name, [String? value]) send;
  final Future<Uint8List?> Function(String tabId)? thumb;
  final int thumbEpoch;
  final Widget Function(Map<Object?, Object?> item, double size) favicon;

  @override
  State<TabsScreen> createState() => _TabsScreenState();
}

class _TabsScreenState extends State<TabsScreen> {
  String? selectedGroup;

  @override
  Widget build(BuildContext context) {
    final c = Theme.of(context).colorScheme;
    final items = (widget.data['items'] as List? ?? []).cast<Map<Object?, Object?>>();
    final activeId = '${widget.data['activeId'] ?? ''}';
    final isPrivate = widget.data['private'] == true;
    final groups = items
        .map((e) => (e['group'] as String? ?? '').trim())
        .where((g) => g.isNotEmpty)
        .toSet()
        .toList();
    final visible = selectedGroup == null
        ? items
        : items.where((e) => (e['group'] as String? ?? '') == selectedGroup).toList();

    return Scaffold(
      floatingActionButton: FloatingActionButton.extended(
        onPressed: () => widget.send('newTab'),
        icon: const Icon(Icons.add_rounded),
        label: const Text('Tab baru'),
      ),
      body: Column(
        children: [
          Padding(
            padding: const EdgeInsets.fromLTRB(8, 8, 8, 4),
            child: Row(
              mainAxisAlignment: MainAxisAlignment.spaceBetween,
              children: [
                IconButton(
                  tooltip: 'Tab baru',
                  onPressed: () => widget.send('newTab'),
                  icon: const Icon(Icons.add_rounded),
                ),
                SegmentedButton<bool>(
                  segments: [
                    ButtonSegment(
                      value: false,
                      icon: const Icon(Icons.public_rounded, size: 16),
                      label: Text(!isPrivate ? '${items.length}' : 'Biasa'),
                    ),
                    const ButtonSegment(
                      value: true,
                      icon: Icon(Icons.visibility_off_outlined, size: 16),
                    ),
                  ],
                  selected: {isPrivate},
                  showSelectedIcon: false,
                  onSelectionChanged: (s) {
                    if (s.first != isPrivate) widget.send(s.first ? 'switchPrivate' : 'switchNormal');
                  },
                ),
                IconButton(
                  tooltip: 'Tutup',
                  onPressed: () => widget.send('back'),
                  icon: const Icon(Icons.close_rounded),
                ),
              ],
            ),
          ),
          if (groups.isNotEmpty)
            SingleChildScrollView(
              scrollDirection: Axis.horizontal,
              padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 4),
              child: Row(
                children: [
                  Padding(
                    padding: const EdgeInsets.only(right: 8),
                    child: FilterChip(
                      selected: selectedGroup == null,
                      label: const Text('Semua'),
                      onSelected: (_) => setState(() => selectedGroup = null),
                    ),
                  ),
                  for (final g in groups)
                    Padding(
                      padding: const EdgeInsets.only(right: 8),
                      child: FilterChip(
                        selected: selectedGroup == g,
                        label: Text(g),
                        onSelected: (_) => setState(() => selectedGroup = selectedGroup == g ? null : g),
                      ),
                    ),
                ],
              ),
            ),
          Expanded(
            child: LayoutBuilder(
              builder: (context, box) {
                final cols = box.maxWidth >= 900 ? 4 : box.maxWidth >= 600 ? 3 : 2;
                return GridView.builder(
                  padding: const EdgeInsets.fromLTRB(12, 8, 12, 92),
                  gridDelegate: SliverGridDelegateWithFixedCrossAxisCount(
                    crossAxisCount: cols,
                    crossAxisSpacing: 10,
                    mainAxisSpacing: 12,
                    childAspectRatio: 0.78,
                  ),
                  itemCount: visible.length,
                  itemBuilder: (context, index) {
                    final tab = visible[index];
                    final id = '${tab['id']}';
                    final isSelected = id == activeId;
                    final isHome = tab['home'] == true;
                    final group = (tab['group'] as String? ?? '').trim();
                    final agentActive = tab['agentActive'] == true;
                    final agentStatus = (tab['agentStatus'] as String? ?? '').trim();
                    return Dismissible(
                      key: ValueKey('tab-$id'),
                      direction: DismissDirection.horizontal,
                      onDismissed: (_) => widget.send('closeTab', id),
                      background: Container(
                        alignment: Alignment.center,
                        decoration: BoxDecoration(
                          color: c.errorContainer,
                          borderRadius: BorderRadius.circular(20),
                        ),
                        child: Icon(Icons.delete_outline_rounded, color: c.onErrorContainer),
                      ),
                      child: Material(
                        color: c.surfaceContainerHigh,
                        shape: RoundedRectangleBorder(
                          borderRadius: BorderRadius.circular(20),
                          side: BorderSide(
                            color: agentActive
                                ? c.tertiary
                                : isSelected
                                    ? c.primary
                                    : c.outlineVariant.withValues(alpha: 0.5),
                            width: (isSelected || agentActive) ? 2 : 1,
                          ),
                        ),
                        clipBehavior: Clip.antiAlias,
                        child: InkWell(
                          onTap: () => widget.send('selectTab', id),
                          child: Column(
                            children: [
                              Padding(
                                padding: const EdgeInsets.fromLTRB(10, 4, 2, 4),
                                child: Row(
                                  children: [
                                    widget.favicon(tab, 20),
                                    const SizedBox(width: 6),
                                    Expanded(
                                      child: Text(
                                        tab['title'] as String? ?? 'Tab baru',
                                        maxLines: 1,
                                        overflow: TextOverflow.ellipsis,
                                        style: Theme.of(context).textTheme.labelMedium?.copyWith(
                                              fontWeight: FontWeight.w600,
                                            ),
                                      ),
                                    ),
                                    IconButton(
                                      tooltip: 'Tutup tab',
                                      iconSize: 16,
                                      visualDensity: VisualDensity.compact,
                                      onPressed: () => widget.send('closeTab', id),
                                      icon: const Icon(Icons.close_rounded),
                                    ),
                                  ],
                                ),
                              ),
                              Expanded(
                                child: Container(
                                  width: double.infinity,
                                  margin: const EdgeInsets.fromLTRB(6, 0, 6, 6),
                                  clipBehavior: Clip.antiAlias,
                                  decoration: BoxDecoration(
                                    color: c.surface,
                                    borderRadius: BorderRadius.circular(14),
                                  ),
                                  child: Stack(
                                    fit: StackFit.expand,
                                    children: [
                                      if (isHome)
                                        Center(
                                          child: Column(
                                            mainAxisSize: MainAxisSize.min,
                                            children: [
                                              Icon(Icons.explore_rounded, size: 36, color: c.primary),
                                              const SizedBox(height: 6),
                                              Text('Beranda', style: Theme.of(context).textTheme.labelSmall),
                                            ],
                                          ),
                                        )
                                      else if (widget.thumb != null)
                                        FutureBuilder<Uint8List?>(
                                          key: ValueKey(('thumb', id, widget.thumbEpoch)),
                                          future: widget.thumb!(id),
                                          builder: (_, snap) => snap.data != null
                                              ? Image.memory(snap.data!, fit: BoxFit.cover)
                                              : Center(child: widget.favicon(tab, 44)),
                                        )
                                      else
                                        Center(child: widget.favicon(tab, 44)),
                                      if (agentActive)
                                        Align(
                                          alignment: Alignment.bottomCenter,
                                          child: Container(
                                            margin: const EdgeInsets.all(6),
                                            padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 3),
                                            decoration: BoxDecoration(
                                              color: c.inverseSurface.withValues(alpha: 0.88),
                                              borderRadius: BorderRadius.circular(999),
                                            ),
                                            child: Text(
                                              agentStatus.isEmpty ? 'AI aktif' : agentStatus,
                                              maxLines: 1,
                                              overflow: TextOverflow.ellipsis,
                                              style: Theme.of(context)
                                                  .textTheme
                                                  .labelSmall
                                                  ?.copyWith(color: c.onInverseSurface),
                                            ),
                                          ),
                                        )
                                      else if (group.isNotEmpty)
                                        Align(
                                          alignment: Alignment.bottomLeft,
                                          child: Container(
                                            margin: const EdgeInsets.all(6),
                                            padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 3),
                                            decoration: BoxDecoration(
                                              color: c.primaryContainer,
                                              borderRadius: BorderRadius.circular(999),
                                            ),
                                            child: Text(
                                              group,
                                              maxLines: 1,
                                              style: Theme.of(context)
                                                  .textTheme
                                                  .labelSmall
                                                  ?.copyWith(color: c.onPrimaryContainer),
                                            ),
                                          ),
                                        ),
                                    ],
                                  ),
                                ),
                              ),
                            ],
                          ),
                        ),
                      ),
                    );
                  },
                );
              },
            ),
          ),
        ],
      ),
    );
  }
}
