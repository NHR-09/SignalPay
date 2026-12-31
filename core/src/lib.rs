//! Pure validation and canonical payment links shared by every Android entry point.
use jni::objects::{JObject, JString};
use jni::sys::{jint, jstring};
use jni::JNIEnv;
use std::collections::BTreeMap;
use std::fmt::Write;

type Check<T> = Result<T, &'static str>;
const INVALID: &str = "Use a valid UPI ID or a simple upi://pay link.";
const ORDER: &str =
    "This code contains extra payment instructions. Use the merchant's connected checkout.";
const AMOUNT: &str = "Enter ₹0.01 to ₹5,000 with up to two decimal places.";
const NAME: &str = "Check the name registered with your bank.";

fn printable(s: &str) -> bool {
    !s.chars().any(|c| {
        c.is_control()
            || matches!(c,
        '\u{061c}' | '\u{200b}'..='\u{200f}' | '\u{2028}'..='\u{202e}' |
        '\u{2060}'..='\u{206f}' | '\u{feff}' | '\u{fffd}')
    })
}

fn digits(s: &str) -> bool {
    !s.is_empty() && s.bytes().all(|c| c.is_ascii_digit())
}

fn paise(s: &str) -> Check<u32> {
    let (whole, decimal) = match s.split_once('.') {
        None => (s, 0),
        Some((a, b)) if digits(b) && b.len() <= 2 => {
            let fraction = b.parse::<u32>().map_err(|_| AMOUNT)?;
            (
                a,
                if b.len() == 1 {
                    fraction * 10
                } else {
                    fraction
                },
            )
        }
        _ => return Err(AMOUNT),
    };
    if !digits(whole) || whole.len() > 7 {
        return Err(AMOUNT);
    }
    let value = whole.parse::<u32>().map_err(|_| AMOUNT)? * 100 + decimal;
    if !(1..=500_000).contains(&value) {
        return Err(AMOUNT);
    }
    Ok(value)
}

fn phone(value: &str) -> Check<String> {
    // Contact pickers may return formatted numbers. Preserve all dial instructions
    // (pauses, waits, #, *) so the digit-only check below rejects them.
    let s = value
        .trim()
        .replace([' ', '-', '(', ')', '\u{00a0}', '\u{202f}'], "");
    let n = s.strip_prefix("+91").unwrap_or(&s);
    if n.len() != 10 || !digits(n) || !(b'6'..=b'9').contains(&n.as_bytes()[0]) {
        return Err("Enter a 10-digit Indian mobile number.");
    }
    Ok(n.to_owned())
}

fn id(value: &str) -> Check<&str> {
    let (user, bank) = value.split_once('@').ok_or(INVALID)?;
    if !(1..=64).contains(&user.len())
        || !(2..=64).contains(&bank.len())
        || !user.as_bytes()[0].is_ascii_alphanumeric()
        || !bank.as_bytes()[0].is_ascii_alphabetic()
        || !user
            .bytes()
            .all(|c| c.is_ascii_alphanumeric() || b"._-".contains(&c))
        || !bank
            .bytes()
            .all(|c| c.is_ascii_alphanumeric() || b".-".contains(&c))
        || bank.eq_ignore_ascii_case("example")
    {
        return Err(INVALID);
    }
    Ok(value)
}

fn decode(component: &str) -> Check<String> {
    let mut data = Vec::with_capacity(component.len());
    let mut bytes = component.bytes();
    while let Some(c) = bytes.next() {
        data.push(match c {
            b'+' => b' ',
            b'%' => {
                let mut nibble = || {
                    bytes
                        .next()
                        .and_then(|b| (b as char).to_digit(16))
                        .ok_or(INVALID)
                };
                (nibble()? * 16 + nibble()?) as u8
            }
            _ => c,
        });
    }
    let out = String::from_utf8(data).map_err(|_| INVALID)?;
    if !printable(&out) {
        return Err(INVALID);
    }
    Ok(out)
}

fn encode(component: &str) -> String {
    let mut out = String::new();
    for byte in component.bytes() {
        if byte.is_ascii_alphanumeric() || b"-_.~".contains(&byte) {
            out.push(byte as char);
        } else {
            let _ = write!(out, "%{byte:02X}");
        }
    }
    out
}

fn category(s: &str) -> Check<&str> {
    if s.is_empty() || (s.len() == 4 && digits(s)) {
        Ok(s)
    } else {
        Err(INVALID)
    }
}

