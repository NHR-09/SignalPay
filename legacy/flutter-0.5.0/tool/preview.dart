// Run with flutter test tool/preview.dart to render the app using offline fonts.
import 'dart:io';
import 'dart:ui' as ui;
import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:signalpay/main.dart';
import 'package:signalpay/nfc.dart';
import 'package:signalpay/routing.dart';

void main() {
  testWidgets('render local review screens', (t) async {
    t.view.devicePixelRatio = 1;
    t.view.physicalSize = const Size(390, 820);
    addTearDown(t.view.reset);
    for (final entry in {
      'Manrope': 'assets/fonts/Manrope.ttf',
      'MaterialIcons': 'fonts/MaterialIcons-Regular.otf',
    }.entries) {
      final font = FontLoader(entry.key)..addFont(rootBundle.load(entry.value));
      await font.load();
    }
    final key = GlobalKey();
    await t.pumpWidget(RepaintBoundary(key: key, child: const SignalPay()));
    await t.pumpAndSettle();
    Future<void> save(String name) async {
      final box =
          key.currentContext!.findRenderObject()! as RenderRepaintBoundary;
      await t.runAsync(() async {
        final image = await box.toImage(pixelRatio: 2);
        final bytes = await image.toByteData(format: ui.ImageByteFormat.png);
        final file = File('build/previews/$name.png');
        file.parent.createSync(recursive: true);
        file.writeAsBytesSync(bytes!.buffer.asUint8List());
        image.dispose();
      });
    }

    Future<void> tap(String label) async {
      await t.ensureVisible(find.text(label));
      await t.tap(find.text(label));
      await t.pumpAndSettle();
    }

    await save('home');
    bool online = true;
    String service = 'available';
    TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
        .setMockMethodCallHandler(routes, (call) async {
          expect(call.method, 'status');
          return {'online': online, 'service': service};
        });
    TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
        .setMockMethodCallHandler(
          nfc,
          (call) async => {'enabled': true, 'available': true, 'share': true},
        );
    await tap('Read by NFC');
    await save('nfc');
    await t.tap(find.byTooltip('Go back'));
    await t.pumpAndSettle();
    await tap('Pay a person');
    await save('person');
    await t.tap(find.byTooltip('Go back'));
    await t.pumpAndSettle();
    await tap('Show my QR');
    await save('receive');
    await t.tap(find.byTooltip('Go back'));
    await t.pumpAndSettle();
    await tap('Pay a merchant');
    await t.enterText(find.byType(TextField), 'shop@bank');
    await tap('Continue');
    await tap('₹100');
    await tap('Review transfer');
    await save('merchant');
    online = false;
    await t.tap(find.byTooltip('Check connection again'));
    await t.pumpAndSettle();
    await save('mobile');
    service = 'none';
    await t.tap(find.byTooltip('Check connection again'));
    await t.pumpAndSettle();
    await save('blocked');
    for (var i = 0; i < 3; i++) {
      await t.tap(find.byTooltip('Go back'));
      await t.pumpAndSettle();
    }
    service = 'available';
    await tap('UPI 123PAY');
    await save('voice');
    await t.tap(find.byTooltip('Go back'));
    await t.pumpAndSettle();
    t.view.physicalSize = const Size(360, 740);
    await t.pumpAndSettle();
    await save('small');
  });
}
