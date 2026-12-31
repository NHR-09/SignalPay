use super::*;

#[test]
fn exact_paise_and_limits() {
    for (s, n) in [
        ("0.01", 1),
        ("12.3", 1230),
        ("100", 10000),
        ("5000.00", 500000),
    ] {
        assert_eq!(paise(s), Ok(n));
    }
    for s in [
        "",
        "1 ",
        "0",
        "1.",
        ".5",
        "-1",
        "1e2",
        "12.345",
        "1,000",
        "5000.01",
        "999999999999",
    ] {
        assert!(paise(s).is_err(), "{s}");
    }
}

#[test]
fn contact_formatting_preserves_mobile_identity() {
    assert_eq!(
        phone("(+91)\u{a0}90000\u{202f}00001").unwrap(),
        "9000000001"
    );
    assert!(phone("+91 90000-00001 ext 6").is_err());
    assert!(phone("+91 90000-00001;123#").is_err());
}

#[test]
fn address_types_are_distinct() {
    assert_eq!(phone("+91 90000-00001").unwrap(), "9000000001");
    for n in [
        "*99#",
        "12345",
        "9000000000,12",
        "9000000000;12",
        "9000000000#",
        "9000000000@bank",
        "+1 9000000000",
    ] {
        assert!(phone(n).is_err());
    }
    assert!(parse("9000000000", false).is_err());
    assert!(parse("9000000000@bank", true).is_err());
    assert!(parse("9000000000@bank", false).is_ok());
    for s in [
        "a@EXAMPLE",
        "a@@b",
        "@upi",
        "tel:911",
        "upi://mandate?pa=a@bank",
        "a@bank\n",
        "https://bad.test",
        "upi://pay@evil?pa=a@bank",
    ] {
        assert!(parse(s, false).is_err(), "{s}");
    }
}

#[test]
fn merchant_fields_and_amount_remain_intact() {
    assert_eq!(
        parse(
            "UPI://PAY?pa=A%40bank&pn=Tea+%26+Co&cu=inr&mc=5812&am=12.30&mode=02",
            true
        )
        .unwrap(),
        "A@bank\nTea & Co\n5812\n1230"
    );
    let request = link("A@bank", "Tea + Co & Shop", "5812", "12.3", false).unwrap();
    assert_eq!(
        request,
        "upi://pay?pa=A%40bank&pn=Tea%20%2B%20Co%20%26%20Shop&mc=5812&cu=INR&am=12.30"
    );
    assert_eq!(
        parse(&request, true).unwrap(),
        "A@bank\nTea + Co & Shop\n5812\n1230"
    );
}

#[test]
fn reject_ambiguous_or_unsupported_qrs() {
    for extra in [
        "tr=order",
        "tn=note",
        "url=https://x",
        "am=1.234",
        "mc=123",
        "cu=USD",
        "sign=abc",
        "purpose=02",
        "mode=03",
        "PA=x@bank",
        "am=3&AM=4",
        "p%61=two@bank",
        "pn=%FF",
        "pn=%0a",
        "pn=%",
        "pn=%E2%80%AE",
        "pn=a#fragment",
        "pn=bad\\stuff",
        "unknown=value",
    ] {
        assert!(
            parse(&format!("upi://pay?pa=shop@bank&{extra}"), true).is_err(),
            "{extra}"
        );
    }
    for input in [
        "upi://pay?pa=anita%40example",
        "upi://pay?pa=user@bank%00",
        "upi://pay?pa=foo%2540bar",
        "upi://pay?pa=a@bank%26tr=order",
    ] {
        assert!(parse(input, true).is_err());
    }
}

#[test]
fn personal_qr_roundtrip_and_bounds() {
    let uri = link("anita@bank", "Anita + कुमार", "", "0.01", true).unwrap();
    assert_eq!(parse(&uri, true).unwrap(), "anita@bank\nAnita + कुमार\n\n1");
    assert!(link("anita@example", "Anita", "", "", true).is_err());
    assert!(link("anita@bank", "", "", "", true).is_err());
    assert!(link("a@bank", "A", "12&tr=order", "5", false).is_err());
    assert!(link("a@bank", "A", "", "", false).is_err());
    assert!(parse(&"x".repeat(2049), false).is_err());
}

#[test]
fn malformed_unicode_does_not_panic() {
    for prefix in 0..20 {
        for tail in ["₹", "é", "👩", "%ab", "\0", "%2"] {
            let _ = parse(&format!("{}{tail}", "x".repeat(prefix)), true);
        }
    }
}
