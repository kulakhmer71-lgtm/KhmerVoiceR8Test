#include <jni.h>

#include <array>
#include <fstream>
#include <memory>
#include <sstream>
#include <string>
#include <sys/stat.h>

#include <openfst/extensions/far/far.h>
#include <openfst/lib/fst.h>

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

bool InspectFarArchive(const std::string& path, std::string* summary) {
    std::unique_ptr<fst::FarReader<fst::StdArc>> reader(
            fst::FarReader<fst::StdArc>::Open(path));
    if (!reader) {
        *summary = "OpenFst FAR reader rejected " + path;
        return false;
    }

    size_t entries = 0;
    std::ostringstream types;
    while (!reader->Done()) {
        const fst::Fst<fst::StdArc>* embedded = reader->GetFst();
        if (reader->Error() || embedded == nullptr) {
            *summary = "FAR entry has no readable standard-arc FST: " + path;
            return false;
        }
        if (entries < 8) {
            if (entries != 0) types << ", ";
            types << reader->GetKey() << "=" << embedded->Type();
        }
        ++entries;
        if (entries > 100000) {
            *summary = "FAR entry limit exceeded: " + path;
            return false;
        }
        reader->Next();
    }
    if (reader->Error() || entries == 0) {
        *summary = "FAR archive is empty or reported a read error: " + path;
        return false;
    }
    std::ostringstream output;
    output << path << ": " << entries << " FST entries; first types: " << types.str();
    *summary = output.str();
    return true;
}

bool ValidateR8Assets(const std::string& root) {
    if (root.empty()) {
        g_backend_status = "KHM R8 asset check failed: voice directory is empty.";
        return false;
    }
    const std::string hmm = root + "/hmm/";
    const std::array<std::string, 18> required = {{
        root + "/voice_metadata",
        hmm + "voice_metadata",
        hmm + "project_hq",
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
    const std::string g2p_magic("\xd6\xfd\xb2\x7e", 4);
    const std::string blex_header = "PHONETIC_ARTS lexicon\nFormat 05\n";
    // Keep these checks aligned with the required[] resource order above:
    // [10] is the acoustic .voice, [11] the custom G2P FST, [12] the BLEX
    // lexicon, and [13..15] the three Android grammar FAR archives.
    if (!StartsWith(required[10], "PHONETIC-ARTS3", &problem)
            || !StartsWith(required[11], g2p_magic, &problem)
            || !StartsWith(required[12], blex_header, &problem)
            || !StartsWith(required[13], far_magic, &problem)
            || !StartsWith(required[14], far_magic, &problem)
            || !StartsWith(required[15], far_magic, &problem)) {
        g_backend_status = "KHM R8 asset check failed: " + problem;
        return false;
    }

    std::ostringstream report;
    report << "KHM R8 package signatures valid. ";
    const std::array<size_t, 3> far_indices = {{13, 14, 15}};
    bool far_ok = true;
    for (size_t index : far_indices) {
        std::string detail;
        const bool current_ok = InspectFarArchive(required[index], &detail);
        if (!far_ok) report << " | ";
        report << detail;
        far_ok = far_ok && current_ok;
    }
    if (!far_ok) {
        g_backend_status = report.str() + ". OpenFst FAR inspection failed.";
        return false;
    }

    g_backend_status = report.str()
            + ". OpenFst successfully enumerated the FAR archives. "
              "The custom KHM compact G2P FST, BLEX lexicon, Phonetic Arts HMM "
              "decoder, linguistic pipeline runtime, and Vocaine vocoder are "
              "not yet integrated; synthesis remains unavailable.";
    return true;
}

}  // namespace

extern "C" JNIEXPORT jboolean JNICALL
Java_com_kula_khmervoicer8_KhmerR8Runtime_nativeIsReady(
        JNIEnv* env, jclass /* clazz */, jstring voice_directory) {
    ValidateR8Assets(ToUtf8(env, voice_directory));
    // FAR inspection is not synthesis. Keep the engine unavailable until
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
