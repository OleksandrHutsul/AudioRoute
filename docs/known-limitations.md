# Known limitations

- No verified cross-application microphone control. PUBG plus AudioRoute has not been measured. Initial ADB snapshots are independent of this build.
- The system can withdraw mode, silence capture, restrict processing or change routes. Identical route changes and ownership transfers may be invisible. A session is not an assurance of continuous SCO. Android may dismiss a notification or stop the process.
- Bluetooth profile connections are adapter-wide. No negotiated codec, per-app playback, latency or microphone quality is inferred. Some ports appear only during an active profile. Display names can collide.
- The separate foreground test requests 48 kHz mono PCM16 VOICE_COMMUNICATION. Hardware conversion is possible. The foreground meter has no replay. Protocol Lab offers a separate consent-gated three-second replay. History is session-process scoped. No remote telemetry.
- The PowerShell parser is conservative. Raw snapshots may contain package names and identifiers. Review before sharing. ADB must be independently authorized.
- Debug build only. Physical installation, One UI, headphones, quality, battery, call transitions, Play acceptance and distribution signing remain pending.
- A silent stream may be ignored, delayed or suspended. Frame advancement is a local observation. It does not prove priority or headset transport. Playback may change audio quality even without audio focus.
- Recording assistance can silence other applications or be silenced. Do not use it as an everyday setting. It continues when minimized and can resume after automatic Bluetooth reconnection until stopped. App process death loses in-memory events.
- Mode ownership and competing client identity are inaccessible to ordinary apps. The interval heuristic cannot distinguish all owners. UI duration measures the session including waiting, so check the event sequence for uninterrupted selection.
- The Lab build has a separate package, UID, settings and debug signer. Stop the previous build before testing. Silent playback and foreground special-use eligibility require review before distribution.

## Phase 11

No independent hardware validation for this build. A2DP can be suspended during SCO. LC3, stereo over the air, group activity and another UID's input cannot be asserted from app PCM. An adapter, a GATT result or Auracast support does not prove a duplex transport. Device names can collide, GATT may return cached data and platform policy can reroute audio between observations. Lab tests require a visible Activity. AudioRoute does not play game audio on its own track. Current radio codec is marked unknown in-app. The external parser reports configuration evidence, not confirmed negotiation. No Shizuku integration or system setting mutation. See advanced-access.md.
