import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:signalpay/guides.dart';
import 'package:signalpay/payment.dart';
import 'package:signalpay/routing.dart';

void main() {
  var online = true;
  var service = 'available';
  var installed = true;
  var launchFails = false;
  final calls = <MethodCall>[];
  final info = <MethodCall>[];

  setUp(() {
    calls.clear();
    info.clear();
    online = true;
    service = 'available';
    installed = true;
    launchFails = false;
    final messenger =
        TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger;
    messenger.setMockMethodCallHandler(routes, (call) async {
      switch (call.method) {
        case 'status':
          info.add(call);
          return {'online': online, 'service': service};
        case 'apps':
          info.add(call);
          return installed
              ? {'test.bank.app': 'Test Bank'}
              : <String, String>{};
        case 'open':
          calls.add(call);
          if (launchFails) throw PlatformException(code: 'unavailable');
          return null;
        default:
          fail('Unexpected method');
      }
    });
    messenger.setMockMethodCallHandler(phone, (call) async {
      calls.add(call);
      return call.method == 'startMenu' ? 'requested' : null;
    });
  });

  Future<void> tap(WidgetTester t, String label) async {
    final target = find.text(label);
    await t.ensureVisible(target);
    await t.pumpAndSettle();
    await t.tap(target);
    await t.pumpAndSettle();
  }

  Future<void> review(WidgetTester t, {Payee? payee}) async {
    final recipient =
        payee ??
        Payee.parse(
          'upi://pay?pa=shop@bank&pn=Tea%20%26%20Co&mc=5812&am=500&mode=01',
        );
    await t.pumpWidget(
      MaterialApp(
        home: ReviewPage(
          transfer: (
            payee: recipient,
            paise: 50000,
            recipient: recipient.recipient ?? Recipient.person,
          ),
        ),
      ),
    );
    await t.pumpAndSettle();
  }

  testWidgets('merchant goes only to selected app with reviewed fields', (
    t,
  ) async {
    await review(t);
    expect(find.text('123PAY'), findsNothing);
    expect(calls, isEmpty);
    await tap(t, 'Choose UPI app');
    expect(info.last.arguments, {'manual': false});
    expect(calls, isEmpty);
    await tap(t, 'Test Bank');
    expect(calls.single.method, 'open');
    expect(calls.single.arguments, {
      'package': 'test.bank.app',
      'manual': false,
      'id': 'shop@bank',
      'paise': 50000,
      'label': 'Tea & Co',
      'category': '5812',
    });
    expect(find.textContaining('Status unknown'), findsOneWidget);
    expect(find.text('Choose UPI app'), findsNothing);
    expect(find.text('Start *99#'), findsNothing);
  });

  testWidgets('person by ID works over Wi-Fi without mobile service', (
    t,
  ) async {
    service = 'none';
    await review(t, payee: Payee.parse('anita@bank'));
    expect(find.text('*99#'), findsNothing);
    await tap(t, 'Choose UPI app');
    await tap(t, 'Test Bank');
    expect(calls.single.arguments['id'], 'anita@bank');
    expect(calls.single.arguments['category'], isNull);
  });

  testWidgets(
    'mobile launch never supplies a guessed address or personal data',
    (t) async {
      await review(t, payee: Payee.phone('9000000001'));
      expect(find.text('123PAY'), findsOneWidget);
      await tap(t, 'Choose UPI app');
      expect(info.last.arguments, {'manual': true});
      await tap(t, 'Test Bank');
      expect(calls.single.arguments, {
        'package': 'test.bank.app',
        'manual': true,
      });
    },
  );

  testWidgets('123PAY for mobile numbers uses a fixed voice destination', (
    t,
  ) async {
    online = false;
    await review(t, payee: Payee.phone('9000000001'));
    await tap(t, '123PAY');
    expect(find.text('Start *99#'), findsNothing);
    await tap(t, 'Open dialer · 9188 123 123');
    expect(calls.single.method, 'voice');
    expect(calls.single.arguments, isNull);
    expect(find.textContaining('Status unknown'), findsOneWidget);
  });

  testWidgets('no service blocks transfers and a refresh cannot auto-submit', (
    t,
  ) async {
    online = false;
    service = 'none';
    await review(t);
    expect(find.textContaining('Transfer blocked'), findsOneWidget);
    expect(find.text('Choose UPI app'), findsNothing);
    expect(find.text('Start *99#'), findsNothing);
    expect(find.text('My bank-linked SIM has signal'), findsNothing);
    service = 'available';
    await t.tap(find.byTooltip('Check connection again'));
    await t.pumpAndSettle();
    expect(find.text('Start *99#'), findsOneWidget);
    expect(calls, isEmpty);
  });

  testWidgets(
    'unconfirmed signal requires explicit choice, signal loss stops USSD',
    (t) async {
      online = false;
      service = 'unknown';
      await review(t);
      expect(find.text('Start *99#'), findsNothing);
      await tap(t, 'My bank-linked SIM has signal');
      service = 'none';
      await tap(t, 'Start *99#');
      expect(find.textContaining('Transfer blocked'), findsOneWidget);
      expect(calls, isEmpty);
    },
  );

  testWidgets('data lost while choosing app never starts another channel', (
    t,
  ) async {
    await review(t);
    await tap(t, 'Choose UPI app');
    online = false;
    await tap(t, 'Test Bank');
    expect(find.textContaining('Your connection changed'), findsOneWidget);
    expect(find.text('Start *99#'), findsOneWidget);
    expect(calls, isEmpty);
  });

  testWidgets('quick repeat taps only request the bank menu once', (t) async {
    online = false;
    await review(t);
    final target = find.text('Start *99#');
    await t.ensureVisible(target);
    await t.tap(target);
    await t.tap(target);
    await t.pumpAndSettle();
    expect(calls.single.method, 'startMenu');
    expect(find.textContaining('Status unknown'), findsOneWidget);
  });

  testWidgets('cancel, missing handler and launch error do not start a call', (
    t,
  ) async {
    await review(t);
    await tap(t, 'Choose UPI app');
    await tap(t, 'Cancel');
    expect(calls, isEmpty);
    installed = false;
    await tap(t, 'Choose UPI app');
    expect(find.textContaining('No compatible'), findsOneWidget);
    expect(calls, isEmpty);
    installed = true;
    launchFails = true;
    await tap(t, 'Choose UPI app');
    await tap(t, 'Test Bank');
    expect(calls.single.method, 'open');
    expect(find.textContaining('Could not open'), findsOneWidget);
  });

  testWidgets(
    'direct 123PAY calls only the fixed service, never the recipient',
    (t) async {
      online = false;
      await review(t, payee: Payee.phone('9000000001'));
      await tap(t, '123PAY');
      expect(calls, isEmpty);
      await tap(t, 'Call PNB · 9188 123 123');
      expect(calls.single.method, 'startVoice');
      expect(calls.single.arguments, isNull);
      expect(find.textContaining('Status unknown'), findsOneWidget);
      expect(find.textContaining('Open dialer'), findsNothing);
      expect(find.text('Start *99#'), findsNothing);
    },
  );

  testWidgets('signal loss at the last check blocks direct 123PAY too', (
    t,
  ) async {
    online = false;
    await review(t, payee: Payee.phone('9000000001'));
    await tap(t, '123PAY');
    service = 'none';
    await tap(t, 'Call PNB · 9188 123 123');
    expect(find.textContaining('Transfer blocked'), findsOneWidget);
    expect(calls, isEmpty);
  });
}
