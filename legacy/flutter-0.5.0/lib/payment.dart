enum Recipient { person, merchant }

/// Unverified details for a direct transfer.
class Payee {
  const Payee._(
    this.id, {
    this.label,
    this.category,
    this.fixedPaise,
    this.recipient,
    this.mobile = false,
  });

  final String id;
  final String? label;
  final String? category;
  final int? fixedPaise;
  final Recipient? recipient;
  final bool mobile;

  // Older releases issued sample QRs with this suffix. Reject those at
  // every entry point, including the QR generator.
  static bool _validId(String address) =>
      _id.hasMatch(address) && !address.toLowerCase().endsWith('@example');

  String get addressType => mobile ? 'Mobile Number' : 'UPI ID';

  // Only explicit person entry accepts a mobile number. Never derive one from
  // a QR or from the local part of a UPI ID, even if that part is numeric.
  factory Payee.phone(String input) {
    final value = input.trim().replaceAll(RegExp(r'[ -]'), '');
    final number = value.startsWith('+91') ? value.substring(3) : value;
    if (!RegExp(r'^[6-9][0-9]{9}$').hasMatch(number)) {
      throw const FormatException('Enter a 10-digit Indian mobile number.');
    }
    return Payee._(number, recipient: Recipient.person, mobile: true);
  }

  static String personalQr({
    required String id,
    required String name,
    String amount = '',
  }) {
    final address = id.trim();
    if (!_validId(address)) {
      throw const FormatException('Enter your own UPI ID, like name@bank.');
    }
    final label = name.trim();
    if (label.isEmpty || label.length > 60 || _unsafe.hasMatch(label)) {
      throw const FormatException(
        'Enter your name as registered with your bank.',
      );
    }
    final value = amount.isEmpty ? '' : '&am=${rupees(parsePaise(amount))}';
    return 'upi://pay?pa=${Uri.encodeComponent(address)}'
        '&pn=${Uri.encodeComponent(label)}&cu=INR$value';
  }

  static final _id = RegExp(
    r'^[a-zA-Z0-9][a-zA-Z0-9._-]{0,63}@[a-zA-Z][a-zA-Z0-9.-]{1,63}$',
  );
  static final _unsafe = RegExp(
    r'[\x00-\x1f\x7f-\x9f\u061c\u200b-\u200f\u2028-\u202e\u2060-\u206f\ufeff]',
  );
  static const _invalid = FormatException(
    'Use a UPI ID like shop@bank or a simple upi://pay QR.',
  );
  static const _unsupported = FormatException(
    'This QR has extra payment instructions. Use a connected UPI app to keep the order or payment details intact.',
  );

  // Discard only display or routing metadata found on simple static codes.
  // Reject references, signed requests, mandates and unfamiliar extensions.
  static const _fields = {
    'pa',
    'pn',
    'am',
    'cu',
    'mc',
    'mode',
    'purpose',
    'orgid',
    'ver',
    'qrmedium',
    'pincode',
  };

  factory Payee.parse(
    String input, {
    bool fromImage = false,
    Recipient? recipient,
  }) {
    final text = input.trim();
    if (text.length > 2048 || _unsafe.hasMatch(text)) throw _invalid;
    if (!fromImage && _validId(text)) {
      return Payee._(text, recipient: recipient);
    }
    if (!text.toLowerCase().startsWith('upi://pay?') ||
        text.contains('#') ||
        text.contains(r'\') ||
        RegExp(r'%(?![0-9A-Fa-f]{2})').hasMatch(text)) {
      throw _invalid;
    }

    final fields = <String, String>{};
    for (final pair in text.substring('upi://pay?'.length).split('&')) {
      if (pair.isEmpty) continue;
      final split = pair.indexOf('=');
      if (split <= 0) throw _invalid;
      final key = pair.substring(0, split).toLowerCase();
      if (fields.containsKey(key)) throw _invalid;
      final String value;
      try {
        value = Uri.decodeQueryComponent(pair.substring(split + 1));
      } on FormatException {
        throw _invalid;
      } on ArgumentError {
        throw _invalid;
      }
      if (_unsafe.hasMatch(value)) throw _invalid;
      if (!_fields.contains(key) && value.isNotEmpty) throw _unsupported;
      fields[key] = value;
    }
    final id = fields['pa'] ?? '';
    if (!_validId(id)) throw _invalid;
    if ((fields['cu'] ?? 'INR').toUpperCase() != 'INR') {
      throw const FormatException('Only Indian rupees (INR) are supported.');
    }
    if (!const {null, '', '00', '01', '02'}.contains(fields['mode']) ||
        !const {null, '', '00'}.contains(fields['purpose'])) {
      throw _unsupported;
    }
    final name = fields['pn']?.trim() ?? '';
    final rawAmount = fields['am'] ?? '';
    final category = fields['mc'] ?? '';
    if (category.isNotEmpty && !RegExp(r'^\d{4}$').hasMatch(category)) {
      throw _invalid;
    }
    // This is a hint for choosing instructions, never bank verification.
    final shopCode = category.isNotEmpty && category != '0000';
    return Payee._(
      id,
      recipient: shopCode ? Recipient.merchant : recipient,
      label: name.isEmpty || name.length > 80 ? null : name,
      category: category.isEmpty ? null : category,
      fixedPaise: rawAmount.isEmpty ? null : parsePaise(rawAmount),
    );
  }
}

// A conservative cap for this guide. Actual limits depend on the bank.
int parsePaise(String input) {
  final match = RegExp(r'^([0-9]{1,7})(?:\.([0-9]{1,2}))?$').firstMatch(input);
  if (match == null) {
    throw const FormatException('Enter rupees with up to two decimal places.');
  }
  final paise =
      int.parse(match[1]!) * 100 + int.parse((match[2] ?? '').padRight(2, '0'));
  if (paise < 1 || paise > 500000) {
    throw const FormatException('This guide supports ₹0.01 to ₹5,000.');
  }
  return paise;
}

String rupees(int paise) {
  final whole = paise ~/ 100;
  final fraction = paise % 100;
  return fraction == 0
      ? '$whole'
      : '$whole.${fraction.toString().padLeft(2, '0')}';
}
