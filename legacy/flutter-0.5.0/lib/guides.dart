import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'design.dart';
import 'payment.dart';
import 'routing.dart';

const phone = MethodChannel('signalpay/phone');

void open(BuildContext context, Widget page) {
  Navigator.push(context, MaterialPageRoute<void>(builder: (_) => page));
}

class EnterPage extends StatefulWidget {
  const EnterPage(this.recipient, {super.key});
  final Recipient recipient;
  @override
  State<EnterPage> createState() => _EnterPageState();
}

class _EnterPageState extends State<EnterPage> {
  final input = TextEditingController();
  String? error;
  late bool mobile = widget.recipient == Recipient.person;

  @override
  void dispose() {
    input.dispose();
    super.dispose();
  }

  void next() {
    try {
      final payee = mobile
          ? Payee.phone(input.text)
          : Payee.parse(input.text, recipient: widget.recipient);
      setState(() => error = null);
      FocusScope.of(context).unfocus();
      open(context, AmountPage(payee));
    } on FormatException catch (problem) {
      setState(() => error = problem.message);
    }
  }

  @override
  Widget build(BuildContext context) => PageFrame(
    title: widget.recipient == Recipient.person
        ? 'Pay a person'
        : 'Pay a merchant',
    children: [
      if (widget.recipient == Recipient.person) ...[
        SegmentedButton<bool>(
          segments: const [
            ButtonSegment(value: true, label: Text('Mobile')),
            ButtonSegment(value: false, label: Text('UPI ID')),
          ],
          selected: {mobile},
          onSelectionChanged: (selection) {
            FocusScope.of(context).unfocus();
            setState(() {
              mobile = selection.single;
              input.clear();
              error = null;
            });
          },
        ),
        const SizedBox(height: 22),
      ],
      Text(
        mobile ? 'UPI-linked mobile number' : 'Recipient’s UPI ID or link',
        style: type(15, weight: 800),
      ),
      const SizedBox(height: 10),
      TextField(
        controller: input,
        key: ValueKey(mobile),
        keyboardType: mobile ? TextInputType.phone : TextInputType.emailAddress,
        autocorrect: false,
        enableSuggestions: false,
        enableIMEPersonalizedLearning: false,
        textInputAction: TextInputAction.next,
        onSubmitted: (_) => next(),
        style: type(17),
        inputFormatters: [LengthLimitingTextInputFormatter(2049)],
        decoration: InputDecoration(
          hintText: mobile
              ? '10-digit number'
              : widget.recipient == Recipient.person
              ? 'name@bank'
              : 'shop@bank',
          errorText: error,
        ),
      ),
      const SizedBox(height: 18),
      ActionButton('Continue', next),
      const SizedBox(height: 20),
      Note(
        mobile
            ? 'Confirm the number with the recipient. If your bank does not support mobile transfers, ask for their UPI ID.'
            : 'Use a UPI ID or a simple upi://pay link. Never enter a PIN, OTP or card details here.',
      ),
    ],
  );
}

class AmountPage extends StatefulWidget {
  const AmountPage(this.payee, {super.key});
  final Payee payee;
  @override
  State<AmountPage> createState() => _AmountPageState();
}

class _AmountPageState extends State<AmountPage> {
  late Recipient? recipient = widget.payee.recipient;
  late final amount = TextEditingController(
    text: widget.payee.fixedPaise == null
        ? ''
        : rupees(widget.payee.fixedPaise!),
  );
  String? error;

  @override
  void dispose() {
    amount.dispose();
    super.dispose();
  }

  void next() {
    if (recipient == null) {
      setState(() => error = 'Choose Person or Merchant first.');
      return;
    }
    try {
      final paise = parsePaise(amount.text);
      setState(() => error = null);
      FocusScope.of(context).unfocus();
      open(
        context,
        ReviewPage(
          transfer: (payee: widget.payee, paise: paise, recipient: recipient!),
        ),
      );
    } on FormatException catch (problem) {
      setState(() => error = problem.message);
    }
  }

