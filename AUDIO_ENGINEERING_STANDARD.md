# AR CREATOR STUDIO — PERMANENT AUDIO ENGINEERING STANDARD

**Project Name:** AR Creator Studio  
**Application ID:** `com.alaminitbd.onecreatorsoft`  
**Firebase Project ID:** `onecreatorsoft`  
**Status:** Permanent Standard for All Future Audio Studio Development Phases  
**Standard Version:** 1.0.0  

---

## Primary Objective

Produce the cleanest practical, natural, and intelligible voice recordings supported by the connected microphone and Android host device. Prioritize natural, articulate vocal quality over aggressive, destructive digital signal processing.

---

## 1. Recording Quality & Hardware Input Standards

1. **Microphone Hardware Support**:
   - **BOYA BY-M1**: Explicit support via compatible 3.5mm TRRS headset microphone input (electret condenser impedance matching).
   - **Built-in Microphones**: Multi-mic arrays (handheld top/bottom mics) with proper acoustic echo cancellation and audio source configuration (`MediaRecorder.AudioSource.VOICE_RECOGNITION` or `MIC`).
   - **USB-C & USB Audio**: Direct USB Class-Compliant audio interfaces and digital USB-C microphones via Android USB Audio HAL.
   - **Wireless Microphone Systems**: Bluetooth SCO / BLE Audio or 2.4GHz USB-C receiver wireless lavaliers.

2. **Core Audio Engine Architecture**:
   - Strictly preserve and reuse `AudioRecordingEngine.kt`. Never recreate or instantiate competing or duplicate audio recording engines.
   - Genuine, uncompressed PCM 16-bit audio capture.
   - Prefer 48,000 Hz (48 kHz) sample rate when supported by device hardware HAL and audio routing.
   - Graceful verified fallback to 44,100 Hz (44.1 kHz) when 48 kHz is unsupported by the connected peripheral or platform.
   - Never advertise or claim 24-bit recording unless the hardware capture path, buffer, and AudioRecord format natively support and deliver 24-bit samples (`AudioFormat.ENCODING_PCM_24BIT_PACKED` or `FLOAT`).
   - Original uncompressed audio recordings must be preserved in lossless RIFF WAV format.

---

## 2. Real-Time Input Quality Monitoring

All microphone input pipelines must provide real-time, non-fabricated telemetry:

1. **RMS and Peak Metering**:
   - Calculate genuine Root-Mean-Square (RMS) amplitude and true peak values from incoming 16-bit PCM buffer windows.
   - Never fabricate, randomize, or simulate VU meter / dB values.
2. **Clipping & Overload Detection**:
   - Detect digital clipping when sample peaks reach or exceed -0.1 dBFS (±32760 in 16-bit PCM). Provide immediate visual clip indicators.
3. **Input Silence & Disconnect Detection**:
   - Monitor for continuous signal silence (< -60 dBFS) indicating disconnected line, unpowered lavalier battery, or hardware mute.
   - Monitor `AudioManager` routing events (`AudioDeviceCallback` / `ACTION_HEADSET_PLUG`) to detect physical disconnects mid-session.
4. **Hardware Route Verification**:
   - Verify actual active audio recording route (e.g. `AudioDeviceInfo.TYPE_WIRED_HEADSET`, `TYPE_USB_DEVICE`, `TYPE_BUILTIN_MIC`). Never claim external microphone connection based solely on `PackageManager.FEATURE_MICROPHONE`.
5. **Pre-Session Sound Check**:
   - Provide a 5-second recording test to verify gain, signal-to-noise ratio, and room acoustics before committing to long production takes.

---

## 3. Professional DSP (Digital Signal Processing) Standard

All DSP processors must provide genuine, configurable mathematical sample processing. Metadata-only or cosmetic effects are strictly prohibited.

1. **Noise Reduction**: Spectral subtraction or adaptive Wiener filtering for steady background hum and hiss.
2. **Noise Gate**: Configurable threshold (dB), attack (ms), hold (ms), and release (ms) to eliminate room ambiance during vocal pauses.
3. **Parametric EQ**: Multi-band equalizer (High-Pass / Low-Cut filter at 80Hz, semi-parametric vocal body, presence boost at 3-5 kHz, air shelf at 10 kHz).
4. **Compressor**: Feed-forward dynamic range compression with ratio (1:1 to 8:1), threshold, attack, release, and makeup gain.
5. **De-Esser**: Band-pass sidechain compressor targeting 5 kHz – 8 kHz sibilance frequencies.
6. **Limiter**: Fast-peak lookahead peak limiter with hard ceiling at -1.0 dBFS to prevent DAC inter-sample peaks.
7. **Reverb & Echo**: Clean convolution or algorithmic Schroeder-Moorer stereo reverb for studio spatial enhancement.
8. **Loudness Analysis & Normalization**: Integrated LUFS analysis conforming to EBU R128 / ITU-R BS.1770 standards (Podcast standard: -16 LUFS stereo / -19 LUFS mono).

---

## 4. Non-Destructive Workflow Architecture

1. **Lossless Master Preservation**:
   - Original recorded WAV master files must remain untouched in the project folder hierarchy (`files/projects/{projectId}/audio/`).
2. **Copy-on-Process**:
   - All DSP effects, trimming, normalization, and filters must be applied to playback copies or rendered export targets (`exports/`).
   - Original takes must never be destructively overwritten.
3. **A/B Comparison & Bypass**:
   - The user must always have an instantaneous single-tap "Bypass All Effects" toggle to audit processed audio against the raw recording.

---

## 5. Quality Assurance & Hardware Testing Protocol

Prior to claiming crystal-clear production quality, verification must be conducted across:
- **BOYA BY-M1** on a hardware 3.5mm TRRS jack with power switch in "Cameras / Smartphone" active positions.
- **Built-in device microphones** in portrait and landscape orientations.
- **USB-C audio devices** (USB audio interfaces, USB lavaliers).
- **Physical WAV playback audit**: Visual waveform inspection, spectral analysis, and listening checks for artifact-free rendering.

---

## 6. Permanent System Constraints

- **Zero Mandatory Paid APIs**: All core recording, telemetry, editing, and DSP features must operate 100% on-device and offline.
- **No Firebase Blaze Dependency**: The core studio operates locally without requiring paid cloud tiers.
- **No Unrelated Refactoring**: Do not modify existing working modules outside the prescribed feature scope.
- **No Fake / Demo Functionality**: No artificial progress bars, simulated audio meters, or dummy export dialogs.
