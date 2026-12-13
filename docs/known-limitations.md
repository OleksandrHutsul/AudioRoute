# Known limitations

- No verified cross-application microphone control. PUBG plus AudioRoute has not been measured. Initial ADB snapshots are independent of this build.
- The system can withdraw mode, silence capture, restrict processing or change routes. Identical route changes and ownership transfers may be invisible. A session is not an assurance of continuous SCO. Android may dismiss a notification or stop the process.
- Bluetooth profile connections are adapter-wide. No negotiated codec, per-app playback, latency or microphone quality is inferred. Some ports appear only during an active profile. Display names can collide.
- Capture requests 48 kHz mono PCM16 VOICE_COMMUNICATION. Hardware conversion is possible. No local recording replay. History is session-process scoped. No remote telemetry.
- The PowerShell parser is conservative. Raw snapshots may contain package names and identifiers. Review before sharing. ADB must be independently authorized.
- Debug build only. Physical installation, One UI, headphones, quality, battery, call transitions, Play acceptance and distribution signing remain pending.
