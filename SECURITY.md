# Security Policy — Orb

Orb is a high-privilege Android agent (Accessibility Service + Overlay + optional internet).  
Treat it with the same care you would give a remote-control tool for your phone.

## Threat Model (summary)

With Accessibility enabled, Orb can:

- Read screen content of other apps
- Perform taps, scrolls, text input
- Read notifications
- Call external LLMs (if you configure keys)

All dangerous capabilities are gated behind:

1. **Feature gates** (individual on/off + risk level + biometric for HIGH/CRITICAL)
2. **App access policies** (FULL / READ_ONLY / BLOCKED / CUSTOM per package)
3. **Content sanitizer** (redacts credentials, PII, financial data, injection attempts)
4. **Voice lock** (optional — only responds to enrolled voice)
5. **Explicit user confirmation** for high-risk actions

## How the gates work

- HIGH / CRITICAL capability features (screen read, tap, vault, files, shell...) need a **biometric session**: the user authenticates, and the capability works for 2 minutes. The session lives in memory only.
- **Protective** features (local-only, WebSocket TLS/auth, payment detection) work without biometric, but switching them **off** needs biometric.
- Raising an app's access level needs biometric; lowering it does not.
- Unknown apps are READ_ONLY. If the foreground app cannot be determined, actions are refused.
- If the sanitizer detects an attack in screen text, every action tool needs your explicit confirmation for the rest of that request.
- Self-update: HTTPS, the configured GitHub repo only, mandatory SHA-256, signature pre-check, and the Android installer still asks you.
- Cloud models never receive credentials, card/bank numbers or seed phrases (egress sanitizer), and API keys are stored in Keystore-backed encrypted preferences. Plain HTTP is allowed only for localhost / the emulator host.

## Known Limitations (v1)

- The Android layer was written without a device test pass; test on a spare phone first.
- Voice lock and voice I/O are not implemented.

- Prompt injection from screen content is an inherent risk of any screen-reading agent. The sanitizer mitigates common patterns but cannot eliminate the risk completely.
- Self-modification is limited to dynamic skills + code generation that requires a rebuild (GitHub Actions). Full in-place binary rewriting is not supported on stock Android.
- Voice verification accuracy depends on the on-device model / implementation quality.

## Reporting

If you find a vulnerability that bypasses the gates or leaks secrets, please report it privately.

## Defaults

- Most high-risk features start **OFF**
- Banking / payment / crypto apps default to **BLOCKED**
- Local-only mode is available
- Uncensored mode is an explicit toggle (default off)

You are responsible for the actions Orb performs under your configuration.
