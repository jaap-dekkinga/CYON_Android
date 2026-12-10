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

    // TuneURLNative declares the native methods but does not load the library:
    // the SDK loads "native-lib" from an internal class that only its own
    // detectors touch. Without this, every call fails with UnsatisfiedLinkError.
    static {
        System.loadLibrary("native-lib");
    }

    static final int V1 = TuneURLNative.FORMAT_VERSION_V1;
    static final int V2 = TuneURLNative.FORMAT_VERSION_V2;

    static float getSimilarity(ByteBuffer sample, int sampleCount, ByteBuffer trigger, int triggerCount, int version) {
        return TuneURLNative.INSTANCE.getSimilarity(sample, sampleCount, trigger, triggerCount, version);
    }

    static byte[] extractFingerprint(ByteBuffer pcm, int sampleCount, int version) {
        return TuneURLNative.INSTANCE.extractFingerprint(pcm, sampleCount, version);
    }

    /** Forces the static initializer, which loads the native library. */
    static void load() {}
}