  @override
  Widget build(BuildContext context) {
    final payee = widget.payee;
    final fixed = payee.fixedPaise != null;
    return PageFrame(
      title: 'Transfer details',
      children: [
        Panel(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                '${payee.addressType.toUpperCase()}  •  UNVERIFIED',
                style: type(11, color: muted, spacing: 1, weight: 800),
              ),
              const SizedBox(height: 8),
              Text(payee.id, style: type(21, weight: 800)),
              if (payee.label != null) ...[
                const SizedBox(height: 5),
                Text(
                  'QR label · ${payee.label}',
                  style: type(14, color: muted),
                ),
              ],
            ],
          ),
        ),
        if (payee.recipient == null) ...[
          const SizedBox(height: 18),
          Text('Who are you paying?', style: type(15, weight: 800)),
          const SizedBox(height: 8),
          SegmentedButton<Recipient>(
            segments: const [
              ButtonSegment(value: Recipient.person, label: Text('Person')),
              ButtonSegment(value: Recipient.merchant, label: Text('Merchant')),
            ],
            emptySelectionAllowed: true,
            selected: {?recipient},
            onSelectionChanged: (choice) => setState(() {
              recipient = choice.firstOrNull;
              error = null;
            }),
          ),
        ],
        const SizedBox(height: 24),
        Text(
          fixed ? 'Amount from QR' : 'Amount in rupees',
          style: type(15, weight: 800),
        ),
        const SizedBox(height: 10),
        TextField(
          controller: amount,
          readOnly: fixed,
          style: type(30, weight: 800),
          keyboardType: const TextInputType.numberWithOptions(decimal: true),
          enableIMEPersonalizedLearning: false,
          onSubmitted: (_) => next(),
          decoration: InputDecoration(
            errorText: error,
            hintText: '0.00',
            hintStyle: type(30, color: muted, weight: 500),
            prefixText: '₹ ',
            prefixStyle: type(28, weight: 700),
            suffixIcon: fixed ? const Icon(Icons.lock_outline) : null,
          ),
        ),
        if (!fixed) ...[
          const SizedBox(height: 8),
          Wrap(
            spacing: 8,
            children: [
              for (final value in ['50', '100', '500'])
                ActionChip(
                  label: Text(
                    '₹$value',
                    style: type(14, color: forest, weight: 700),
                  ),
                  side: const BorderSide(color: line),
                  backgroundColor: Colors.white,
                  onPressed: () => setState(() {
                    amount.text = value;
                    error = null;
                  }),
                ),
            ],
          ),
        ],
        const SizedBox(height: 12),
        Text(
          'App limit ₹5,000. Your bank may set a lower limit.',
          style: type(13, color: muted),
        ),
        const SizedBox(height: 20),
        ActionButton(
          'Review transfer',
          next,
          icon: Icons.arrow_forward_rounded,
        ),
        const SizedBox(height: 18),
        if (recipient == Recipient.merchant)
          const Note(
            'Check that the shop accepts a direct transfer. For an order or invoice, use the shop’s checkout instead.',
            warning: true,
          )
        else
          const Note(
            'Confirm the details with the recipient. Only approve if the bank shows the correct name and amount.',
          ),
      ],
    );
  }
}

typedef Transfer = ({Payee payee, int paise, Recipient recipient});

class ReviewPage extends StatefulWidget {
  const ReviewPage({super.key, this.voice = false, this.transfer});
  final bool voice;
  final Transfer? transfer;

  @override
  State<ReviewPage> createState() => _ReviewPageState();
}

