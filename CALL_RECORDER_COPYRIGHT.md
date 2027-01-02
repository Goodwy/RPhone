# AudioRecord DSP Call Recorder — Copyright Notice & Distribution Policy

> **Project:** Rill Phone (`dev.goodwy.rphone`)  
> **Distribution Scope:** **`github` and `rustore` product flavors ONLY** (excluded from Google Play, F-Droid, and IzzyOnDroid builds)  
> **License:** GNU General Public License v3.0 (GPL-3.0)  
> **Copyright © 2024–2027 Goodwy**  
> All rights reserved under the terms of the GNU General Public License v3.0.

---

## 1. Copyright Notice Header

Add this header to any source file belonging to the GitHub & RuStore `AudioRecord` DSP Call Recording subsystem:

```kotlin
/*
 * AudioRecord DSP Call Recording Subsystem (GitHub & RuStore Flavors Only)
 *
 * Copyright (C) 2024–2027 Goodwy
 *
 * This file is part of Rill Phone (GitHub and RuStore distribution builds ONLY).
 * It is excluded from Google Play, F-Droid, and IzzyOnDroid builds due to
 * AccessibilityService distribution policies.
 *
 * Rill Phone is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Rill Phone is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with Rill Phone. If not, see <https://www.gnu.org/licenses/>.
 */
```

---

## 2. Distribution Scope & Policy

This subsystem uses `AccessibilityService` to obtain background `foregroundServiceType="microphone"` launch eligibility on Android 10–15+ **without Root, Shizuku, or Wireless Debugging**.

- **GitHub Releases (`github`):** **Included.**
- **RuStore (`rustore`):** **Included.**
- **Google Play Store (`gplay`):** **NOT included.** Google Play prohibits using the Accessibility API for call recording.
- **F-Droid (`fdroid`):** **NOT included.**
- **IzzyOnDroid:** **NOT included.** (Excluded alongside F-Droid / non-Accessibility builds.)

All shared Kotlin source files and XML/string resources live under `app/src/dspRecorder/` and are attached strictly to `github` and `rustore` in `app/build.gradle`:

```groovy
sourceSets {
    github {
        java.srcDirs += 'src/dspRecorder/java'
        kotlin.srcDirs += 'src/dspRecorder/java'
        res.srcDirs += 'src/dspRecorder/res'
    }
    rustore {
        java.srcDirs += 'src/dspRecorder/java'
        kotlin.srcDirs += 'src/dspRecorder/java'
        res.srcDirs += 'src/dspRecorder/res'
    }
}
```

The shared `app/src/main/java/dev/goodwy/rphone/controller/CallService.kt` only calls flavor-scoped hooks on `AppFeatures`:
- In `github` and `rustore`: delegates to `CallAccessibilityService` when enabled and Shizuku is not active.
- In `gplay` and `fdroid` (and IzzyOnDroid builds): `AppFeatures.onCallDisconnected(...)` is an empty no-op and `onCallAnswered(...)` never touches `AccessibilityService` or `AudioRecord`.

---

## 3. Architecture & Signal Pipeline

```text
+-----------------------------------+
| InCallService (CallService /      |
| MyInCallService)                  |
| STATE_ACTIVE -> STATE_DISCONNECTED|
+-----------------+-----------------+
                  |
                  v
+-----------------------------------+
| CallAccessibilityService          |
| (canRetrieveWindowContent="false")|
| Deduplicates starts; provides     |
| background microphone FGS anchor  |
+-----------------+-----------------+
                  |
                  v
+-----------------------------------+
| CallRecordingService              |
| foregroundServiceType="microphone"|
+-----------------+-----------------+
                  |
                  v
+-----------------------------------+
| CallAudioEngine                   |
| 1. AudioRecord (44.1kHz, 16-bit,  |
|    Mono): VOICE_RECOGNITION ->    |
|    VOICE_COMMUNICATION -> MIC     |
| 2. DSP: AutomaticGainControl +    |
|    NoiseSuppressor (no AEC!)      |
| 3. Software PCM Gain (2.0x) with  |
|    tanh soft-knee clipping guard  |
| 4. MediaCodec AAC-LC (128 kbps) + |
|    MediaMuxer (.m4a, monotonic    |
|    sample-count PTS)              |
| 5. MediaStore (Recordings/Call,   |
|    IS_PENDING = 1 -> 0)           |
+-----------------------------------+
```

