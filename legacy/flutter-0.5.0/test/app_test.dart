import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:signalpay/main.dart';
import 'package:signalpay/guides.dart';
import 'package:signalpay/routing.dart';

Future<void> tap(WidgetTester t, String text) async {
  final target = find.text(text);
  await t.ensureVisible(target);
  await t.pumpAndSettle();
  await t.tap(target);
  await t.pumpAndSettle();
}

void main() {
  final calls = <MethodCall>[];
  String? image;
  bool fail = false;
  String menuState = 'requested';
  setUp(() {
    calls.clear();
    image = null;
    fail = false;
    menuState = 'requested';
    TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
        .setMockMethodCallHandler(routes, (call) async {
          expect(call.method, 'status');
          return {'online': false, 'service': 'available'};
        });
    TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
        .setMockMethodCallHandler(phone, (call) async {
          calls.add(call);
          if (fail) throw PlatformException(code: 'unavailable');
          if (call.method == 'startMenu' || call.method == 'startVoice') {
            return menuState;
          }
          if (call.method == 'encodeQr') return Uint8List(41 * 41);
          return image;
        });
  });

  testWidgets('old sample QR is rejected and no practice screens remain', (
    t,
  ) async {
    image =
        'upi://pay?pa=chai.counter%40example&pn=Chai%20Corner&mc=5812&cu=INR';
    await t.pumpWidget(const SignalPay());
    expect(find.textContaining('demo'), findsNothing);
    await tap(t, 'Scan UPI QR');
    expect(find.text('QR not supported'), findsOneWidget);
    expect(calls.single.method, 'scan');
  });

  testWidgets('first call permission grant does not start 123PAY', (t) async {
    menuState = 'granted';
    await t.pumpWidget(const SignalPay());
    await tap(t, 'UPI 123PAY');
    expect(calls, isEmpty);
    await tap(t, 'Call PNB · 9188 123 123');
    expect(calls.single.method, 'startVoice');
    expect(calls.single.arguments, isNull);
    expect(find.textContaining('Tap Call PNB again'), findsOneWidget);
    expect(find.textContaining('Status unknown'), findsNothing);
    menuState = 'requested';
    await tap(t, 'Call PNB · 9188 123 123');
    expect(calls.length, 2);
    expect(calls.last.method, 'startVoice');
    expect(find.textContaining('Status unknown'), findsOneWidget);
  });

  testWidgets('direct voice permission denial keeps the dialer option', (
    t,
  ) async {
    menuState = 'denied';
    await t.pumpWidget(const SignalPay());
    await tap(t, 'UPI 123PAY');
    await tap(t, 'Call PNB · 9188 123 123');
    expect(calls.single.method, 'startVoice');
    expect(find.textContaining('permission is off'), findsOneWidget);
    await tap(t, 'Open dialer · 9188 123 123');
    expect(calls.last.method, 'voice');
    expect(calls.last.arguments, isNull);
  });

  testWidgets('manual input and amount are validated before the guide', (
    t,
  ) async {
    await t.pumpWidget(const SignalPay());
    await tap(t, 'Pay a merchant');
    await t.enterText(find.byType(TextField), 'tel:*99#');
    await tap(t, 'Continue');
    expect(find.textContaining('Use a UPI ID like'), findsOneWidget);
    await t.enterText(find.byType(TextField), 'shop@bank');
    await tap(t, 'Continue');
    await t.enterText(find.byType(TextField), '1.234');
    await tap(t, 'Review transfer');
    expect(find.textContaining('two decimal'), findsOneWidget);
    await t.enterText(find.byType(TextField), '55.70');
    await tap(t, 'Review transfer');
    expect(find.text('₹55.70'), findsOneWidget);
    expect(find.text('MERCHANT TRANSFER'), findsOneWidget);
    expect(calls, isEmpty);
    await tap(t, 'Start *99#');
    expect(calls.single.method, 'startMenu');
    expect(calls.single.arguments, isNull);
    expect(find.textContaining('Status unknown'), findsOneWidget);
    expect(find.text('Start *99#'), findsNothing);
  });
  testWidgets(
    'camera QR amount stays locked and no details enter dial intent',
    (t) async {
      image = 'upi://pay?pa=shop@bank&am=12.30';
      await t.pumpWidget(const SignalPay());
      await tap(t, 'Scan UPI QR');
      expect(t.widget<TextField>(find.byType(TextField)).readOnly, isTrue);
      expect(calls.single.method, 'scan');
      await tap(t, 'Merchant');
      await tap(t, 'Review transfer');
      expect(find.text('₹12.30'), findsOneWidget);
      await tap(t, 'Use dialer instead');
      expect(calls.last.method, 'menu');
      expect(calls.last.arguments, isNull);
    },
  );
  testWidgets('an order QR from a file cannot initiate a dial', (t) async {
    image = 'upi://pay?pa=shop@bank&tr=order1234';
    await t.pumpWidget(const SignalPay());
    await t.tap(find.byTooltip('Choose QR image'));
    await t.pumpAndSettle();
    expect(find.text('QR not supported'), findsOneWidget);
    expect(calls.single.method, 'image');
  });
  testWidgets('an unavailable voice dialer gives a manual option', (t) async {
    fail = true;
    await t.pumpWidget(const SignalPay());
    await tap(t, 'UPI 123PAY');
    expect(calls, isEmpty);
    await tap(t, 'Open dialer · 9188 123 123');
    expect(calls.single.method, 'voice');
    expect(calls.single.arguments, isNull);
    expect(find.textContaining('Dialer unavailable'), findsOneWidget);
  });
  testWidgets('small screen supports direct access to menu and help', (
    t,
  ) async {
    t.view.devicePixelRatio = 1;
    t.view.physicalSize = const Size(320, 620);
    addTearDown(t.view.reset);
    await t.pumpWidget(const SignalPay());
    await tap(t, 'Use *99#');
    await tap(t, 'Use dialer instead');
    expect(calls.single.method, 'menu');
    await tap(t, 'Back to home');
    await t.ensureVisible(find.byTooltip('How it works'));
    await t.tap(find.byTooltip('How it works'));
    await t.pumpAndSettle();
    expect(find.text('How it works'), findsOneWidget);
  });

  testWidgets('person by mobile requires a new tap after permission grant', (
    t,
  ) async {
    await t.pumpWidget(const SignalPay());
    await tap(t, 'Pay a person');
    await t.enterText(find.byType(TextField), '123');
    await tap(t, 'Continue');
    expect(find.textContaining('10-digit Indian'), findsOneWidget);
    await t.enterText(find.byType(TextField), '+91 90000 00001');
    await tap(t, 'Continue');
    await tap(t, '₹50');
    await tap(t, 'Review transfer');
    expect(find.text('PERSONAL TRANSFER'), findsOneWidget);
    expect(find.text('9000000001'), findsOneWidget);
    expect(find.textContaining('Send Money → Mobile Number'), findsOneWidget);
    expect(calls, isEmpty);
    menuState = 'granted';
    await tap(t, 'Start *99#');
    expect(calls.single.method, 'startMenu');
    expect(calls.single.arguments, isNull);
    expect(find.textContaining('Phone permission enabled'), findsOneWidget);
    expect(find.textContaining('Status unknown'), findsNothing);
    menuState = 'requested';
    await tap(t, 'Start *99#');
    expect(calls.length, 2);
    expect(find.textContaining('Status unknown'), findsOneWidget);
  });

  testWidgets('person by ID stays in app when permission is denied', (t) async {
    menuState = 'denied';
    await t.pumpWidget(const SignalPay());
    await tap(t, 'Pay a person');
    await tap(t, 'UPI ID');
    await t.enterText(find.byType(TextField), 'test@bank');
    await tap(t, 'Continue');
    await tap(t, '₹100');
    await tap(t, 'Review transfer');
    expect(find.textContaining('Send Money → UPI ID'), findsOneWidget);
    await tap(t, 'Start *99#');
    expect(find.textContaining('permission is off'), findsOneWidget);
    expect(calls.single.method, 'startMenu');
    await tap(t, 'Use dialer instead');
    expect(calls.last.method, 'menu');
  });

  testWidgets('direct start error never launches another service', (t) async {
    fail = true;
    await t.pumpWidget(const SignalPay());
    await tap(t, 'Use *99#');
    await tap(t, 'Start *99#');
    expect(find.textContaining('Direct start unavailable'), findsOneWidget);
    expect(calls.single.method, 'startMenu');
  });

  testWidgets('receive QR is strictly local and never shows a paid state', (
    t,
  ) async {
    await t.pumpWidget(const SignalPay());
    await tap(t, 'Show my QR');
    final fields = find.byType(TextField);
    await t.enterText(fields.at(0), 'anita@bank');
    await t.enterText(fields.at(1), 'Anita R');
    await t.enterText(fields.at(2), '55.50');
    await tap(t, 'Create personal QR');
    expect(calls.single.method, 'encodeQr');
    expect(
      calls.single.arguments,
      'upi://pay?pa=anita%40bank&pn=Anita%20R&cu=INR&am=55.50',
    );
    expect(find.text('My personal QR'), findsOneWidget);
    expect(find.textContaining('Never enter a PIN'), findsOneWidget);
    await tap(t, 'Done');
    expect(find.text('Show my QR'), findsOneWidget);
  });
}
