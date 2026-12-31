import 'package:browtic_agent/browser.dart';
import 'package:material_ui/material_ui.dart';
import 'package:flutter_test/flutter_test.dart';

const home = <String, Object>{
  'page': 'home',
  'engine': 'Google',
  'mode': 'Turbo',
  'chat': true,
  'items': [
    {'title': 'Demo Soal', 'host': 'demo.invalid', 'pinned': true},
    {'title': 'Portal', 'host': 'example.org', 'pinned': false},
  ],
};

void main() {
  late List<(String, String?)> calls;
  void send(String name, [String? value]) => calls.add((name, value));
  setUp(() => calls = []);

  testWidgets('editing and agent mode survive an icon update and resize', (
    t,
  ) async {
    t.view.devicePixelRatio = 1;
    t.view.physicalSize = const Size(393, 740);
    addTearDown(t.view.resetPhysicalSize);
    addTearDown(t.view.resetDevicePixelRatio);
    await t.pumpWidget(BrowserApp(data: home, send: send));
    await t.tap(find.text('Mode AI'));
    await t.enterText(find.byType(TextField), 'buka example.org');
    t.view.physicalSize = const Size(320, 300);
    await t.pumpWidget(
      BrowserApp(data: {...home, 'chat': false}, send: send, iconEpoch: 2),
    );
    await t.pumpAndSettle();
    expect(find.text('AI · Turbo'), findsOneWidget);
    expect(find.text('buka example.org'), findsOneWidget);
    expect(t.testTextInput.isVisible, isTrue);
    await t.testTextInput.receiveAction(TextInputAction.go);
    expect(calls, [('submit', 'buka example.org')]);
  });

  testWidgets('voice text is consumed once and submitted as search', (t) async {
    await t.pumpWidget(
      BrowserApp(data: {...home, 'voice': 'buku'}, send: send),
    );
    await t.pumpWidget(BrowserApp(data: home, send: send));
    await t.tap(find.byTooltip('Buka'));
    expect(calls, [('consumed', 'buku'), ('search', 'buku')]);
  });

  testWidgets('private home hides normal shortcuts, chat and AI', (t) async {
    await t.pumpWidget(
      BrowserApp(data: {...home, 'private': true, 'dark': true}, send: send),
    );
    expect(find.text('Demo Soal'), findsNothing);
    expect(find.text('Tugas baru'), findsNothing);
    expect(find.text('Mode AI'), findsNothing);
    expect(find.text('Chat AI'), findsNothing);
    await t.tap(find.text('Biasa'));
    expect(calls.single.$1, 'switch');
  });

  testWidgets('shortcuts, pin, task panel and downloads reach the browser', (
    t,
  ) async {
    await t.pumpWidget(BrowserApp(data: home, send: send));
    await t.tap(find.text('Demo Soal'));
    await t.longPress(find.text('Portal'));
    await t.pumpAndSettle();
    await t.tap(find.text('Sematkan'));
    await t.pumpAndSettle();
    await t.tap(find.text('Tugas baru'));
    await t.tap(find.text('Unduhan'));
    expect(calls, [
      ('open', 'demo.invalid'),
      ('sheet', 'open'),
      ('sheet', 'close'),
      ('pin', 'example.org'),
      ('tasks', null),
      ('downloads', null),
    ]);
  });

  testWidgets('system Back dismisses the shortcut menu without leaving home', (
    t,
  ) async {
    await t.pumpWidget(BrowserApp(data: home, send: send));
    await t.longPress(find.text('Portal'));
    await t.pumpAndSettle();
    expect(find.text('Sematkan'), findsOneWidget);
    expect(await t.binding.handlePopRoute(), isTrue);
    await t.pumpAndSettle();
    expect(find.text('Sematkan'), findsNothing);
    expect(find.text('Tugas baru'), findsOneWidget);
    expect(calls, [('sheet', 'open'), ('sheet', 'close')]);
  });

  for (final page in ['history', 'bookmarks']) {
    testWidgets('$page filters by URL and preserves selected item identity', (
      t,
    ) async {
      const first = {
        'title': 'Satu',
        'url': 'https://first.example/',
        'host': 'first.example',
      };
      const second = {
        'title': 'Dua',
        'url': 'https://second.example/',
        'host': 'second.example',
      };
      Widget list(List<Snapshot> items) =>
          BrowserApp(data: {'page': page, 'items': items}, send: send);
      await t.pumpWidget(list([first, second]));
      expect(
        find.byTooltip('Hapus data'),
        page == 'history' ? findsOneWidget : findsNothing,
      );
      await t.enterText(find.byType(TextField), 'SECOND');
      await t.pumpAndSettle();
      expect(find.text('Satu'), findsNothing);
      await t.tap(find.text('Dua'));
      await t.tap(find.byTooltip('Hapus'));
      expect(calls, [('open', second['url']), ('remove', second['url'])]);
      await t.pumpWidget(list([first]));
      await t.pumpAndSettle();
      expect(find.text('Tidak ada hasil'), findsOneWidget);
    });
  }

  testWidgets(
    'download filters, live progress and actions keep the correct item',
    (t) async {
      Widget page(int done) => BrowserApp(
        send: send,
        data: {
          'page': 'downloads',
          'items': [
            {
              'id': 'first',
              'name': 'one.zip',
              'domain': 'a.example',
              'status': 'RUNNING',
              'done': done,
              'total': 100,
              'speed': 10,
            },
            {
              'id': 'second',
              'name': 'two.pdf',
              'domain': 'b.example',
              'status': 'COMPLETED',
              'done': 60,
              'total': 60,
              'speed': 0,
            },
          ],
        },
      );
      await t.pumpWidget(page(12));
      await t.tap(find.text('Berjalan'));
      await t.pumpAndSettle();
      await t.pumpWidget(page(50));
      expect(find.textContaining('50%'), findsOneWidget);
      expect(find.text('two.pdf'), findsNothing);
      await t.tap(find.text('Batalkan'));
      await t.tap(find.text('Selesai'));
      await t.pumpAndSettle();
      await t.tap(find.text('Bagikan'));
      await t.tap(find.byTooltip('Hapus dari daftar'));
      expect(calls, [
        ('cancel', 'first'),
        ('share', 'second'),
        ('remove', 'second'),
      ]);
    },
  );

  testWidgets(
    'clear data requires confirmation and forgets it after selection changes',
    (t) async {
      await t.pumpWidget(BrowserApp(send: send, data: const {'page': 'clear'}));
      await t.tap(find.text('Hapus data terpilih'));
      await t.pumpAndSettle();
      expect(calls, isEmpty);
      await t.tap(find.text('Cache situs'));
      await t.pumpAndSettle();
      expect(find.text('Ya, hapus'), findsNothing);
      await t.tap(find.text('Hapus data terpilih'));
      await t.pumpAndSettle();
      await t.ensureVisible(find.text('Ya, hapus'));
      await t.tap(find.text('Ya, hapus'));
      expect(calls, [('confirmClear', 'history')]);
    },
  );
}
