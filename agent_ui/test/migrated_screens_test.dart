import 'package:browtic_agent/browser.dart';
import 'package:browtic_agent/main.dart';
import 'package:material_ui/material_ui.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  late List<(String, String?)> calls;
  void send(String name, [String? value]) => calls.add((name, value));
  setUp(() => calls = []);

  testWidgets('tabs overview filters by group and selects or closes tab by id', (t) async {
    await t.pumpWidget(
      BrowserApp(
        send: send,
        data: const {
          'page': 'tabs',
          'activeId': '1',
          'private': false,
          'items': [
            {'id': '1', 'title': 'Beranda', 'host': 'Tab baru', 'group': '', 'home': true, 'agentActive': false, 'agentStatus': ''},
            {'id': '2', 'title': 'Riset', 'host': 'arxiv.org', 'group': 'Riset AI', 'home': false, 'agentActive': true, 'agentStatus': 'Membaca'},
          ],
        },
      ),
    );
    await t.tap(find.text('Riset AI').first);
    await t.pumpAndSettle();
    await t.tap(find.text('Riset').first);
    await t.tap(find.byTooltip('Tutup tab').first);
    expect(calls, containsAllInOrder([('selectTab', '2'), ('closeTab', '2')]));
  });

  testWidgets('chat screen renders checkpoints, sends prompts and opens sources', (t) async {
    await t.pumpWidget(
      BrowserApp(
        send: send,
        data: const {
          'page': 'chat',
          'lang': 'Indonesia',
          'hasPage': true,
          'checkpoints': [
            {'runId': 'cp-1', 'goal': 'buka github', 'step': 2},
          ],
          'items': [
            {'id': 'm1', 'role': 'USER', 'text': 'Ringkas', 'working': false, 'sources': <String>[]},
            {'id': 'm2', 'role': 'ASSISTANT', 'text': 'Selesai', 'working': false, 'sources': ['https://example.org/doc']},
          ],
        },
      ),
    );
    await t.tap(find.text('Lanjutkan'));
    await t.tap(find.text('example.org'));
    await t.enterText(find.byType(TextField), 'tanya lanjut');
    await t.tap(find.byTooltip('Kirim'));
    expect(calls, [
      ('resumeCheckpoint', 'cp-1'),
      ('openUrl', 'https://example.org/doc'),
      ('sendPrompt', 'tanya lanjut'),
    ]);
  });

  testWidgets('settings root and storage pages dispatch expected navigation and clear actions', (t) async {
    await t.pumpWidget(
      BrowserApp(
        send: send,
        data: const {
          'page': 'settings_root',
          'title': 'Setelan',
          'blockedAds': 4,
          'profile': '',
          'private': false,
          'engine': 'Google',
          'autopilotLabel': 'Otomatis',
          'theme': 'Sistem',
          'zoom': 100,
          'version': '0.9.0-alpha.4',
        },
      ),
    );
    await t.tap(find.text('Penyimpanan & cache'));
    expect(calls, [('nav', 'STORAGE')]);

    calls.clear();
    await t.pumpWidget(
      BrowserApp(
        send: send,
        data: const {
          'page': 'settings_storage',
          'title': 'Penyimpanan',
          'webBytes': 2048,
          'shaderBytes': 1024,
          'faviconBytes': 512,
          'modelBytes': 4096,
        },
      ),
    );
    await t.tap(find.text('Hapus semua cache'));
    expect(calls, [('clearCache', 'all')]);
  });

  testWidgets('settings AI validates pairing URI scheme and accepts valid browtic-pair link', (t) async {
    await t.pumpWidget(
      BrowserApp(
        send: send,
        data: const {
          'page': 'settings_agent',
          'title': 'Agentic AI',
          'autopilot': 'AUTO',
          'autoFillQuiz': true,
          'watchAgent': true,
          'offlineCount': 1,
          'testStatus': '',
          'models': <Map<String, Object>>[],
          'roles': <Map<String, Object>>[],
        },
      ),
    );
    await t.enterText(find.byType(TextField), 'http://invalid');
    await t.ensureVisible(find.text('Hubungkan laptop'));
    await t.tap(find.text('Hubungkan laptop'));
    await t.pumpAndSettle();
    expect(find.text('Tautan harus diawali browtic-pair://'), findsOneWidget);
    expect(calls, isEmpty);

    const validUri = 'browtic-pair://pair?host=192.168.1.10&port=9443&fp=aaaa&code=123456&model=qwen';
    await t.enterText(find.byType(TextField), validUri);
    await t.tap(find.text('Hubungkan laptop'));
    expect(calls, [('pairShared', validUri)]);
  });

  testWidgets('task screen lets user pick suggest-only mode for quizzes', (t) async {
    Map<String, String>? payload;
    await t.pumpWidget(
      AgentApp(
        info: const {'host': 'example.org', 'autoFill': 'true'},
        send: (data) async {
          payload = data;
        },
      ),
    );
    await t.tap(find.text('Soal'));
    await t.pumpAndSettle();
    await t.tap(find.text('Hanya saran'));
    await t.pumpAndSettle();
    await t.drag(find.byType(ListView), const Offset(0, -300));
    await t.pumpAndSettle();
    await t.tap(find.text('Buat saran'));
    expect(payload, {'kind': 'quiz', 'limit': '', 'all': 'false', 'write': 'false'});
  });
}
