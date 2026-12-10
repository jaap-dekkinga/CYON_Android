package com.dekidea.cyon.tuneurl;

import com.dekidea.tuneurl.TuneURLNative;
import java.nio.ByteBuffer;

/**
 * Java bridge to the TuneURL SDK's JNI class. {@code TuneURLNative} is a Kotlin
 * {@code internal} object: public in bytecode (and kept by the SDK's ProGuard
 * rules) but hidden from Kotlin callers. Java sees it, so the app reaches the
 * native fingerprint functions through here.
 *
 * This depends on an SDK-internal surface; see docs/adr/0003-file-scan-on-android.md.
 */
final class NativeBridge {
    private NativeBridge() {}

    static final int V1 = TuneURLNative.FORMAT_VERSION_V1;
    static final int V2 = TuneURLNative.FORMAT_VERSION_V2;

    static float getSimilarity(ByteBuffer sample, int sampleCount, ByteBuffer trigger, int triggerCount, int version) {
        return TuneURLNative.INSTANCE.getSimilarity(sample, sampleCount, trigger, triggerCount, version);
    }

    static byte[] extractFingerprint(ByteBuffer pcm, int sampleCount, int version) {
        return TuneURLNative.INSTANCE.extractFingerprint(pcm, sampleCount, version);
    }

    static void load() {
        TuneURLNative instance = TuneURLNative.INSTANCE;
    }
}
