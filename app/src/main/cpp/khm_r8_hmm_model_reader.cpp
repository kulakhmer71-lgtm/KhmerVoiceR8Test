#include "khm_r8_hmm_model_reader.h"

#include <fstream>
#include <iterator>
#include <limits>
#include <string>

namespace khm_r8 {
namespace {

bool ReadTagInt(const std::string& bytes, const std::string& tag, int* value) {
    const std::string open = "<" + tag + ">";
    const std::string close = "</" + tag + ">";
    const size_t begin = bytes.find(open);
    if (begin == std::string::npos) return false;
    const size_t value_begin = begin + open.size();
    const size_t end = bytes.find(close, value_begin);
    if (end == std::string::npos) return false;
    size_t first = value_begin;
    while (first < end && (bytes[first] == ' ' || bytes[first] == '\n'
            || bytes[first] == '\r' || bytes[first] == '\t')) ++first;
    size_t last = first;
    while (last < end && bytes[last] >= '0' && bytes[last] <= '9') ++last;
    if (last == first) return false;
    try {
        const long parsed = std::stol(bytes.substr(first, last - first));
        if (parsed > std::numeric_limits<int>::max()) return false;
        *value = static_cast<int>(parsed);
        return true;
    } catch (...) {
        return false;
    }
}

}  // namespace

bool ReadFlintHmmContainer(const std::string& path, FlintHmmModel* model,
                           std::string* error) {
    if (model == nullptr || error == nullptr) return false;
    *model = FlintHmmModel{};
    error->clear();

    std::ifstream input(path, std::ios::binary);
    if (!input) {
        *error = "Cannot open KHM R8 FLINT-HMM voice file";
        return false;
    }
    const std::string bytes((std::istreambuf_iterator<char>(input)),
                            std::istreambuf_iterator<char>());
    constexpr char signature[] = "PHONETIC-ARTS3";
    if (bytes.compare(0, sizeof(signature) - 1, signature) != 0) {
        *error = "Invalid PHONETIC-ARTS3 signature";
        return false;
    }

    const size_t dsp_end = bytes.find("</DSP>");
    if (dsp_end == std::string::npos) {
        *error = "Missing FLINT-HMM DSP header terminator";
        return false;
    }
    const size_t header_end = dsp_end + sizeof("</DSP>") - 1;
    const std::string header = bytes.substr(0, header_end);
    if (header.find("<FLINT-HMM-VOICE>") == std::string::npos
            || !ReadTagInt(header, "COMPRESSION", &model->compression)
            || !ReadTagInt(header, "SAMPLE-RATE", &model->sample_rate_hz)
            || !ReadTagInt(header, "FRAME-PERIOD", &model->frame_period)) {
        *error = "Incomplete or malformed FLINT-HMM header";
        return false;
    }
    if (model->sample_rate_hz != 22050 || model->frame_period <= 0) {
        *error = "Unexpected KHM R8 sample rate or frame period";
        return false;
    }

    const size_t models_open = bytes.find("<MODELS>", header_end);
    if (models_open == std::string::npos) {
        *error = "Missing MODELS section";
        return false;
    }
    size_t payload_begin = models_open + sizeof("<MODELS>") - 1;
    if (bytes.compare(payload_begin, 2, "\r\n") == 0) payload_begin += 2;
    else if (bytes.compare(payload_begin, 1, "\n") == 0) ++payload_begin;

    const size_t models_end = bytes.find("</MODELS>", payload_begin);
    if (models_end == std::string::npos || models_end <= payload_begin) {
        *error = "Missing or empty HMM model payload";
        return false;
    }
    const size_t window_open = bytes.find("<WINDOW-COEFFS>", models_end);
    const size_t window_close = bytes.find("</WINDOW-COEFFS>", window_open);
    const size_t voice_close = bytes.find("</FLINT-HMM-VOICE>", window_close);
    if (window_open == std::string::npos || window_close == std::string::npos
            || voice_close == std::string::npos || window_open < models_end
            || window_close < window_open || voice_close < window_close) {
        *error = "Missing or out-of-order FLINT-HMM trailing sections";
        return false;
    }
    const std::string coefficients = bytes.substr(window_open,
            window_close - window_open);
    if (coefficients.find("<mcp>") == std::string::npos
            || coefficients.find("<me>") == std::string::npos
            || coefficients.find("<lf0>") == std::string::npos) {
        *error = "KHM R8 window coefficient blocks are incomplete";
        return false;
    }

    model->opaque_model_payload.assign(bytes.begin() + payload_begin,
                                       bytes.begin() + models_end);
    model->diagnostic =
            "FLINT-HMM envelope parsed; opaque model payload preserved without decoding";
    return true;
}

}  // namespace khm_r8
