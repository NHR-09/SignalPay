import 'dart:math' as math;
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

const forest = Color(0xff073f39);
const lime = Color(0xffd3f879);
const ink = Color(0xff112f2a);
const muted = Color(0xff536d68);
const paper = Color(0xfff5f7f3);
const line = Color(0xffdce5de);

TextStyle type(
  double size, {
  Color color = ink,
  int weight = 600,
  double? height,
  double? spacing,
}) => TextStyle(
  fontFamily: 'Manrope',
  color: color,
  fontSize: size,
  fontVariations: [FontVariation('wght', weight.toDouble())],
  fontWeight: FontWeight.values[weight ~/ 100 - 1],
  height: height ?? 1.4,
  letterSpacing: spacing ?? (size >= 20 ? -0.7 : 0),
);

ThemeData appTheme() {
  final border = OutlineInputBorder(
    borderRadius: BorderRadius.circular(16),
    borderSide: const BorderSide(color: line),
  );
  return ThemeData(
    useMaterial3: true,
    fontFamily: 'Manrope',
    scaffoldBackgroundColor: paper,
    colorScheme: ColorScheme.fromSeed(
      seedColor: forest,
      primary: forest,
      surface: paper,
    ),
    inputDecorationTheme: InputDecorationTheme(
      filled: true,
      fillColor: Colors.white,
      border: border,
      enabledBorder: border,
      focusedBorder: border.copyWith(
        borderSide: const BorderSide(color: forest, width: 2),
      ),
      errorMaxLines: 4,
      contentPadding: const EdgeInsets.all(18),
      hintStyle: type(16, color: muted, weight: 500),
    ),
    snackBarTheme: const SnackBarThemeData(
      behavior: SnackBarBehavior.floating,
      backgroundColor: forest,
    ),
  );
}

class PageFrame extends StatelessWidget {
  const PageFrame({super.key, required this.children, this.title});
  final List<Widget> children;
  final String? title;

  @override
  Widget build(BuildContext context) {
    return AnnotatedRegion<SystemUiOverlayStyle>(
      value: SystemUiOverlayStyle.dark,
      child: Scaffold(
        body: SafeArea(
          child: Align(
            alignment: Alignment.topCenter,
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 520),
              child: SingleChildScrollView(
                padding: const EdgeInsets.fromLTRB(20, 14, 20, 24),
                keyboardDismissBehavior:
                    ScrollViewKeyboardDismissBehavior.onDrag,
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    if (title != null) ...[
                      Row(
                        children: [
                          IconButton.filledTonal(
                            style: IconButton.styleFrom(
                              backgroundColor: Colors.white,
                              foregroundColor: forest,
                            ),
                            icon: const Icon(Icons.arrow_back_rounded),
                            tooltip: 'Go back',
                            onPressed: () => Navigator.pop(context),
                          ),
                          const SizedBox(width: 10),
                          Expanded(
                            child: Text(title!, style: type(20, weight: 800)),
                          ),
                        ],
                      ),
                      const SizedBox(height: 24),
                    ],
                    ...children,
                  ],
                ),
              ),
            ),
          ),
        ),
      ),
    );
  }
}

class Panel extends StatelessWidget {
  const Panel({super.key, required this.child, this.padding = 18});
  final Widget child;
  final double padding;

  @override
  Widget build(BuildContext context) => Material(
    color: Colors.white,
    clipBehavior: Clip.antiAlias,
    shape: RoundedRectangleBorder(
      borderRadius: BorderRadius.circular(22),
      side: const BorderSide(color: line),
    ),
    child: Padding(padding: EdgeInsets.all(padding), child: child),
  );
}

class ActionButton extends StatelessWidget {
  const ActionButton(
    this.label,
    this.onTap, {
    super.key,
    this.icon,
    this.bright = false,
  });
  final String label;
  final VoidCallback? onTap;
  final IconData? icon;
  final bool bright;

  @override
  Widget build(BuildContext context) {
    final color = bright ? forest : Colors.white;
    return FilledButton(
      onPressed: onTap,
      style: FilledButton.styleFrom(
        backgroundColor: bright ? lime : forest,
        foregroundColor: color,
        minimumSize: const Size(0, 58),
        padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 14),
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(16)),
      ),
      child: Row(
        mainAxisAlignment: MainAxisAlignment.center,
        children: [
          if (icon != null) ...[
            Icon(icon, size: 23),
            const SizedBox(width: 10),
          ],
          Flexible(
            child: Text(
              label,
              textAlign: TextAlign.center,
              style: type(16, weight: 800, color: color),
            ),
          ),
        ],
      ),
    );
  }
}

