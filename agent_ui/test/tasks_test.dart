import 'package:browtic_agent/main.dart';
import 'package:material_ui/material_ui.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  testWidgets('starts navigation with an explicit fallback', (t) async {
    Map<String, String>? task;
    await t.pumpWidget(
      AgentApp(
        info: const {},
        send: (data) async {
          task = data;
        },
      ),
    );
    await t.enterText(find.byType(TextField).first, 'buka example.org');
    await t.enterText(find.byType(TextField).last, 'example.net');
    await t.ensureVisible(find.text('Mulai navigasi'));
    await t.tap(find.text('Mulai navigasi'));
    expect(task, {
      'kind': 'navigate',
      'goal': 'buka example.org',
      'backup': 'example.net',
    });
  });

  testWidgets('correction does not start a new task', (t) async {
    Map<String, String>? task;
    await t.pumpWidget(
      AgentApp(
        info: const {'running': 'true'},
        send: (data) async {
          task = data;
        },
      ),
    );
    await t.enterText(find.byType(TextField), 'ganti ke example.net');
    await t.ensureVisible(find.text('Perbarui tugas'));
    await t.tap(find.text('Perbarui tugas'));
    expect(task?['kind'], 'correct');
  });

  testWidgets('rejects zero and passes global limit', (t) async {
    Map<String, String>? task;
    await t.pumpWidget(
      AgentApp(
        info: const {'host': 'example.org'},
        send: (data) async {
          task = data;
        },
      ),
    );
    await t.tap(find.text('Soal'));
    await t.pumpAndSettle();
    await t.tap(find.byType(Switch));
    await t.enterText(find.byType(TextField), '0');
    await t.drag(find.byType(ListView), const Offset(0, -300));
    await t.pumpAndSettle();
    await t.tap(find.text('Mulai mengisi'));
    await t.pumpAndSettle();
    expect(task, isNull);
    await t.enterText(find.byType(TextField), '5');
    await t.drag(find.byType(ListView), const Offset(0, -300));
    await t.pumpAndSettle();
    await t.tap(find.text('Mulai mengisi'));
    expect(task, {'kind': 'quiz', 'limit': '5', 'all': 'true', 'write': 'true'});
  });
}
