import 'dart:async';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:signalpay/nfc.dart';
import 'package:signalpay/guides.dart';

const personalLink = 'upi://pay?pa=anita%40bank&pn=Anita&cu=INR';
const merchantLink = 'upi://pay?pa=chai.counter%40bank&mc=5812&cu=INR';

void main() {
  final calls = <String>[];
  bool enabled = true;
  String link = personalLink;
  Completer<String?>? waiting;

  setUp(() {
    calls.clear();
    enabled = true;
    waiting = null;
    link = personalLink;
    final messenger =
        TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger;
    messenger.setMockMethodCallHandler(phone, (call) async {
      fail('An NFC scan must not invoke the phone channel');
    });
    messenger.setMockMethodCallHandler(nfc, (call) async {
      calls.add(call.method);
      if (call.method == 'status') {
        return {'available': true, 'enabled': enabled, 'share': true};
      }
      if (call.method == 'stop') {
        waiting?.complete(null);
        return null;
      }
      if (call.method == 'share') {
        expect(call.arguments, personalLink);
        return 'shared';
      }
      expect(call.arguments, isNull);
      if (waiting != null) return waiting!.future;
      return link;
    });
  });

  Future<void> tap(WidgetTester t, String label) async {
    final button = find.text(label);
    await t.ensureVisible(button);
    await t.tap(button);
    await t.pumpAndSettle();
  }

  Future<void> show(WidgetTester t, {String? share}) async {
    await t.pumpWidget(MaterialApp(home: NfcPage(share: share)));
    await t.pumpAndSettle();
  }

  testWidgets('phone tap carries an address to review without authorisation', (
    t,
  ) async {
    await show(t);
    await tap(t, 'Read a phone');
    expect(calls, ['status', 'phone']);
    expect(find.text('anita@bank'), findsOneWidget);
    expect(find.text('Transfer details'), findsOneWidget);
  });

  testWidgets('shop tag goes through the same parser and locks the amount', (
    t,
  ) async {
    link = '$merchantLink&am=25.95';
    await show(t);
    await tap(t, 'Read a UPI tag');
    expect(find.text('chai.counter@bank'), findsOneWidget);
    expect(t.widget<TextField>(find.byType(TextField)).readOnly, isTrue);
    expect(find.text('25.95'), findsOneWidget);
  });

  testWidgets('no unsupported link or order can start a transfer', (t) async {
    await show(t);
    for (final input in [
      'tel:999',
      'upi://pay?pa=anita%40example',
      'https://example.com',
      'upi://pay?pa=one@bank&tr=order',
      'upi://pay?pa=one@bank&pa=two@bank',
    ]) {
      link = input;
      await tap(t, 'Read a UPI tag');
      expect(find.byType(AmountPage), findsNothing);
      expect(find.text('Read a phone'), findsOneWidget);
    }
  });

  testWidgets('sharing is opt-in and does not claim to have received money', (
    t,
  ) async {
    await show(t, share: personalLink);
    expect(calls, ['status']);
    await tap(t, 'Start sharing');
    expect(calls, ['status', 'share']);
    expect(find.textContaining('Address shared'), findsOneWidget);
  });

  testWidgets('cancel clears the reader session', (t) async {
    waiting = Completer<String?>();
    await show(t);
    await t.tap(find.text('Read a phone'));
    await t.pump();
    await tap(t, 'Cancel tap');
    expect(calls, ['status', 'phone', 'stop']);
    expect(find.text('Read a phone'), findsOneWidget);
  });

  testWidgets(
    'NFC off leaves the user with a QR suggestion and no wallet controls',
    (t) async {
      enabled = false;
      await show(t);
      expect(find.text('NFC switched off'), findsOneWidget);
      expect(find.text('Read a phone'), findsNothing);
      expect(find.textContaining('wallet'), findsNothing);
      expect(find.textContaining('QR code'), findsOneWidget);
      expect(calls, ['status']);
    },
  );
}
