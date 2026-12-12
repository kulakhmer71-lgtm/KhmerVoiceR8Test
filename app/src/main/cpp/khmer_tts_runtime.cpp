#include <jni.h>

namespace {

// This is the native boundary for the Khmer KHM R8 engine.
//
// IMPORTANT:
// The KHM R8 package contains model assets and a pipeline description, but
// those files alone are not a decoder. Do not report readiness or return
// fabricated/silent PCM until a compatible, legally usable HMM runtime has
// been integrated and validated against real Khmer speech output.

constexpr char kBackendStatus[] =
        "Native JNI foundation loaded. KHM R8 assets are model data; "
        "the HMM decoder and real PCM synthesis backend are not integrated yet.";

}  // namespace

extern "C" JNIEXPORT jboolean JNICALL
Java_com_kula_khmervoicer8_KhmerR8Runtime_nativeIsReady(
        JNIEnv* /* env */, jclass /* clazz */, jstring /* voice_directory */) {
    // Deliberately false until a real decoder can initialize this exact model.
    return JNI_FALSE;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_kula_khmervoicer8_KhmerR8Runtime_nativeBackendStatus(
        JNIEnv* env, jclass /* clazz */) {
    return env->NewStringUTF(kBackendStatus);
}

extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_kula_khmervoicer8_KhmerR8Runtime_nativeSynthesize(
        JNIEnv* /* env */, jclass /* clazz */,
        jstring /* text */, jstring /* voice_directory */) {
    // No fake PCM. The Java service will report synthesis failure until the
    // actual HMM inference, vocoder, and output conversion are implemented.
    return nullptr;
}

extern "C" JNIEXPORT void JNICALL
Java_com_kula_khmervoicer8_KhmerR8Runtime_nativeStop(
        JNIEnv* /* env */, jclass /* clazz */) {
    // Reserved for cancellation of an active native synthesis job.
}
