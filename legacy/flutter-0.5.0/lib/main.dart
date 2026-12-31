import 'package:flutter/foundation.dart'
    show LicenseRegistry, LicenseEntryWithLineBreaks;
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'design.dart';
import 'guides.dart';
import 'payment.dart';
import 'receive.dart';
import 'nfc.dart';

void main() {
  LicenseRegistry.addLicense(() async* {
    yield LicenseEntryWithLineBreaks([
      'Manrope',
    ], await rootBundle.loadString('assets/fonts/OFL.txt'));
    yield LicenseEntryWithLineBreaks([
      'ZXing Core',
      'ZXing Android Embedded',
    ], await rootBundle.loadString('assets/apache-2.0.txt'));
  });
  runApp(const SignalPay());
}

class SignalPay extends StatelessWidget {
  const SignalPay({super.key});
  @override
  Widget build(BuildContext context) => MaterialApp(
    title: 'SignalPay',
    debugShowCheckedModeBanner: false,
    theme: appTheme(),
    home: const Home(),
  );
}

class Home extends StatefulWidget {
  const Home({super.key});
  @override
  State<Home> createState() => _HomeState();
}

class _HomeState extends State<Home> {
  bool reading = false;

  Future<void> readQr(String method) async {
    if (reading) return;
    setState(() => reading = true);
    try {
      final data = await phone.invokeMethod<String>(method);
      if (data == null || !mounted) return;
      final payee = Payee.parse(data, fromImage: true);
      open(context, AmountPage(payee));
    } on FormatException catch (error) {
      if (mounted) showProblem('QR not supported', error.message);
    } on PlatformException catch (error) {
      if (mounted) {
        showProblem(
          'Couldn’t read the QR',
          error.message ?? 'Try entering the UPI ID.',
        );
      }
    } finally {
      if (mounted) setState(() => reading = false);
    }
  }

