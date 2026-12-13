# 0.3.0 · Phase 11

- Added protocol and port selection, profile inspection, optional GATT discovery and device-name presets.
- Added L/R, alternating stereo, sweep, silent switch and stability, local replay and duplex tests.
- Kept service-owned Playback assistance. Separated requested, selected and measured routes and added game UID evidence to ADB reports.
- Reorganized Dashboard, Protocol Lab, Routing and Diagnostics. Added the optional protocol debug package.

# 0.2.0 · Phase 10

- Preserved Passive as the default. Added explicit zero-PCM Playback and consent-gated Recording alternatives. Both use a service-owned stream, cancellable nonblocking I/O, mono PCM16 and a supported 48, 44.1 or 16 kHz rate.
- Added per-strategy service types, visible capture state, Stop notification and service destruction cleanup. The separate Activity test still stops on navigation or backgrounding.
- Added a 900 ms grace period for asynchronous divergence after initial success. A disappeared device bypasses the grace period. Retained the original five-second acquisition limit. Only Automatic can wait for a real reconnection.
- Differentiated suspected inactivity, other mode loss, changed endpoint, initialization error, permission denial, unsupported configuration, service destruction and user Stop. Preserved last session ID, endpoint category, elapsed time, last verified selection and interruption.
- Added configuration callbacks, stream start/stop, ten-second samples, routing request and cleanup events to JSON and text. Playback samples include track session, frame count and underruns. Capture reports silencing when available. External UID identity requires ADB.
- Added time-based PowerShell collection and a device protocol. Updated UI screenshots use host rendering.
- Added optional -Plab build for side-by-side installation with a differently signed baseline. No release keys, raw logs or APK files in source control.