class _ReviewPageState extends State<ReviewPage> with WidgetsBindingObserver {
  bool opened = false;
  bool busy = false;
  bool confirmed = false;
  String? message;
  Connection? connection;
  Channel? selected;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    refresh();
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) refresh();
  }

  List<Channel> choices(Connection state) => state.choices(
    widget.transfer?.payee,
    voice: widget.voice,
    confirmed: confirmed,
  );

  Future<void> refresh() async {
    if (busy || opened) return;
    setState(() {
      busy = true;
      confirmed = false;
      message = null;
    });
    final current = await Connection.check();
    if (!mounted) return;
    setState(() {
      connection = current;
      final options = choices(current);
      if (!options.contains(selected)) selected = options.firstOrNull;
      busy = false;
    });
  }

  Future<bool> stillAvailable(Channel target) async {
    final current = await Connection.check();
    if (!mounted || ModalRoute.of(context)?.isCurrent != true) return false;
    connection = current;
    if (current.service != Service.unknown) confirmed = false;
    final options = choices(current);
    if (options.contains(target)) return true;
    selected = options.firstOrNull;
    message =
        'Your connection changed. Nothing was sent. Review the options again.';
    return false;
  }

  Future<void> dispatch({bool direct = false}) async {
    final target = selected;
    if (busy || opened || target == null) return;
    setState(() {
      busy = true;
      message = null;
    });
    try {
      if (!await stillAvailable(target)) return;
      if (target == Channel.upi) {
        await handOff(widget.transfer!);
      } else if (direct) {
        final voice = target == Channel.voice;
        final state = await phone.invokeMethod<String>(
          voice ? 'startVoice' : 'startMenu',
        );
        switch (state) {
          case 'granted':
            message = voice
                ? 'Phone permission enabled. Tap Call PNB again to place the call.'
                : 'Phone permission enabled. Tap Start *99# again to request the bank menu.';
          case 'denied':
            message =
                'Phone permission is off. You can still use the dialer below.';
          default:
            opened = true;
        }
      } else {
        await phone.invokeMethod<void>(
          target == Channel.voice ? 'voice' : 'menu',
        );
        opened = true;
      }
    } on PlatformException catch (error) {
      if (target == Channel.upi) {
        message = error.code == 'offline'
            ? 'Internet is unavailable. Check your connection again.'
            : 'Could not open a UPI app. Check your bank history before trying another method.';
      } else if (error.code == 'signal') {
        message =
            'Check mobile service on your bank-linked SIM, then refresh. Nothing was sent.';
      } else {
        message = direct
            ? 'Direct start unavailable. You can use the dialer below.'
            : 'Dialer unavailable. Enter ${target == Channel.voice ? "9188 123 123" : "*99#"} manually on a supported phone.';
      }
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  Future<void> handOff(Transfer transfer) async {
    final payee = transfer.payee;
    final apps = await routes.invokeMapMethod<String, String>('apps', {
      'manual': payee.mobile,
    });
    if (!mounted || ModalRoute.of(context)?.isCurrent != true) return;
    if (apps == null || apps.isEmpty) {
      message =
          'No compatible UPI app found. Nothing was sent. Use your bank’s app or try an available phone option.';
      return;
    }
    final package = await chooseApp(context, apps);
    if (package == null || !await stillAvailable(Channel.upi)) return;
    await routes.invokeMethod<void>('open', {
      'package': package,
      'manual': payee.mobile,
      if (!payee.mobile) ...{
        'id': payee.id,
        'paise': transfer.paise,
        'label': payee.label,
        'category': payee.category,
      },
    });
    opened = true;
  }

  Future<void> copyId(String id) async {
    try {
      await Clipboard.setData(ClipboardData(text: id));
      if (mounted) notify('Recipient copied. Check it again after pasting.');
    } on PlatformException {
      if (mounted) notify('Copy unavailable. Enter the details by hand.');
    }
  }

  void notify(String text) {
    ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(text)));
  }

  @override
  Widget build(BuildContext context) {
    final transfer = widget.transfer;
    final voice = selected == Channel.voice;
    final isVoiceGuide = widget.voice && transfer == null;
    final destination = (voice || isVoiceGuide) ? '9188 123 123' : '*99#';
    return PageFrame(
      key: ValueKey(opened),
      title: isVoiceGuide
          ? 'UPI 123PAY'
          : transfer == null
          ? 'Use *99#'
          : 'Review transfer',
      children: [
        if (opened) ...[
          const Note(
            'Status unknown. This app cannot see your bank result. Check your bank history and confirm receipt before trying again.',
            warning: true,
          ),
          const SizedBox(height: 18),
        ],
        if (transfer != null)
          Panel(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  transfer.recipient == Recipient.person
                      ? 'PERSONAL TRANSFER'
                      : 'MERCHANT TRANSFER',
                  style: type(11, color: muted, weight: 800, spacing: 1.1),
                ),
                const SizedBox(height: 4),
                Text(
                  '₹${rupees(transfer.paise)}',
                  style: type(34, weight: 800),
                ),
                const SizedBox(height: 4),
                Row(
                  children: [
                    Expanded(
                      child: Text(
                        transfer.payee.id,
                        style: type(17, weight: 800),
                      ),
                    ),
                    if (!opened)
                      IconButton.outlined(
                        onPressed: () => copyId(transfer.payee.id),
                        tooltip: 'Copy ${transfer.payee.addressType}',
                        icon: const Icon(Icons.copy_rounded, size: 20),
                      ),
                  ],
                ),
                if (transfer.payee.label != null)
                  Text(
                    'Unverified label · ${transfer.payee.label}',
                    style: type(13, color: muted),
                  ),
              ],
            ),
          )
        else
          Panel(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  isVoiceGuide ? 'PUNJAB NATIONAL BANK' : 'USSD BANKING',
                  style: type(12, weight: 800, spacing: 1, color: muted),
                ),
                Text(destination, style: type(30, weight: 800)),
                Text(
                  isVoiceGuide
                      ? 'For transfers to a mobile number. Check this number on PNB’s official UPI 123PAY page before calling.'
                      : 'Use the interactive menu with your bank-linked SIM and a mobile signal. No internet needed.',
                  style: type(14, color: muted, height: 1.5),
                ),
                if (isVoiceGuide)
                  Padding(
                    padding: const EdgeInsets.only(top: 8),
                    child: SelectableText(
                      'https://pnb.bank.in/UPI-One-Two-Three-Pay.html',
                      style: type(13, color: forest),
                    ),
                  ),
              ],
            ),
          ),
        const SizedBox(height: 16),
        if (!opened) ...[
          if (connection == null)
            const LinearProgressIndicator()
          else ...[
            Row(
              children: [
                Icon(
                  connection!.online
                      ? Icons.wifi_rounded
                      : connection!.service == Service.available
                      ? Icons.signal_cellular_alt_rounded
                      : Icons.signal_cellular_off_rounded,
                  color: forest,
                  size: 21,
                ),
                const SizedBox(width: 8),
                Expanded(
                  child: Text(
                    connection!.description,
                    style: type(16, weight: 800),
                  ),
                ),
                IconButton(
                  tooltip: 'Check connection again',
                  onPressed: busy ? null : refresh,
                  icon: const Icon(Icons.refresh_rounded, color: forest),
                ),
              ],
            ),
            if (connection!.service == Service.unknown && !confirmed)
              TextButton(
                onPressed: busy
                    ? null
                    : () => setState(() {
                        confirmed = true;
                        selected ??= choices(connection!).firstOrNull;
                      }),
                child: const Text('My bank-linked SIM has signal'),
              ),
            if (choices(connection!).length > 1) ...[
              Wrap(
                spacing: 8,
                children: [
                  for (final item in choices(connection!))
                    ChoiceChip(
                      label: Text(item.label),
                      selected: selected == item,
                      showCheckmark: false,
                      selectedColor: lime,
                      labelStyle: type(14, weight: 800, color: forest),
                      onSelected: busy
                          ? null
                          : (_) => setState(() {
                              selected = item;
                              message = null;
                            }),
                    ),
                ],
              ),
              const SizedBox(height: 14),
            ],
            if (selected == null) ...[
              const SizedBox(height: 8),
              Note(
                transfer == null
                    ? 'This bank service needs mobile coverage. Check the signal on your bank-linked SIM and refresh.'
                    : 'Transfer blocked. Connect to the internet or restore mobile service on your bank-linked SIM. Nothing was sent or queued.',
                warning: true,
              ),
            ],
          ],
          if (message != null) ...[
            const SizedBox(height: 10),
            Note(message!, warning: true),
          ],
          const SizedBox(height: 14),
        ],
        if (!opened && selected == Channel.upi && transfer != null) ...[
          Text(
            transfer.payee.mobile
                ? 'Enter the number in your app'
                : 'Finish in your UPI app',
            style: type(18, weight: 800),
          ),
          const SizedBox(height: 8),
          Text(
            transfer.payee.mobile
                ? 'We’ll only open the app. Enter the mobile number and amount there. Check the bank’s recipient name before approving.'
                : 'We’ll share the UPI ID, amount and any QR name or category with your chosen app. Verify the name and amount there. Some apps may decline direct transfers.',
            style: type(15, height: 1.55),
          ),
          const SizedBox(height: 18),
          ActionButton(
            'Choose UPI app',
            busy ? null : () => dispatch(),
            icon: Icons.open_in_new_rounded,
          ),
        ],
        if (!opened && (selected == Channel.menu || voice)) ...[
          Text(
            voice ? 'On the call' : 'In the phone menu',
            style: type(18, weight: 800),
          ),
          const SizedBox(height: 14),
          if (voice) ...[
            if (transfer != null) ...[
              const Note(
                'PNB voice service. Verify 9188 123 123 at pnb.bank.in/UPI-One-Two-Three-Pay.html before calling.',
              ),
              const SizedBox(height: 14),
            ],
            const Steps([
              'Call from the number linked to your bank. Follow PNB’s automated prompts to select a bank and register if needed.',
              'Choose a transfer to a mobile number. Enter the recipient’s number and amount when prompted.',
              'Verify the name and amount before approving. Never say your PIN aloud or share it with a caller.',
            ]),
          ] else
            Steps([
              'Use your bank-linked SIM. On dual SIM phones, check the default for calls.',
              if (transfer != null)
                'Choose Send Money → ${transfer.payee.addressType}. Enter the details above and ₹${rupees(transfer.paise)} manually.'
              else
                'Choose Send Money. Select the recipient type, then enter their details and the amount.',
              'Check the bank’s recipient name and amount. If either is missing or wrong, cancel. Enter your PIN only in the official menu.',
            ]),
          Text(
            voice
                ? 'Phone permission starts a real call to PNB. Android may show its call screen. Call charges may apply.'
                : 'Phone permission starts *99# directly. Android may show its Phone app.',
            style: type(13, color: muted, height: 1.5),
          ),
          const SizedBox(height: 16),
          ActionButton(
            voice ? 'Call PNB · $destination' : 'Start *99#',
            busy ? null : () => dispatch(direct: true),
            icon: voice ? Icons.phone_in_talk_outlined : Icons.dialpad_rounded,
          ),
          const SizedBox(height: 4),
          TextButton(
            onPressed: busy ? null : () => dispatch(),
            child: Text(
              voice ? 'Open dialer · $destination' : 'Use dialer instead',
            ),
          ),
        ],
        if (opened)
          ActionButton(
            'Back to home',
            () => Navigator.popUntil(context, (route) => route.isFirst),
          ),
      ],
    );
  }
}