  void showProblem(String title, String message) {
    showDialog<void>(
      context: context,
      builder: (context) => AlertDialog(
        title: Text(title, style: type(21, weight: 800)),
        content: Text(message, style: type(15)),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(context),
            child: const Text('Close'),
          ),
        ],
      ),
    );
  }

  @override
  Widget build(BuildContext context) => PageFrame(
    children: [
      Row(
        children: [
          const SignalMark(),
          const SizedBox(width: 10),
          Expanded(
            child: Text('SignalPay', style: type(23, weight: 800, spacing: -1)),
          ),
          IconButton.outlined(
            tooltip: 'How it works',
            onPressed: () => open(context, const HelpPage()),
            style: IconButton.styleFrom(
              side: const BorderSide(color: line),
              foregroundColor: forest,
            ),
            icon: const Icon(Icons.help_outline_rounded, size: 22),
          ),
        ],
      ),
      const SizedBox(height: 16),
      ClipRRect(
        borderRadius: BorderRadius.circular(28),
        child: ColoredBox(
          color: forest,
          child: CustomPaint(
            painter: const Ripples(),
            child: Padding(
              padding: const EdgeInsets.all(20),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Row(
                    children: [
                      const Icon(
                        Icons.signal_cellular_alt_rounded,
                        color: lime,
                        size: 18,
                      ),
                      const SizedBox(width: 6),
                      Expanded(
                        child: Text(
                          'UPI  /  MOBILE BANKING',
                          style: type(
                            11,
                            color: lime,
                            weight: 800,
                            spacing: 1.1,
                          ),
                        ),
                      ),
                    ],
                  ),
                  const SizedBox(height: 14),
                  LayoutBuilder(
                    builder: (context, constraints) {
                      final width = constraints.maxWidth;
                      final large =
                          MediaQuery.textScalerOf(context).scale(16) > 18;
                      return Row(
                        children: [
                          Expanded(
                            child: Text(
                              'One scan,\ntwo ways',
                              style: type(
                                width < 300 ? 27 : 32,
                                weight: 800,
                                height: 1.14,
                                spacing: -1.25,
                                color: Colors.white,
                              ),
                            ),
                          ),
                          if (width >= 255 && !large)
                            SizedBox(
                              width: width * .32,
                              child: const QrIllustration(),
                            ),
                        ],
                      );
                    },
                  ),
                  const SizedBox(height: 12),
                  Text(
                    'Use your UPI app online or try *99# with a mobile signal when data is off.',
                    style: type(
                      14,
                      color: const Color(0xffd5eae2),
                      weight: 500,
                      height: 1.5,
                    ),
                  ),
                  const SizedBox(height: 20),
                  Row(
                    children: [
                      Expanded(
                        child: ActionButton(
                          'Scan UPI QR',
                          reading ? null : () => readQr('scan'),
                          icon: Icons.qr_code_scanner_rounded,
                          bright: true,
                        ),
                      ),
                      const SizedBox(width: 10),
                      IconButton.filled(
                        style: IconButton.styleFrom(
                          backgroundColor: const Color(0xff225a51),
                          foregroundColor: Colors.white,
                          fixedSize: const Size.square(58),
                          shape: RoundedRectangleBorder(
                            borderRadius: BorderRadius.circular(16),
                          ),
                        ),
                        tooltip: 'Choose QR image',
                        icon: const Icon(Icons.image_outlined, size: 26),
                        onPressed: reading ? null : () => readQr('image'),
                      ),
                    ],
                  ),
                  if (reading) ...[
                    const SizedBox(height: 10),
                    const LinearProgressIndicator(color: lime),
                  ],
                ],
              ),
            ),
          ),
        ),
      ),
      const SizedBox(height: 18),
      Text('Send or receive', style: type(18, weight: 800, spacing: -.4)),
      const SizedBox(height: 12),
      Panel(
        padding: 0,
        child: Column(
          children: [
            _option(
              Icons.person_outline_rounded,
              'Pay a person',
              'Mobile number or UPI ID',
              () => open(context, const EnterPage(Recipient.person)),
            ),
            const Divider(height: 1, indent: 72, color: line),
            _option(
              Icons.storefront_rounded,
              'Pay a merchant',
              'Enter a shop’s UPI ID or link',
              () => open(context, const EnterPage(Recipient.merchant)),
            ),
            const Divider(height: 1, indent: 72, color: line),
            _option(
              Icons.qr_code_rounded,
              'Show my QR',
              'Share your UPI ID by QR or NFC',
              () => open(context, const ReceivePage()),
            ),
            const Divider(height: 1, indent: 72, color: line),
            _option(
              Icons.nfc_rounded,
              'Read by NFC',
              'Get a UPI ID from a phone or tag',
              () => open(context, const NfcPage()),
            ),
          ],
        ),
      ),
      const SizedBox(height: 12),
      Wrap(
        alignment: WrapAlignment.spaceEvenly,
        children: [
          TextButton.icon(
            onPressed: () => open(context, const ReviewPage()),
            icon: const Icon(Icons.dialpad_rounded, size: 19),
            label: Text(
              'Use *99#',
              style: type(14, weight: 800, color: forest),
            ),
          ),
          TextButton.icon(
            onPressed: () => open(context, const ReviewPage(voice: true)),
            icon: const Icon(Icons.phone_in_talk_outlined, size: 19),
            label: Text(
              'UPI 123PAY',
              style: type(14, weight: 800, color: forest),
            ),
          ),
        ],
      ),
    ],
  );

  Widget _option(
    IconData icon,
    String title,
    String subtitle,
    VoidCallback onTap,
  ) => InkWell(
    onTap: onTap,
    child: Padding(
      padding: const EdgeInsets.symmetric(horizontal: 15, vertical: 14),
      child: Row(
        children: [
          Container(
            width: 44,
            height: 44,
            decoration: BoxDecoration(
              borderRadius: BorderRadius.circular(14),
              color: const Color(0xffe9f3ed),
            ),
            child: Icon(icon, color: forest, size: 23),
          ),
          const SizedBox(width: 13),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(title, style: type(16, weight: 800)),
                const SizedBox(height: 3),
                Text(subtitle, style: type(13, color: muted, weight: 500)),
              ],
            ),
          ),
          const Icon(Icons.chevron_right_rounded, color: muted),
        ],
      ),
    ),
  );
}
