import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'design.dart';
import 'payment.dart';

const routes = MethodChannel('signalpay/routes');

enum Service { available, none, unknown }

enum Channel {
  upi('UPI app'),
  menu('*99#'),
  voice('123PAY');

  const Channel(this.label);
  final String label;
}

class Connection {
  const Connection(this.online, this.service);
  final bool online;
  final Service service;

  static Future<Connection> check() async {
    try {
      final state = await routes.invokeMapMethod<String, Object?>('status');
      return Connection(state?['online'] == true, switch (state?['service']) {
        'available' => Service.available,
        'none' => Service.none,
        _ => Service.unknown,
      });
    } on PlatformException {
      return const Connection(false, Service.unknown);
    } on MissingPluginException {
      return const Connection(false, Service.unknown);
    }
  }

  String get description {
    if (online) return 'Internet available';
    return switch (service) {
      Service.available => 'Mobile signal only',
      Service.none => 'No connection',
      Service.unknown => 'Mobile signal unknown',
    };
  }

  List<Channel> choices(
    Payee? payee, {
    required bool voice,
    bool confirmed = false,
  }) {
    final mobile =
        service == Service.available ||
        (service == Service.unknown && confirmed);
    if (payee == null) {
      return mobile ? [voice ? Channel.voice : Channel.menu] : [];
    }
    return [
      if (online) Channel.upi,
      if (mobile) Channel.menu,
      if (mobile && payee.mobile) Channel.voice,
    ];
  }
}

Future<String?> chooseApp(BuildContext context, Map<String, String> apps) {
  return showModalBottomSheet<String>(
    context: context,
    useSafeArea: true,
    showDragHandle: true,
    builder: (sheet) => SafeArea(
      child: ListView(
        padding: const EdgeInsets.fromLTRB(20, 0, 20, 20),
        shrinkWrap: true,
        children: [
          Text('Choose a UPI app', style: type(21, weight: 800)),
          const SizedBox(height: 12),
          const Note(
            'Only use an app you recognise and trust. SignalPay cannot verify these apps. Check the recipient and amount before approving.',
            warning: true,
          ),
          const SizedBox(height: 10),
          for (final app in apps.entries)
            ListTile(
              contentPadding: const EdgeInsets.symmetric(horizontal: 4),
              title: Text(
                app.value.replaceAll(
                  RegExp(r'[\x00-\x1f\u202a-\u202e\u2066-\u2069]'),
                  '',
                ),
                maxLines: 2,
                overflow: TextOverflow.ellipsis,
                style: type(16, weight: 800),
              ),
              subtitle: Text(app.key, style: type(13, color: muted)),
              trailing: const Icon(Icons.open_in_new_rounded, size: 20),
              onTap: () => Navigator.pop(sheet, app.key),
            ),
          TextButton(
            onPressed: () => Navigator.pop(sheet),
            child: const Text('Cancel'),
          ),
        ],
      ),
    ),
  );
}