// Only approved fields cross the boundary. None can contain a newline.
fn parse(raw: &str, scanned: bool) -> Check<String> {
    if raw.encode_utf16().count() > 2048 || !printable(raw) {
        return Err(INVALID);
    }
    let s = raw.trim();
    if !scanned && id(s).is_ok() {
        return Ok(format!("{s}\n\n\n"));
    }
    if !s
        .get(..10)
        .is_some_and(|x| x.eq_ignore_ascii_case("upi://pay?"))
        || s.contains(['#', '\\'])
    {
        return Err(INVALID);
    }
    let mut fields = BTreeMap::new();
    for pair in s[10..].split('&').filter(|p| !p.is_empty()) {
        let (key, value) = pair.split_once('=').ok_or(INVALID)?;
        if key.is_empty() || !key.bytes().all(|b| b.is_ascii_alphanumeric()) {
            return Err(INVALID);
        }
        let key = key.to_ascii_lowercase();
        let value = decode(value)?;
        if !value.is_empty()
            && !matches!(
                key.as_str(),
                "pa" | "pn"
                    | "mc"
                    | "am"
                    | "cu"
                    | "mode"
                    | "purpose"
                    | "orgid"
                    | "ver"
                    | "qrmedium"
                    | "pincode"
            )
        {
            return Err(ORDER);
        }
        if fields.insert(key, value).is_some() {
            return Err(INVALID);
        }
    }
    let get = |key: &str| fields.get(key).map_or("", String::as_str);
    if fields.contains_key("cu") && !get("cu").eq_ignore_ascii_case("INR") {
        return Err("Only Indian rupees (INR) are supported.");
    }
    if !matches!(get("purpose"), "" | "00") || !matches!(get("mode"), "" | "00" | "01" | "02") {
        return Err(ORDER);
    }
    let vpa = id(get("pa"))?;
    let name = get("pn").trim();
    if name.encode_utf16().count() > 80 {
        return Err(NAME);
    }
    let mc = category(get("mc"))?;
    let amount = match get("am") {
        "" => String::new(),
        raw => paise(raw)?.to_string(),
    };
    Ok(format!("{vpa}\n{name}\n{mc}\n{amount}"))
}

// Never forward the original QR, a callback URL, or a guessed mobile VPA.
fn link(address: &str, name: &str, mc: &str, amount: &str, receiving: bool) -> Check<String> {
    let vpa = id(if receiving { address.trim() } else { address })?;
    let mut result = format!("upi://pay?pa={}", encode(vpa));
    if !printable(name) || name.encode_utf16().count() > if receiving { 60 } else { 80 } {
        return Err(NAME);
    }
    if !name.trim().is_empty() {
        result.push_str("&pn=");
        result.push_str(&encode(name.trim()));
    } else if receiving {
        return Err(NAME);
    }
    if !mc.is_empty() {
        if receiving {
            return Err(INVALID);
        }
        result.push_str("&mc=");
        result.push_str(category(mc)?);
    }
    result.push_str("&cu=INR");
    if !receiving || !amount.is_empty() {
        let n = paise(amount)?;
        let _ = write!(result, "&am={}.{:02}", n / 100, n % 100);
    }
    Ok(result)
}

fn process(action: jint, input: &str, name: &str, mc: &str, amount: &str) -> Check<String> {
    match action {
        1 => parse(input, false),
        2 => parse(input, true),
        3 => phone(input),
        4 => paise(input).map(|n| n.to_string()),
        5 => link(input, name, mc, amount, true),
        6 => link(input, name, mc, amount, false),
        _ => Err(INVALID),
    }
}

#[no_mangle]
pub extern "system" fn Java_in_offlineguide_signalpay_PaymentCore_execute(
    mut env: JNIEnv,
    _object: JObject,
    action: jint,
    input: JString,
    name: JString,
    mc: JString,
    amount: JString,
) -> jstring {
    // Do not unwind through JNI. All failures abort this request.
    let parsed = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let mut read = |s: &JString| env.get_string(s).map(String::from).map_err(|_| INVALID);
        process(
            action,
            &read(&input)?,
            &read(&name)?,
            &read(&mc)?,
            &read(&amount)?,
        )
    }))
    .unwrap_or(Err(INVALID));
    match parsed {
        Ok(value) => env
            .new_string(value)
            .map_or(std::ptr::null_mut(), |v| v.into_raw()),
        Err(message) => {
            let _ = env.throw_new("java/lang/IllegalArgumentException", message);
            std::ptr::null_mut()
        }
    }
}

#[cfg(test)]
mod tests;
