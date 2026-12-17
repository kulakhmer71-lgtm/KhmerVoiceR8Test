#pragma once

#include <cstddef>
#include <cstdint>
#include <string>
#include <vector>

namespace khm_r8 {

// Clean-room reader for the documented FLINT-HMM outer container.
// This deliberately does NOT decode the opaque Phonetic Arts model payload,
// infer its quantization, or claim to synthesize audio.
struct FlintHmmModel {
    int sample_rate_hz = 0;
    int frame_period = 0;
    int compression = -1;
    std::vector<uint8_t> opaque_model_payload;
    std::string diagnostic;
};

bool ReadFlintHmmContainer(const std::string& path, FlintHmmModel* model,
                           std::string* error);

}  // namespace khm_r8
