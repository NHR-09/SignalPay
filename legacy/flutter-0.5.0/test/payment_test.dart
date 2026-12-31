import 'package:flutter_test/flutter_test.dart';
import 'package:signalpay/payment.dart';

void main() {
  test('explicit mobile numbers stay separate from UPI IDs and QR content', () {
    final payee = Payee.phone('+91 90000-00001');
    expect(payee.id, '9000000001');
    expect(payee.mobile, isTrue);
    expect(payee.recipient, Recipient.person);
    expect(Payee.parse('9000000001@bank').mobile, isFalse);
    expect(
      () => Payee.parse('9000000001', fromImage: true),
      throwsFormatException,
    );
    for (final number in [
      '*99#',
      '+1 9000000001',
      '9000000001#',
      'phone:9000000001',
      '12345',
      '9000000001@bank',
      '9000000001;12',
    ]) {
      expect(() => Payee.phone(number), throwsFormatException);
    }
  });

  test(
    'a nonzero category code keeps merchant guidance even in personal entry',
    () {
      expect(
        Payee.parse(
          'upi://pay?pa=shop@bank&mc=5812',
          recipient: Recipient.person,
        ).recipient,
        Recipient.merchant,
      );
      expect(Payee.parse('upi://pay?pa=person@bank&mc=0000').recipient, isNull);
      expect(
        () => Payee.parse('upi://pay?pa=person@bank&mc=abcd'),
        throwsFormatException,
      );
    },
  );

  test(
    'personal QR data round trips without adding recipient instructions',
    () {
      final link = Payee.personalQr(
        id: 'anita@bank',
        name: 'Anita & Uma + कुमार',
        amount: '0.01',
      );
      final p = Payee.parse(link, fromImage: true);
      expect(p.fixedPaise, 1);
      expect(p.label, 'Anita & Uma + कुमार');
      expect(p.id, 'anita@bank');
      expect(
        Payee.parse(Payee.personalQr(id: 'a@bank', name: 'A')).fixedPaise,
        isNull,
      );
      expect(
        () => Payee.personalQr(id: 'upi://pay?pa=a@bank', name: 'A'),
        throwsFormatException,
      );
      expect(
        () => Payee.personalQr(id: 'a@bank', name: ''),
        throwsFormatException,
      );
      expect(
        () => Payee.personalQr(id: 'a@bank', name: 'A', amount: '0'),
        throwsFormatException,
      );
    },
  );
  test('parses a merchant ID and decodes the display label', () {
    final payee = Payee.parse(
      'upi://pay?pa=Shop.23%40bank&pn=Ravi+%26+Sons&am=25.20&cu=INR&mc=5311&mode=02',
    );
    expect(payee.id, 'Shop.23@bank');
    expect(payee.label, 'Ravi & Sons');
    expect(payee.fixedPaise, 2520);
    expect(payee.category, '5311');
  });
  test('manual ID is opt-in, empty reference is allowed', () {
    expect(Payee.parse('  cafe@bank ').id, 'cafe@bank');
    expect(
      () => Payee.parse('cafe@bank', fromImage: true),
      throwsFormatException,
    );
    expect(Payee.parse('UPI://PAY?pa=cafe@bank&tr=&cu=INR').fixedPaise, isNull);
  });
  test(
    'previous sample addresses cannot be used for any transfer or shared QR',
    () {
      for (final id in ['anita@example', 'chai.counter@Example']) {
        expect(() => Payee.parse(id), throwsFormatException);
        expect(
          () => Payee.parse(
            'upi://pay?pa=${Uri.encodeComponent(id)}&mc=5812',
            fromImage: true,
          ),
          throwsFormatException,
        );
        expect(
          () => Payee.personalQr(id: id, name: 'A'),
          throwsFormatException,
        );
      }
    },
  );
  test('handles amounts exactly in paise', () {
    expect(parsePaise('0.01'), 1);
    expect(parsePaise('3.5'), 350);
    expect(parsePaise('5000.00'), 500000);
    expect(rupees(500000), '5000');
    expect(rupees(3207), '32.07');
    expect(rupees(10), '0.10');
    for (final value in [
      '',
      ' 1',
      '0',
      '0.00',
      '1.201',
      '1,000',
      '1e3',
      'NaN',
      '-1',
      '5000.01',
    ]) {
      expect(() => parsePaise(value), throwsFormatException, reason: value);
    }
  });

  test('rejects instructions that cannot safely transfer via USSD', () {
    for (final field in [
      'cu=USD',
      'am=0',
      'am=1.001',
      'am=-20',
      'am=5001',
      'tr=order123',
      'tid=order',
      'sign=abc',
      'tn=order-440',
      'url=https://example.org',
      'purpose=02',
      'mode=15',
      'qrExpire=2030',
      'unknown=extension',
      'PA=another@bank',
      'am=1&AM=2',
      'pn=Wrong%E2%80%AE',
      'pn=bad%0a',
      'pn=broken%',
      'pn=%FF',
      'pn=bad#fragment',
    ]) {
      expect(
        () => Payee.parse('upi://pay?pa=cafe@bank&$field'),
        throwsFormatException,
        reason: field,
      );
    }
  });

  test('links, codes, and malformed IDs cannot set a dial target', () {
    for (final input in [
      '*99#',
      'tel:911',
      'sms:1234',
      'https://example.org',
      'upi://pay@evil?pa=cafe@bank',
      'upi://mandate?pa=cafe@bank',
      'upi://pay?pn=fake',
      'upi://pay?pa=123*99%23@bank',
      'upi://pay?pa=foo%2540bar',
      'upi://pay?pa=user@bank%00',
      'upi://pay?pa=@bank',
      'a@@bank',
      'x y@bank',
      'upi://pay?pa=first@bank&p%61=second@bank',
    ]) {
      expect(() => Payee.parse(input), throwsFormatException, reason: input);
    }
  });
}
