import 'package:flutter_test/flutter_test.dart';
import 'models/funding.dart';

void main() {
  for (final bFirst in [false, true]) {
    final first = bFirst ? 'B' : 'A';
    final second = bFirst ? 'A' : 'B';
    test('Online UPI and USSD share ₹500, $first reaches bank first', () {
      final race = PaymentRace(offline: false, preload: 0)..run(bFirst: bFirst);
      expect(race.resultFor(first), DemoResult.accepted);
      expect(race.resultFor(second), DemoResult.insufficientBank);
      expect(race.bank, 0);
      expect(race.wallet, 0);
      expect(race.paid, 50000);
      race.run(bFirst: !bFirst);
      expect(race.resultFor(second), DemoResult.insufficientBank);
    });
    test('Offline wallet only spends reserved money, $first goes first', () {
      for (final amount in [0, 1, 25000, 49999, 50000]) {
        final race = PaymentRace(offline: true, preload: amount);
        expect(race.bank, 50000 - amount);
        expect(race.wallet, amount);
        race.run(bFirst: bFirst);
        expect(
          race.resultFor('A'),
          amount == 0 ? DemoResult.accepted : DemoResult.insufficientBank,
        );
        expect(
          race.resultFor('B'),
          amount == 50000 ? DemoResult.accepted : DemoResult.insufficientWallet,
        );
        expect(race.paid, amount == 0 || amount == 50000 ? 50000 : 0);
        expect(race.bank + race.wallet + race.paid, 50000);
      }
    });
  }

  test(
    'A competing preload and bank debit cannot both consume the same funds',
    () {
      for (final action in [DemoAction.bankPayment, DemoAction.preload]) {
        final ledger = DemoLedger();
        final other = action == DemoAction.bankPayment
            ? DemoAction.preload
            : DemoAction.bankPayment;
        expect(ledger.submit('one', action, 50000), DemoResult.accepted);
        expect(ledger.submit('two', other, 50000), DemoResult.insufficientBank);
        expect(ledger.wallet + ledger.paid, 50000);
      }
    },
  );

  test(
    'Repeated requests cannot reload, re-debit or silently change a result',
    () {
      final ledger = DemoLedger();
      expect(
        ledger.submit('old', DemoAction.offlinePayment, 1),
        DemoResult.insufficientWallet,
      );
      for (var i = 0; i < 2; i++) {
        expect(
          ledger.submit('load', DemoAction.preload, 20000),
          DemoResult.accepted,
        );
        expect(
          ledger.submit('shop', DemoAction.offlinePayment, 5000),
          DemoResult.accepted,
        );
        expect(
          ledger.submit('bank', DemoAction.bankPayment, 1),
          DemoResult.accepted,
        );
        expect(
          ledger.submit('old', DemoAction.offlinePayment, 1),
          DemoResult.insufficientWallet,
        );
      }
      expect(ledger.bank, 29999);
      expect(ledger.wallet, 15000);
      expect(ledger.paid, 5001);
      expect(
        () => ledger.submit('load', DemoAction.preload, 1),
        throwsStateError,
      );
      expect(
        () => ledger.submit('load', DemoAction.bankPayment, 20000),
        throwsStateError,
      );
      expect(
        () => ledger.submit('bad', DemoAction.preload, -1),
        throwsArgumentError,
      );
    },
  );
}
