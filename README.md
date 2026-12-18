# ⚡ KIX Pocket POS

[Português](README.pt-BR.md)

Native Android point-of-sale terminal for receiving **Bitcoin Lightning**
payments — the pocket sibling of
[KIX-WEB-POS](https://github.com/Hexarcs/KIX-WEB-POS) and the ESP32
baremetal POS. Single purpose, no store, no cart, no fiat.

## Install via F-Droid (Hexarcs repository)

KIX Pocket POS is distributed through the official Hexarcs F-Droid
repository. In the F-Droid app: **Settings → Repositories → +** and add:

```
https://hexarcs.com.br/static/fdroid/repo?fingerprint=C59E6743600F147C3F9816CEBAA807BD883FB32B0A9E31FED82B22C90B991D6E
```

Then search for "KIX Pocket POS" and install. Updates arrive through
F-Droid like any other app.

## How it works

1. The operator types an amount in satoshis on the big keypad.
2. The app requests a Lightning invoice from your **LNbits** instance.
3. QR code + copyable BOLT11 are shown with an expiry countdown.
4. The app polls LNbits every 3 seconds until payment is confirmed,
   then shows a big **PAID** screen.

Polling tolerates connection drops ("no connection, retrying…"), which
matters on flaky networks.

## Configuration

Tap the gear icon and set:

- **LNbits API URL** — base URL or full `/api/v1/payments` endpoint
  (the app normalizes it).
- **API key** — use an **Invoice/read** key, never the Admin key.
  The key is typed on the device and stored only there; no key ships
  in the APK.

Use **Test connection** to validate without creating an invoice.
Without configuration the main screen shows a warning and invoice
creation is disabled.

## Build

Pure Java, zero third-party dependencies (the QR encoder is vendored
in `QrEncoder.java`). Open in Android Studio or build with Gradle:

```bash
./gradlew assembleDebug
```

## Security notes / limitations

- The API key is stored in plain `SharedPreferences` — another reason
  to use an Invoice/read key only.
- Cleartext HTTP is allowed so a local LNbits can be used; prefer
  HTTPS or a VPN (e.g. Tailscale) in production.
- Amounts are integer satoshis only; no fiat conversion.
- No operator login: anyone holding the unlocked phone can create
  invoices (they cannot spend funds with an Invoice/read key).

## License

MIT — see [LICENSE](LICENSE). Hexarcs Global KIX — open-source enterprise infrastructure.
