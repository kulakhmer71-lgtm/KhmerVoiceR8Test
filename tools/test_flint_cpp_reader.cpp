#include "khm_r8_hmm_model_reader.h"
#include <iostream>
#include <string>

int main(int argc, char** argv) {
    if (argc != 2) {
        std::cerr << "Usage: test_flint_cpp_reader <voice.voice>\\n";
        return 2;
    }
    khm_r8::FlintHmmModel model;
    std::string error;
    if (!khm_r8::ReadFlintHmmContainer(argv[1], &model, &error)) {
        std::cerr << "C++ FLINT parser failed: " << error << "\\n";
        return 1;
    }
    if (model.sample_rate_hz != 22050 || model.frame_period != 109 ||
        model.opaque_model_payload.empty()) {
        std::cerr << "C++ FLINT parser returned incomplete model metadata\\n";
        return 1;
    }
    std::cout << "C++ FLINT parser PASS: sample_rate=" << model.sample_rate_hz
              << ", frame_period=" << model.frame_period
              << ", opaque_model_bytes=" << model.opaque_model_payload.size()
              << "\\n";
    return 0;
}
