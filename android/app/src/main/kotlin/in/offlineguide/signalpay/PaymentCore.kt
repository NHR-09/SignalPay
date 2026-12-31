package `in`.offlineguide.signalpay

enum class Kind { PERSON, MERCHANT }
enum class Route(val label: String) { UPI("UPI app"), MENU("*99#"), VOICE("123PAY") }
enum class Service { AVAILABLE, NONE, UNKNOWN }

data class Connection(val online: Boolean, val service: Service) {
    fun options(payee: Payee?, shortcut: Route?, confirmed: Boolean): List<Route> {
        val signal = service == Service.AVAILABLE || (service == Service.UNKNOWN && confirmed)
        if (shortcut != null) return listOfNotNull(shortcut.takeIf {
            signal && (it == Route.MENU || it == Route.VOICE && payee?.mobile != false)
        })
        if (payee == null) return emptyList()
        return buildList {
            if (online) add(Route.UPI)
            if (signal) add(Route.MENU)
            if (signal && payee.mobile) add(Route.VOICE)
        }
    }
}

// Only literal service destinations are ever passed to Android Telecom.
enum class BankService(val number: String) {
    MENU("*99#"), SEND("*99*1#"), HISTORY("*99*6#"), VOICE("9188123123");
    companion object {
        fun forRoute(route: Route, sendMoney: Boolean = false) = when (route) {
            Route.MENU -> if (sendMoney) SEND else MENU
            Route.VOICE -> VOICE
            Route.UPI -> throw IllegalArgumentException("Choose a UPI app.")
        }
    }
}

data class Payee(
    val id: String, val name: String = "", val category: String = "",
    val fixed: Int? = null, val kind: Kind? = null, val mobile: Boolean = false
) {
    val addressType get() = if (mobile) "Mobile number" else "UPI ID"
}

data class Transfer(val payee: Payee, val paise: Int, val kind: Kind) {
    init {
        require(paise in 1..500000 && (payee.fixed == null || payee.fixed == paise))
        require(payee.kind == null || payee.kind == kind)
        require(!payee.mobile || kind == Kind.PERSON)
    }
}

fun rupees(paise: Int): String {
    val whole = paise / 100
    val fraction = paise % 100
    return if (fraction == 0) whole.toString() else "$whole.${fraction.toString().padStart(2, '0')}"
}

object PaymentCore {
    init { System.loadLibrary("signalpay") }

    private external fun execute(op: Int, input: String, name: String, mc: String, amount: String): String

    fun parse(raw: String, scanned: Boolean = false, kind: Kind? = null): Payee {
        require(raw.length <= 2048) { "This payment link is too long." }
        val fields = execute(if (scanned) 2 else 1, raw, "", "", "").split('\n')
        require(fields.size == 4)
        val category = fields[2]
        val inferred = if (category.isNotEmpty() && category != "0000") Kind.MERCHANT else kind
        return Payee(fields[0], fields[1], category, fields[3].takeIf { it.isNotEmpty() }?.toInt(), inferred)
    }

    fun mobile(raw: String) =
        Payee(execute(3, raw, "", "", ""), kind = Kind.PERSON, mobile = true)

    fun paise(input: String) = execute(4, input, "", "", "").toInt()

    fun receive(id: String, name: String, amount: String) = execute(5, id, name, "", amount)

    fun payment(transfer: Transfer): String {
        val payee = transfer.payee
        require(!payee.mobile) { "Enter mobile numbers in your UPI app." }
        return execute(6, payee.id, payee.name, payee.category, rupees(transfer.paise))
    }
}