---

## 4. Codebase Map

| File | Purpose |
|---|---|
| [`CallAudioEngine.kt`](app/src/dspRecorder/java/dev/goodwy/rphone/recorder/CallAudioEngine.kt) | Low-level `AudioRecord` capture, fallback sources, AGC/NS DSP, 2.0x soft-limited PCM gain, `MediaCodec` AAC + `MediaMuxer` + `MediaStore`. |
| [`CallRecordingService.kt`](app/src/dspRecorder/java/dev/goodwy/rphone/recorder/CallRecordingService.kt) | Dedicated `foregroundServiceType="microphone"` foreground service hosting `CallAudioEngine`. |
| [`CallAccessibilityService.kt`](app/src/dspRecorder/java/dev/goodwy/rphone/recorder/CallAccessibilityService.kt) | Privacy-preserving `AccessibilityService` anchor and session deduplication coordinator. |
| [`MyInCallService.kt`](app/src/dspRecorder/java/dev/goodwy/rphone/recorder/MyInCallService.kt) | Modular non-UI `InCallService` tracking `STATE_ACTIVE` to `STATE_DISCONNECTED`. |
| [`accessibility_service_config.xml`](app/src/dspRecorder/res/xml/accessibility_service_config.xml) | Shared accessibility service XML config (`canRetrieveWindowContent="false"`). |
| [`strings.xml`](app/src/dspRecorder/res/values/strings.xml) | Shared accessibility service description and foreground notification strings. |
| [`app/src/github/AndroidManifest.xml`](app/src/github/AndroidManifest.xml) | GitHub manifest declaring `FOREGROUND_SERVICE_MICROPHONE` and DSP recorder services. |
| [`app/src/rustore/AndroidManifest.xml`](app/src/rustore/AndroidManifest.xml) | RuStore manifest declaring `FOREGROUND_SERVICE_MICROPHONE` and DSP recorder services. |
| [`AppFeatures.kt` (`github`)](app/src/github/java/dev/goodwy/rphone/feature/AppFeatures.kt) | Wires `CallService` active/disconnected hooks to `CallAccessibilityService` when Shizuku is not active. |
| [`AppFeatures.kt` (`rustore`)](app/src/rustore/java/dev/goodwy/rphone/feature/AppFeatures.kt) | Wires `CallService` active/disconnected hooks to `CallAccessibilityService` when Shizuku is not active. |

---

## 5. Engineering & Legal Notes

- **Why `AcousticEchoCanceler` (AEC) is intentionally disabled:** AEC suppresses earpiece/speaker audio leaking back into the microphone — which would actively attenuate or erase the remote caller's voice in acoustic non-root recordings.
- **AudioSource & OEM behavior:** Android does not grant `CAPTURE_AUDIO_OUTPUT` or `VOICE_CALL` to third-party apps without root/ADB/Shizuku. Acoustic capture volume of the remote caller varies by device hardware, earpiece volume, speakerphone usage, and OEM audio HAL policy.
- **Android 10–11 MediaStore compatibility:** `Environment.DIRECTORY_RECORDINGS` was introduced in API 31 (Android 12). On API 29–30, `CallAudioEngine` automatically writes to `Music/CallRecordings` so Scoped Storage inserts never fail.
- **Coexistence with ShizuCallRecorder:** On the `github` and `rustore` builds, if Shizuku is running with permission granted, `AppFeatures` skips launching `CallAudioEngine` to prevent microphone contention.
- **Recording consent:** Users are solely responsible for complying with applicable one-party or two-party call recording laws in their jurisdiction.
