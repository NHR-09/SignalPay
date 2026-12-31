import 'package:flutter_test/flutter_test.dart';

import 'models/rollback.dart';

// These tests cover settlement accounting for an already valid claim only.
// They do not authenticate receipts or provide a wallet implementation.
void main() {
  Claim payAndDiscardPayer() {
    final payer = DemoWallet(protected: true);
    return payer.spend('Shravani')!;
  }

  test('recipient alone settles after permanent loss of the payer', () {
    final issuer = DemoIssuer();
    final receipt = payAndDiscardPayer();
    expect(issuer.settledPaise, 0);

    expect(issuer.reconcile(receipt), ClaimResult.recorded);
    expect(issuer.reconcile(receipt), ClaimResult.duplicate);
    expect(issuer.settledPaise, 50000);
    expect(issuer.creditedTo('Shravani'), 50000);
  });

  test(
    'a separate copy preserves the original beneficiary after both phones are gone',
    () {
      final issuer = DemoIssuer();
      final backup = <Claim>[];
      void saveCopy() {
        final original = payAndDiscardPayer();
        backup.add((
          unit: original.unit,
          paise: original.paise,
          recipient: original.recipient,
        ));
      }

      saveCopy();
      expect(issuer.reconcile(backup.single), ClaimResult.recorded);
      expect(issuer.creditedTo('Shravani'), 50000);
      expect(issuer.creditedTo('Backup operator'), 0);
      expect(issuer.reconcile(backup.single), ClaimResult.duplicate);
      expect(issuer.settledPaise, 50000);
    },
  );

  test('no surviving receipt leaves the same issuer record as no payment', () {
    final lost = DemoIssuer();
    final unspent = DemoIssuer();
    payAndDiscardPayer(); // No upload and no retained copy.
    expect(lost.settledPaise, unspent.settledPaise);
    expect(lost.creditedTo('Shravani'), 0);
    expect(DemoWallet.unitPaise - lost.settledPaise, 50000);
  });
}