class Note extends StatelessWidget {
  const Note(this.message, {super.key, this.warning = false});
  final String message;
  final bool warning;
  @override
  Widget build(BuildContext context) {
    final color = warning ? const Color(0xff714304) : forest;
    return Container(
      decoration: BoxDecoration(
        color: warning ? const Color(0xffffefce) : const Color(0xffe2efe8),
        borderRadius: BorderRadius.circular(16),
      ),
      padding: const EdgeInsets.all(15),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Icon(
            warning ? Icons.info_outline_rounded : Icons.shield_outlined,
            color: color,
            size: 21,
          ),
          const SizedBox(width: 10),
          Expanded(
            child: Text(message, style: type(14, color: color, height: 1.48)),
          ),
        ],
      ),
    );
  }
}

class Steps extends StatelessWidget {
  const Steps(this.items, {super.key});
  final List<String> items;
  @override
  Widget build(BuildContext context) => Column(
    children: [
      for (final (i, item) in items.indexed)
        Padding(
          padding: const EdgeInsets.only(bottom: 16),
          child: Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              CircleAvatar(
                radius: 14,
                backgroundColor: forest,
                child: Text(
                  '${i + 1}',
                  style: type(14, color: lime, weight: 800),
                ),
              ),
              const SizedBox(width: 12),
              Expanded(child: Text(item, style: type(15, height: 1.55))),
            ],
          ),
        ),
    ],
  );
}

class SignalMark extends StatelessWidget {
  const SignalMark({super.key, this.size = 38});
  final double size;
  @override
  Widget build(BuildContext context) => Container(
    width: size,
    height: size,
    decoration: BoxDecoration(
      borderRadius: BorderRadius.circular(size * .32),
      color: forest,
    ),
    alignment: Alignment.center,
    child: Row(
      mainAxisSize: MainAxisSize.min,
      crossAxisAlignment: CrossAxisAlignment.end,
      children: [
        for (final h in [.24, .39, .54])
          Container(
            width: size * .11,
            height: size * h,
            margin: EdgeInsets.symmetric(horizontal: size * .043),
            decoration: BoxDecoration(
              color: lime,
              borderRadius: BorderRadius.circular(8),
            ),
          ),
      ],
    ),
  );
}

class QrIllustration extends StatelessWidget {
  const QrIllustration({super.key});
  @override
  Widget build(BuildContext context) => ExcludeSemantics(
    child: FittedBox(
      child: SizedBox(
        width: 108,
        height: 115,
        child: Stack(
          alignment: Alignment.center,
          clipBehavior: Clip.none,
          children: [
            Transform.rotate(
              angle: -.15,
              child: Container(
                width: 80,
                height: 94,
                decoration: BoxDecoration(
                  color: const Color(0xff80c9a7),
                  borderRadius: BorderRadius.circular(15),
                ),
              ),
            ),
            Transform.translate(
              offset: const Offset(6, -4),
              child: Transform.rotate(
                angle: .13,
                child: Container(
                  width: 82,
                  height: 96,
                  decoration: BoxDecoration(
                    color: Colors.white,
                    borderRadius: BorderRadius.circular(14),
                    boxShadow: const [
                      BoxShadow(
                        color: Color(0x33002723),
                        offset: Offset(0, 6),
                        blurRadius: 12,
                      ),
                    ],
                  ),
                  child: Column(
                    mainAxisAlignment: MainAxisAlignment.center,
                    children: [
                      const Icon(
                        Icons.qr_code_2_rounded,
                        size: 65,
                        color: forest,
                      ),
                      Container(
                        width: 40,
                        height: 5,
                        decoration: BoxDecoration(
                          color: forest,
                          borderRadius: BorderRadius.circular(4),
                        ),
                      ),
                    ],
                  ),
                ),
              ),
            ),
            Positioned(
              right: 0,
              bottom: 0,
              child: Container(
                width: 37,
                height: 37,
                decoration: BoxDecoration(
                  shape: BoxShape.circle,
                  color: lime,
                  border: Border.all(color: forest, width: 2.5),
                ),
                child: const Icon(
                  Icons.currency_rupee_rounded,
                  color: forest,
                  size: 22,
                ),
              ),
            ),
          ],
        ),
      ),
    ),
  );
}

class Ripples extends CustomPainter {
  const Ripples();
  @override
  void paint(Canvas canvas, Size size) {
    final paint = Paint()
      ..style = PaintingStyle.stroke
      ..strokeWidth = 1.1;
    final origin = Offset(size.width * .79, size.height * .36);
    for (var i = 0; i < 8; i++) {
      paint.color = Color.fromARGB(60 - 7 * i, 154, 223, 170);
      canvas.drawCircle(origin, math.min(size.width * .2, 72) + i * 22, paint);
    }
  }

  @override
  bool shouldRepaint(Ripples oldDelegate) => false;
}
