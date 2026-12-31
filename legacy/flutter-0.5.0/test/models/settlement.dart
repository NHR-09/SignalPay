import 'rollback.dart';

// Test only. One reserve represents a single, already funded INR issuance.
// Assume the provider has verified the proof. The private constructor only
// models that boundary. The test has no signatures, keys or durable storage.
final class VerifiedReceipt {
  VerifiedReceipt._(this.issuanceId, this.claim);

  final int issuanceId;
  final Claim claim;
}

final class IssuedWallet {
  IssuedWallet._(this._issuanceId, this._remaining);

  final int _issuanceId;
  int _remaining;
  int _sequence = 0;
  int get spendablePaise => _remaining;

  // Assume a trusted device that consumes value before releasing the receipt.
  VerifiedReceipt pay(String recipient, int paise) {
    if (recipient.isEmpty || paise <= 0) throw ArgumentError('Invalid payment');
    if (paise > _remaining) throw StateError('Insufficient offline balance');
    _remaining -= paise;
    return VerifiedReceipt._(_issuanceId, (
      unit: ++_sequence,
      recipient: recipient,
      paise: paise,
    ));
  }
}

enum FundingState { funded, issued, reportedLost }

final class OfflineReserve {
  OfflineReserve(this.fundedPaise) {
    if (fundedPaise <= 0) throw ArgumentError.value(fundedPaise);
  }

  // Issuer-assigned ID copied by value. Unique only within this simulation.
  static int _nextIssuanceId = 0;
  final int _issuanceId = ++_nextIssuanceId;
  final int fundedPaise;
  final _issuer = DemoIssuer();
  FundingState _state = FundingState.funded;

  int get outstandingPaise => fundedPaise - _issuer.settledPaise;
  int creditedTo(String recipient) => _issuer.creditedTo(recipient);

  IssuedWallet provision() {
    if (_state != FundingState.funded) {
      throw StateError('Cannot issue the same funds again');
    }
    _state = FundingState.issued;
    return IssuedWallet._(_issuanceId, fundedPaise);
  }

  void reportPayerLoss() => _state = FundingState.reportedLost;

  // Loss affects provisioning only. A receipt needs no payer state, upload
  // or acknowledgement. Only its named recipient can receive the credit.
  ClaimResult redeem(VerifiedReceipt receipt) {
    if (receipt.issuanceId != _issuanceId) {
      throw ArgumentError('Receipt belongs to a different issuance');
    }
    return _issuer.reconcile(receipt.claim);
  }
}
