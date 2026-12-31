import 'dart:math' as math;
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'design.dart';
import 'guides.dart';
import 'payment.dart';
import 'nfc.dart';

class ReceivePage extends StatefulWidget {
  const ReceivePage({super.key});

  @override
  State<ReceivePage> createState() => _ReceivePageState();
}

class _ReceivePageState extends State<ReceivePage> {
  final id = TextEditingController();
  final name = TextEditingController();
  final amount = TextEditingController();
  String? error;
  bool busy = false;

  @override
  void dispose() {
    id.dispose();
    name.dispose();
    amount.dispose();
    super.dispose();
  }

  Future<void> buildQr() async {
    if (busy) return;
    FocusScope.of(context).unfocus();
    setState(() {
      busy = true;
      error = null;
    });
    try {
      final link = Payee.personalQr(
        id: id.text,
        name: name.text,
        amount: amount.text,
      );
      final me = Payee.parse(link);
      final grid = await phone.invokeMethod<Uint8List>('encodeQr', link);
      if (!mounted) return;
      if (grid == null || grid.isEmpty || math.sqrt(grid.length) % 1 != 0) {
        throw const FormatException('Unable to create QR. Check your details.');
      }
      open(context, _QrPage(me, grid, link));
    } on FormatException catch (e) {
      error = e.message;
    } on PlatformException {
      error = 'Unable to create QR. Check your details.';
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  @override
  Widget build(BuildContext context) => PageFrame(
    title: 'Show my QR',
    children: [
      const Note(
        'Use your own personal UPI ID. Check it carefully. SignalPay cannot verify who owns the account.',
      ),
      const SizedBox(height: 22),
      for (final (title, hint, field, keyboard) in [
        ('Your UPI ID', 'name@bank', id, TextInputType.emailAddress),
        (
          'Your registered name',
          'Name on your bank account',
          name,
          TextInputType.name,
        ),
        (
          'Amount in rupees (optional)',
          'Let the sender choose',
          amount,
          const TextInputType.numberWithOptions(decimal: true),
        ),
      ]) ...[
        Text(title, style: type(15, weight: 800)),
        const SizedBox(height: 8),
        TextField(
          controller: field,
          readOnly: busy,
          autocorrect: false,
          enableSuggestions: false,
          enableIMEPersonalizedLearning: false,
          keyboardType: keyboard,
          textInputAction: field == amount
              ? TextInputAction.done
              : TextInputAction.next,
          decoration: InputDecoration(hintText: hint),
          style: type(16),
        ),
        const SizedBox(height: 18),
      ],
      if (error != null) ...[
        Note(error!, warning: true),
        const SizedBox(height: 14),
      ],
      ActionButton(
        'Create personal QR',
        busy ? null : buildQr,
        icon: Icons.qr_code_rounded,
      ),
      const SizedBox(height: 16),
      Text(
        'Your ID, name and optional amount are visible to anyone who scans the QR. Nothing is saved here.',
        style: type(14, color: muted),
      ),
    ],
  );
}

class _QrPage extends StatelessWidget {
  const _QrPage(this.me, this.grid, this.link);
  final Payee me;
  final Uint8List grid;
  final String link;

  @override
  Widget build(BuildContext context) => PageFrame(
    title: 'My personal QR',
    children: [
      Panel(
        child: Column(
          children: [
            Text(
              'CHECK YOUR UPI ID',
              style: type(12, color: muted, spacing: 1),
            ),
            const SizedBox(height: 6),
            Text(
              me.id,
              textAlign: TextAlign.center,
              style: type(21, weight: 800),
            ),
            Text(
              me.label!,
              style: type(16, color: muted),
              textAlign: TextAlign.center,
            ),
            const SizedBox(height: 12),
            ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 320),
              child: AspectRatio(
                aspectRatio: 1,
                child: Semantics(
                  image: true,
                  label: 'Personal UPI QR for ${me.id}',
                  child: CustomPaint(painter: _Modules(grid)),
                ),
              ),
            ),
            if (me.fixedPaise != null)
              Text('₹${rupees(me.fixedPaise!)}', style: type(28, weight: 800)),
          ],
        ),
      ),
      const SizedBox(height: 18),
      const Note(
        'Never enter a PIN to receive money. Confirm the credit in your own bank account. This QR is not proof of payment.',
      ),
      const SizedBox(height: 14),
      OutlinedButton.icon(
        onPressed: () => open(context, NfcPage(share: link)),
        icon: const Icon(Icons.nfc_rounded),
        label: const Text('Share by NFC'),
      ),
      const SizedBox(height: 8),
      ActionButton(
        'Done',
        () => Navigator.popUntil(context, (route) => route.isFirst),
      ),
      TextButton(
        onPressed: () => Navigator.pop(context),
        child: const Text('Edit details'),
      ),
    ],
  );
}

class _Modules extends CustomPainter {
  const _Modules(this.grid);
  final Uint8List grid;

  @override
  void paint(Canvas canvas, Size size) {
    final side = math.sqrt(grid.length).toInt();
    final cell = size.shortestSide / side;
    final paint = Paint()
      ..color = ink
      ..isAntiAlias = false;
    for (int i = 0; i < grid.length; i++) {
      if (grid[i] == 0) continue;
      final x = i % side, y = i ~/ side;
      canvas.drawRect(
        Rect.fromLTRB(x * cell, y * cell, (x + 1) * cell, (y + 1) * cell),
        paint,
      );
    }
  }

  @override
  bool shouldRepaint(_Modules oldDelegate) => oldDelegate.grid != grid;
}
