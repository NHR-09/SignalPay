// Test-only state machine. No issuer, wallet or real authorisation.
// These objects all live in memory. The "protected" object represents the
// part that a production issuer would need to enforce OUTSIDE app storage.
enum ClaimResult { recorded, duplicate, conflict }

typedef Claim = ({int unit, String recipient, int paise});

class DemoIssuer {
  final _seen = <int, Claim>{};

  int get settledPaise =>
      _seen.values.fold(0, (sum, claim) => sum + claim.paise);

  int creditedTo(String recipient) => _seen.values
      .where((claim) => claim.recipient == recipient)
      .fold(0, (sum, claim) => sum + claim.paise);

  ClaimResult reconcile(Claim claim) {
    final previous = _seen[claim.unit];
    if (previous != null) {
      return previous == claim ? ClaimResult.duplicate : ClaimResult.conflict;
    }
    _seen[claim.unit] = claim;
    return ClaimResult.recorded;
  }
}

class DemoWallet {
  DemoWallet({required this.protected});
  final bool protected;
  static const unitPaise = 50000;
  int displayed = unitPaise;
  bool _consumed = false;

  Claim? spend(String recipient) {
    if (displayed != unitPaise || (protected && _consumed)) return null;
    // Conceptual atomic consume-before-release for one indivisible demo unit.
    _consumed = true;
    displayed = 0;
    return (unit: 1, recipient: recipient, paise: unitPaise);
  }

  void restoreAppSnapshot() {
    displayed = unitPaise;
    // A simulated trusted component outside this snapshot retains _consumed.
  }
}

class RollbackDemo {
  final app = DemoWallet(protected: false);
  final device = DemoWallet(protected: true);
  final appClaims = <Claim>[];
  final deviceClaims = <Claim>[];
  final appIssuer = DemoIssuer();
  final deviceIssuer = DemoIssuer();
  int step = 0;
  bool conflict = false;

  void advance() {
    switch (step) {
      case 0:
        appClaims.add(app.spend('Shravani')!);
        deviceClaims.add(device.spend('Shravani')!);
      case 1:
        app.restoreAppSnapshot();
        device.restoreAppSnapshot();
      case 2:
        final second = app.spend('Shop');
        final protectedSecond = device.spend('Shop');
        if (second != null) appClaims.add(second);
        if (protectedSecond != null) deviceClaims.add(protectedSecond);
      case 3:
        for (final claim in appClaims) {
          if (appIssuer.reconcile(claim) == ClaimResult.conflict) {
            conflict = true;
          }
        }
        for (final claim in deviceClaims) {
          deviceIssuer.reconcile(claim);
        }
      default:
        return;
    }
    step++;
  }
}