class HelpPage extends StatelessWidget {
  const HelpPage({super.key});
  @override
  Widget build(BuildContext context) => PageFrame(
    title: 'How it works',
    children: [
      const Note(
        'SignalPay prepares a transfer. Your UPI app or bank handles authorisation. SignalPay cannot verify an account or confirm payment.',
      ),
      const SizedBox(height: 20),
      for (final (title, body) in [
        (
          'What do I need?',
          'Online, choose a trusted UPI app. Without data, use a bank-linked SIM with mobile coverage. Your bank and operator must support *99# or the voice service. You may need to register first.',
        ),
        (
          'Why request phone permission?',
          'With permission, Start *99# requests the bank menu and Call PNB calls the published 123PAY number. You can use the dialer without granting permission. Android controls the menu and call screen. You enter the details and approve in the bank’s flow.',
        ),
        (
          'How do I pay a person?',
          'Scan their personal QR or enter their UPI ID or UPI-linked mobile number. The bank must support that option. To receive, Show my QR creates a code from your details on this phone. Verify your account before sharing it.',
        ),
        (
          'Which QRs work?',
          'Use a simple UPI QR from a shop that accepts direct transfers. The app reads an ID locally. For an order, invoice, signed or time-limited QR, use your regular UPI app when connected.',
        ),
        (
          'What if I lose both signal and internet?',
          'You can still prepare the payment or share an address. A transfer needs a connection. SignalPay never holds a balance or queues a payment.',
        ),
        (
          'What if the menu fails?',
          'If the UPI ID option is missing or your bank does not accept the ID, stop. Ask the shop about another payment method. Never guess a phone number from a UPI ID.',
        ),
        (
          'Did the payment go through?',
          'Check your bank history and ask the recipient to confirm. If the status is unclear, contact the bank before trying again.',
        ),
        (
          'What stays on the phone?',
          'For online UPI IDs, the selected app gets the address, amount and any QR name or category. For mobile numbers, enter details yourself. No history is saved here. Copying a UPI ID puts it on your system clipboard. Dialled numbers may appear in your call history. This guide never asks for a PIN or an OTP.',
        ),
      ]) ...[
        Text(title, style: type(17, weight: 800)),
        const SizedBox(height: 6),
        Text(body, style: type(15, color: muted, height: 1.55)),
        const SizedBox(height: 18),
      ],
      TextButton(
        onPressed: () =>
            showLicensePage(context: context, applicationName: 'SignalPay'),
        child: const Text('Open source licences'),
      ),
    ],
  );
}
