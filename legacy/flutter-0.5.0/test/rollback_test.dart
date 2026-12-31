import 'package:flutter_test/flutter_test.dart';
import 'models/rollback.dart';

void main() {
  test(
    'a fresh recipient cannot get the same protected unit after a restore',
    () {
      final demo = RollbackDemo();
      demo.advance();
      expect(demo.deviceClaims.single.recipient, 'Shravani');
      expect(demo.app.displayed, 0);
      expect(demo.device.displayed, 0);
      demo.advance();
      expect(demo.app.displayed, 50000);
      expect(demo.device.displayed, 50000);
      demo.advance();
      expect(demo.appClaims.length, 2);
      expect(demo.appClaims.last.recipient, 'Shop');
      expect(demo.deviceClaims.length, 1);
      expect(demo.conflict, isFalse);
      demo.advance();
      expect(demo.conflict, isTrue);
      expect(
        demo.deviceIssuer.reconcile(demo.deviceClaims.single),
        ClaimResult.duplicate,
      );
    },
  );

  test('identical retries are idempotent, conflicting claims are flagged', () {
    final issuer = DemoIssuer();
    const first = (unit: 1, recipient: 'Shravani', paise: 50000);
    const other = (unit: 1, recipient: 'Shop', paise: 50000);
    for (final claim in [first, first, other, first]) {
      final result = issuer.reconcile(claim);
      if (claim == other) expect(result, ClaimResult.conflict);
    }
    expect(issuer.reconcile(first), ClaimResult.duplicate);
    expect(
      issuer.reconcile((unit: 1, recipient: 'Shravani', paise: 1)),
      ClaimResult.conflict,
    );
    expect(
      issuer.reconcile((unit: 2, recipient: 'Shravani', paise: 50000)),
      ClaimResult.recorded,
    );
  });

  test('an exhausted unit stays exhausted on repeated app restores', () {
    final wallet = DemoWallet(protected: true);
    expect(wallet.spend('Shravani'), isNotNull);
    for (var i = 0; i < 5; i++) {
      wallet.restoreAppSnapshot();
      expect(wallet.spend('Shop'), isNull);
    }
  });
}
