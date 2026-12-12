#include <jni.h>

#include <array>
#include <fstream>
#include <string>
#include <sys/stat.h>

namespace {

std::string g_backend_status =
        "Native JNI foundation loaded. KHM R8 decoder is not integrated.";

bool IsNonEmptyFile(const std::string& path) {
    struct stat info {};
    return stat(path.c_str(), &info) == 0 && S_ISREG(info.st_mode) && info.st_size > 0;
}

bool StartsWith(const std::string& path, const std::string& signature,
                std::string* problem) {
    std::ifstream input(path, std::ios::binary);
    if (!input) {
        *problem = "Cannot open " + path;
        return false;
    }
    std::string actual(signature.size(), '\0');
    input.read(&actual[0], static_cast<std::streamsize>(actual.size()));
    if (input.gcount() != static_cast<std::streamsize>(signature.size())
            || actual != signature) {
        *problem = "Unexpected file signature: " + path;
        return false;
    }
    return true;
}

std::string ToUtf8(JNIEnv* env, jstring value) {
    if (value == nullptr) return {};
    const char* chars = env->GetStringUTFChars(value, nullptr);
    if (chars == nullptr) return {};
    std::string result(chars);
    env->ReleaseStringUTFChars(value, chars);
    return result;
}

bool ValidateR8Assets(const std::string& root) {
    if (root.empty()) {
        g_backend_status = "KHM R8 asset check failed: voice directory is empty.";
        return false;
    }
    const std::string hmm = root + "/hmm/";
    const std::array<std::string, 17> required = {{
        root + "/voice_metadata",
        hmm + "voice_metadata",
        hmm + "pipeline",
        hmm + "phonology.pb",
        hmm + "phonology.cfg",
        hmm + "engine_config_km_kh.pb",
        hmm + "phoneme_hmm.params",
        hmm + "compile_hmm_phoneme.cfg",
        hmm + "engine_hmm_22050_vocaine-embedded_mcep.cfg",
        hmm + "greco_hmm_voice_km_kh_khm_android_22050_phoneme_mcep_swop_ap_msd_bin_8bit.voice",
        hmm + "g2p_m3_syls0_stress0_km-KH.fst",
        hmm + "compressed_lexicon_km_kh.blex",
        hmm + "rewrite_android.far",
        hmm + "tokenize_and_classify_android.far",
        hmm + "verbalize_android.far",
        hmm + "km_verbalize_spec.pb",
        hmm + "textnorm_params.pb"
    }};
    for (const std::string& path : required) {
        if (!IsNonEmptyFile(path)) {
            g_backend_status = "KHM R8 asset check failed: missing or empty " + path;
            return false;
        }
    }

    std::string problem;
    const std::string far_magic("\x5c\xf3\xb2\x7e", 4);
    if (!StartsWith(required[9], "PHONETIC-ARTS3", &problem)
            || !StartsWith(required[10], std::string("\xd6\xfd\xb2\x7e", 4), &problem)
            || !StartsWith(required[12], far_magic, &problem)
            || !StartsWith(required[13], far_magic, &problem)
            || !StartsWith(required[14], far_magic, &problem)) {
        g_backend_status = "KHM R8 asset check failed: " + problem;
        return false;
    }

    g_backend_status =
            "All required KHM R8 package files and known binary signatures verified. "
            "The Phonetic Arts HMM decoder, linguistic pipeline runtime, "
            "and Vocaine vocoder are not integrated; synthesis is unavailable.";
    return true;
}

}  // namespace

extern "C" JNIEXPORT jboolean JNICALL
Java_com_kula_khmervoicer8_KhmerR8Runtime_nativeIsReady(
        JNIEnv* env, jclass /* clazz */, jstring voice_directory) {
    ValidateR8Assets(ToUtf8(env, voice_directory));
    // Asset validation is not synthesis. Keep the engine unavailable until
    // real HMM inference and waveform generation are implemented and tested.
    return JNI_FALSE;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_kula_khmervoicer8_KhmerR8Runtime_nativeBackendStatus(
        JNIEnv* env, jclass /* clazz */) {
    return env->NewStringUTF(g_backend_status.c_str());
}

extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_kula_khmervoicer8_KhmerR8Runtime_nativeSynthesize(
        JNIEnv* /* env */, jclass /* clazz */,
        jstring /* text */, jstring /* voice_directory */) {
    // Never fabricate PCM. Implement after a compatible decoder and vocoder
    // are available and validated against actual Khmer output.
    return nullptr;
}

extern "C" JNIEXPORT void JNICALL
Java_com_kula_khmervoicer8_KhmerR8Runtime_nativeStop(
        JNIEnv* /* env */, jclass /* clazz */) {
    // Reserved for cancellation of an active native synthesis job.
}
