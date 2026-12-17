#include <openfst/extensions/far/far.h>
#include <openfst/lib/arc.h>
#include <openfst/lib/fst.h>
#include <openfst/lib/vector-fst.h>

namespace fst {
REGISTER_FST(VectorFst, StdArc);
}

#include <iostream>
#include <memory>
#include <string>

int main(int argc, char** argv) {
    if (argc < 2) {
        std::cerr << "Usage: khm_r8_far_inspector <archive.far> [archive.far ...]\n";
        return 2;
    }

    bool all_ok = true;
    for (int arg = 1; arg < argc; ++arg) {
        const std::string path(argv[arg]);
        std::unique_ptr<fst::FarReader<fst::StdArc>> reader(
                fst::FarReader<fst::StdArc>::Open(path));
        if (!reader) {
            std::cerr << "FAIL " << path << ": OpenFst rejected archive\n";
            all_ok = false;
            continue;
        }

        size_t entries = 0;
        bool archive_ok = true;
        while (!reader->Done()) {
            if (reader->Error()) {
                std::cerr << "FAIL " << path << ": read error before entry "
                          << entries << "\n";
                archive_ok = false;
                break;
            }
            const fst::Fst<fst::StdArc>* embedded = reader->GetFst();
            if (embedded == nullptr) {
                std::cerr << "FAIL " << path << ": entry has no FST payload\n";
                archive_ok = false;
                break;
            }
            ++entries;
            if (entries > 100000) {
                std::cerr << "FAIL " << path << ": entry limit exceeded\n";
                archive_ok = false;
                break;
            }
            reader->Next();
        }
        if (reader->Error() || entries == 0) archive_ok = false;

        if (archive_ok) {
            std::cout << "PASS " << path << ": " << entries
                      << " embedded FST entries readable\n";
        } else {
            std::cerr << "FAIL " << path << ": empty archive or OpenFst read error\n";
            all_ok = false;
        }
    }
    return all_ok ? 0 : 1;
}
