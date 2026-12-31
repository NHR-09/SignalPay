/// Test-only model of an issuer and one prepaid wallet. No device state,
/// bank APIs, signing keys or live payment code participate in this example.
enum DemoAction { bankPayment, preload, offlinePayment }

enum DemoResult {
  accepted('Accepted in demo'),
  insufficientBank('Insufficient bank balance'),
  insufficientWallet('Insufficient offline balance');

  const DemoResult(this.label);
  final String label;
}

class DemoLedger {
  static const initial = 50000; // paise
  int _bank = initial;
  int _wallet = 0;
  int _paid = 0;
  final _requests =
      <String, ({DemoAction action, int paise, DemoResult result})>{};

  int get bank => _bank;
  int get wallet => _wallet;
  int get paid => _paid;

  // Model one serial decision. A real issuer would need a durable atomic
  // balance check and debit across all channels, including wallet funding.
  DemoResult submit(String id, DemoAction action, int paise) {
    if (id.isEmpty || paise <= 0) throw ArgumentError('Invalid request');
    final previous = _requests[id];
    if (previous != null) {
      if (previous.action != action || previous.paise != paise) {
        throw StateError('Request ID already used with different details');
      }
      return previous.result;
    }

    final DemoResult result;
    if (action == DemoAction.offlinePayment && _wallet < paise) {
      result = DemoResult.insufficientWallet;
    } else if (action != DemoAction.offlinePayment && _bank < paise) {
      result = DemoResult.insufficientBank;
    } else {
      switch (action) {
        case DemoAction.bankPayment:
          _bank -= paise;
          _paid += paise;
        case DemoAction.preload:
          _bank -= paise;
          _wallet += paise;
        case DemoAction.offlinePayment:
          _wallet -= paise;
          _paid += paise;
      }
      result = DemoResult.accepted;
    }
    assert(_bank >= 0 && _wallet >= 0 && _bank + _wallet + _paid == initial);
    _requests[id] = (action: action, paise: paise, result: result);
    return result;
  }
}

class PaymentRace {
  PaymentRace({required this.offline, required int preload}) {
    if (preload < 0 ||
        preload > DemoLedger.initial ||
        (!offline && preload != 0)) {
      throw ArgumentError('Invalid preload');
    }
    if (preload > 0) _ledger.submit('load', DemoAction.preload, preload);
  }

  final bool offline;
  final _ledger = DemoLedger();
  int get bank => _ledger.bank;
  int get wallet => _ledger.wallet;
  int get paid => _ledger.paid;
  final _results = <String, DemoResult>{};
  DemoResult? resultFor(String phone) => _results[phone];

  void run({required bool bFirst}) {
    if (_results.isNotEmpty) return;
    for (final phone in bFirst ? ['B', 'A'] : ['A', 'B']) {
      final action = phone == 'B' && offline
          ? DemoAction.offlinePayment
          : DemoAction.bankPayment;
      _results[phone] = _ledger.submit(phone, action, DemoLedger.initial);
    }
  }
}
