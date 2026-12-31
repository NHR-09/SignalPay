import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'design.dart';
import 'guides.dart';
import 'payment.dart';

const nfc = MethodChannel('signalpay/nfc');

class NfcPage extends StatefulWidget {
  const NfcPage({super.key, this.share});
  final String? share;

  @override
  State<NfcPage> createState() => _NfcPageState();
}

class _NfcPageState extends State<NfcPage> {
  Map<String, bool>? status;
  String? method;
  String? message;
  bool get sharing => widget.share != null;

  @override
  void initState() {
    super.initState();
    refresh();
  }

  @override
  void dispose() {
    if (method != null) nfc.invokeMethod<void>('stop');
    super.dispose();
  }

  Future<void> refresh() async {
    try {
      final flags = await nfc.invokeMapMethod<String, bool>('status');
      if (mounted) setState(() => status = flags ?? {});
    } on PlatformException {
      if (mounted) setState(() => status = {});
    }
  }

  Future<void> start(String action) async {
    if (method != null) return;
    setState(() {
      method = action;
      message = null;
    });
    try {
      final value = await nfc.invokeMethod<String>(action, widget.share);
      if (!mounted ||
          value == null ||
          ModalRoute.of(context)?.isCurrent != true) {
        return;
      }
      if (sharing) {
        message = 'Address shared. Check your bank separately for any credit.';
      } else {
        final payee = Payee.parse(
          value,
          fromImage: true,
          recipient: action == 'phone' ? Recipient.person : null,
        );
        open(context, AmountPage(payee));
      }
    } on PlatformException catch (e) {
      message = e.message ?? 'NFC unavailable. Use a QR instead.';
    } on FormatException catch (e) {
      message = e.message;
    } finally {
      if (mounted) setState(() => method = null);
    }
  }

  @override
  Widget build(BuildContext context) {
    final enabled =
        status?['enabled'] == true && (!sharing || status?['share'] == true);
    final state = status == null
        ? 'Checking NFC…'
        : status?['available'] != true
        ? 'NFC unavailable'
        : status?['enabled'] != true
        ? 'NFC switched off'
        : !enabled
        ? 'Phone sharing unavailable'
        : 'NFC is on';
    return PageFrame(
      title: sharing ? 'Share by NFC' : 'Read by NFC',
      children: [
        Panel(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  const Icon(Icons.nfc_rounded, color: forest, size: 28),
                  const SizedBox(width: 10),
                  Expanded(child: Text(state, style: type(19, weight: 800))),
                  if (method == null)
                    IconButton(
                      onPressed: refresh,
                      tooltip: 'Refresh NFC',
                      icon: const Icon(Icons.refresh_rounded),
                    ),
                ],
              ),
              const SizedBox(height: 10),
              Text(
                !enabled
                    ? 'Check your phone settings or use a QR code instead.'
                    : sharing
                    ? 'For up to 30 seconds, one nearby reader can get your UPI ID, name and optional amount. Only start when you are ready.'
                    : 'Read a SignalPay phone or a tag with one UPI link. Check the details before choosing a payment method.',
                style: type(15, color: muted, height: 1.5),
              ),
              if (method != null) ...[
                const SizedBox(height: 20),
                const LinearProgressIndicator(color: forest),
                const SizedBox(height: 15),
                Text(
                  method == 'tag'
                      ? 'Hold your phone near the NFC tag.'
                      : sharing
                      ? 'Ask the payer to tap Read a phone. Hold both phones back to back.'
                      : 'On the other phone, choose Show my QR, then Share by NFC and start sharing. Hold both phones back to back.',
                  style: type(15),
                ),
                TextButton(
                  onPressed: () => nfc.invokeMethod<void>('stop'),
                  child: const Text('Cancel tap'),
                ),
              ] else if (enabled) ...[
                const SizedBox(height: 18),
                if (sharing)
                  ActionButton(
                    'Start sharing',
                    () => start('share'),
                    icon: Icons.nfc_rounded,
                  )
                else ...[
                  ActionButton(
                    'Read a phone',
                    () => start('phone'),
                    icon: Icons.smartphone_rounded,
                  ),
                  const SizedBox(height: 10),
                  SizedBox(
                    width: double.infinity,
                    child: OutlinedButton(
                      onPressed: () => start('tag'),
                      child: const Text('Read a UPI tag'),
                    ),
                  ),
                ],
              ],
            ],
          ),
        ),
        if (message != null) ...[
          const SizedBox(height: 12),
          Note(message!, warning: true),
        ],
        const SizedBox(height: 16),
        const Note(
          'NFC shares recipient details only. To pay, use your UPI app online or the bank menu with a mobile signal.',
        ),
      ],
    );
  }
}
