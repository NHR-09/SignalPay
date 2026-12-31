import 'dart:isolate';

import 'package:flutter_test/flutter_test.dart';
import 'models/rollback.dart';
import 'models/settlement.dart';

void main() {
  // Return only what survived on the recipient's side. The payer never syncs.
  VerifiedReceipt payInFull(OfflineReserve reserve) {
    final payer = reserve.provision();
    final receipt = payer.pay('Shravani', 50000);
    expect(payer.spendablePaise, 0);
    expect(() => payer.pay('Shop', 1), throwsStateError);
    expect(reserve.outstandingPaise, 50000);
    expect(reserve.creditedTo('Shravani'), 0);
    return receipt;
  }

  for (final reportLoss in [false, true]) {
    test('recipient settles alone, payer loss reported = $reportLoss', () {
      final reserve = OfflineReserve(50000);
      final receipt = payInFull(reserve);
      if (reportLoss) reserve.reportPayerLoss();
      expect(reserve.provision, throwsStateError);
      expect(reserve.outstandingPaise, 50000);

      expect(reserve.redeem(receipt), ClaimResult.recorded);
      expect(reserve.outstandingPaise, 0);
      reserve.reportPayerLoss();
      expect(reserve.redeem(receipt), ClaimResult.duplicate);
      expect(reserve.creditedTo('Shravani'), 50000);
      expect(reserve.outstandingPaise, 0);
    });
  }

  test('a later receipt can settle first without the missing payer log', () {
    final reserve = OfflineReserve(50000);
    final payer = reserve.provision();
    final first = payer.pay('Shop', 20000);
    final second = payer.pay('Shravani', 30000);
    reserve.reportPayerLoss();
    expect(reserve.redeem(second), ClaimResult.recorded);
    expect(reserve.creditedTo('Shravani'), 30000);
    expect(reserve.outstandingPaise, 20000);
    expect(reserve.provision, throwsStateError);
    expect(reserve.redeem(first), ClaimResult.recorded);
    expect(reserve.creditedTo('Shop'), 20000);
    expect(reserve.outstandingPaise, 0);
  });

  Future<VerifiedReceipt> copyToTerminal(VerifiedReceipt receipt) async {
    // A message boundary tests copying by value, not durable storage.
    final terminal = ReceivePort();
    try {
      terminal.sendPort.send(receipt);
      return await terminal.first as VerifiedReceipt;
    } finally {
      terminal.close();
    }
  }

  test('a backup and the original receipt share a single credit', () async {
    final reserve = OfflineReserve(50000);
    final original = payInFull(reserve);
    final copy = await copyToTerminal(original);
    expect(copy, isNot(same(original)));
    expect(reserve.redeem(copy), ClaimResult.recorded);
    expect(reserve.redeem(original), ClaimResult.duplicate);
    expect(reserve.creditedTo('Shravani'), 50000);
    expect(reserve.outstandingPaise, 0);
  });

  test('a terminal can settle after both phones disappear', () async {
    final reserve = OfflineReserve(50000);
    final terminalCopy = await copyToTerminal(payInFull(reserve));
    reserve.reportPayerLoss();
    expect(reserve.redeem(terminalCopy), ClaimResult.recorded);
    expect(reserve.redeem(terminalCopy), ClaimResult.duplicate);
    expect(reserve.creditedTo('Terminal'), 0);
    expect(reserve.creditedTo('Shravani'), 50000);
    expect(reserve.outstandingPaise, 0);
  });

  test('no surviving evidence is indistinguishable from no payment', () {
    final spent = OfflineReserve(50000);
    payInFull(spent); // The last receipt is lost before any upload.
    final unused = OfflineReserve(50000)..provision();
    for (final reserve in [spent, unused]) {
      reserve.reportPayerLoss();
      expect(reserve.creditedTo('Shravani'), 0);
      expect(reserve.outstandingPaise, 50000);
      expect(reserve.provision, throwsStateError);
    }
  });

  test('a replacement funded separately cannot consume the old claim', () {
    final original = OfflineReserve(50000);
    final receipt = payInFull(original);
    original.reportPayerLoss();
    final replacement = OfflineReserve(50000)..provision();
    expect(() => replacement.redeem(receipt), throwsArgumentError);
    expect(replacement.outstandingPaise, 50000);
    expect(original.redeem(receipt), ClaimResult.recorded);
    expect(original.creditedTo('Shravani'), 50000);
  });
}
