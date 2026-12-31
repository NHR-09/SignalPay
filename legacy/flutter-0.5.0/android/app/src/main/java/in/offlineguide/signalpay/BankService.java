package in.offlineguide.signalpay;

/** The only two destinations accessible to either the dialer or Telecom. */
enum BankService {
    MENU("*99#"), VOICE("9188123123");

    final String number;

    BankService(String number) {
        this.number = number;
    }

    static BankService forRequest(String method, Object arguments) {
        if (arguments != null) throw new IllegalArgumentException();
        switch (method) {
            case "menu":
            case "startMenu":
                return MENU;
            case "voice":
            case "startVoice":
                return VOICE;
            default:
                throw new IllegalArgumentException();
        }
    }
}
