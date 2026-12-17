#include "khm_r8_hmm_model_reader.h"
#include <jni.h>

#include <array>
#include <cstdlib>
#include <iterator>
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
    // Report container recognition separately from entry decoding. This helps
    // distinguish an invalid/unknown archive header from a missing registered
    // FST implementation or an unreadable embedded entry.
    fst::FarHeader header;
    if (!header.Read(path)) {
        *summary = "OpenFst did not recognize the FAR header (type/magic/version): "
                + path;
        return false;
    }

    std::string far_type;
    switch (header.FarType()) {
        case fst::FarType::STTABLE: far_type = "STTABLE"; break;
        case fst::FarType::STLIST: far_type = "STLIST"; break;
        case fst::FarType::FST: far_type = "FST"; break;
        default: far_type = "UNKNOWN"; break;
    }

    std::unique_ptr<fst::FarReader<fst::StdArc>> reader(
            fst::FarReader<fst::StdArc>::Open(path));
    if (!reader) {
        *summary = "FAR header recognized as " + far_type
                + " with arc_type=" + header.ArcType()
                + ", but OpenFst could not open/decode its entries: " + path;
        return false;
    }

    // OpenFst may stop when it encounters a registered-but-unavailable
    // Google/Phonetic-Arts compact FST implementation. Preserve the number of
    // entries already decoded and inspect raw bytes for the type identifiers;
    // a reader error is not evidence that the source archive is empty/corrupt.
    auto raw_type_hints = [&path]() {
        std::ifstream raw(path, std::ios::binary);
        if (!raw) return std::string("unavailable");
        const std::string bytes((std::istreambuf_iterator<char>(raw)),
                                std::istreambuf_iterator<char>());
        const std::array<const char*, 3> known_types = {{
            "compact_low_order_label_densifying_2124_monotone_shrunk_store",
            "compact_low_order_label_densifying_1124_monotone_array_ilabel_lookahead",
            "compact_low_order_label_densifying_1124_monotone_shrunk_store"
        }};
        std::ostringstream found;
        bool first = true;
        for (const char* type : known_types) {
            if (bytes.find(type) != std::string::npos) {
                if (!first) found << ", ";
                found << type;
                first = false;
            }
        }
        return first ? std::string("no known raw type marker found") : found.str();
    };

    size_t entries = 0;
    std::ostringstream types;
    while (!reader->Done()) {
        if (reader->Error()) {
            std::ostringstream detail;
            detail << "OpenFst FAR read error after " << entries
                   << " readable entries; source archive is NOT proven empty "
                      "or corrupt. Embedded custom FST type marker(s): "
                   << raw_type_hints() << ". Missing FST registration/decoder "
                      "support is the current blocker: " << path;
            *summary = detail.str();
            return false;
        }
        // This pinned OpenFst revision returns a pointer from GetFst().
        const fst::Fst<fst::StdArc>* embedded = reader->GetFst();
        if (embedded == nullptr) {
            *summary = "FAR entry has no FST payload: " + path;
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
    if (reader->Error()) {
        std::ostringstream detail;
        detail << "OpenFst FAR read error after " << entries
               << " readable entries; source archive is NOT proven empty "
                  "or corrupt. Embedded custom FST type marker(s): "
               << raw_type_hints() << ". Missing FST registration/decoder "
                  "support is the current blocker: " << path;
        *summary = detail.str();
        return false;
    }
    if (entries == 0) {
        *summary = "FAR header was recognized but no embedded FST entries "
                   "were decoded; this alone does not prove the archive is "
                   "empty or corrupt: " + path;
        return false;
    }
    std::ostringstream output;
    output << far_type << ", arc_type=" << header.ArcType()
           << ", " << entries << " FST entries; first types: " << types.str();
    *summary = output.str();
    return true;
}


bool ParseFlintVoiceHeader(const std::string& path, std::string* summary) {
    khm_r8::FlintHmmModel model;
    std::string error;
    if (!khm_r8::ReadFlintHmmContainer(path, &model, &error)) {
        *summary = "FLINT-HMM container parse failed: " + error;
        return false;
    }
    if (model.compression != 2 || model.sample_rate_hz != 22050
            || model.frame_period != 109 || model.opaque_model_payload.empty()) {
        std::ostringstream detail;
        detail << "Unexpected FLINT-HMM model metadata: compression="
               << model.compression << ", sample_rate=" << model.sample_rate_hz
               << ", frame_period=" << model.frame_period
               << ", model_payload_bytes=" << model.opaque_model_payload.size();
        *summary = detail.str();
        return false;
    }
    std::ostringstream detail;
    detail << "FLINT-HMM envelope parsed; compression=" << model.compression
           << ", sample_rate=" << model.sample_rate_hz << " Hz, frame_period="
           << model.frame_period << ", opaque_model_payload_bytes="
           << model.opaque_model_payload.size()
           << ". Payload encoding remains undecoded.";
    *summary = detail.str();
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
    std::string voice_header_report;
    if (!ParseFlintVoiceHeader(required[10], &voice_header_report)) {
        g_backend_status = "KHM R8 asset check failed: " + voice_header_report;
        return false;
    }
    if (!StartsWith(required[11], g2p_magic, &problem)
            || !StartsWith(required[12], blex_header, &problem)
            || !StartsWith(required[13], far_magic, &problem)
            || !StartsWith(required[14], far_magic, &problem)
            || !StartsWith(required[15], far_magic, &problem)) {
        g_backend_status = "KHM R8 asset check failed: " + problem;
        return false;
    }

    std::ostringstream report;
    report << "KHM R8 resources verified: 18/18 required files present; "
              << voice_header_report
              << " G2P and BLEX signatures valid. FAR archives: ";
    const std::array<size_t, 3> far_indices = {{13, 14, 15}};
    bool far_ok = true;
    size_t far_readable = 0;
    for (size_t position = 0; position < far_indices.size(); ++position) {
        std::string detail;
        const bool current_ok = InspectFarArchive(required[far_indices[position]], &detail);
        if (position != 0) report << " | ";
        report << (position == 0 ? "rewrite=" : position == 1 ? "tokenize=" : "verbalize=")
               << detail;
        if (current_ok) ++far_readable;
        far_ok = far_ok && current_ok;
    }
    report << ". FAR readable: " << far_readable << "/3.";
    // FAR readability is only a grammar-container check. It does not decode
    // the separate custom compact G2P FST, BLEX lexicon, or acoustic voice.
    if (!far_ok) {
        report << " One or more FAR entry readers failed; source archives remain unchanged.";
    }

    g_backend_status = report.str()
            + " SYNTHESIS NOT READY: compatible PATTS/Phonetic Arts HMM decoder, "
              "custom compact G2P FST reader, BLEX reader, linguistic pipeline "
              "and Vocaine waveform generator are not integrated. No PCM is generated.";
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
