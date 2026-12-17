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
            std::cerr << "FAIL " << path
                      << ": OpenFst could not open the FAR container. "
                         "This is distinct from an empty archive.\n";
            all_ok = false;
            continue;
        }

        size_t entries = 0;
        bool archive_ok = true;
        while (!reader->Done()) {
            if (reader->Error()) {
                std::cerr << "FAIL " << path
                          << ": OpenFst reported a read error before entry "
                          << entries
                          << ". The archive may contain an FST type that is "
                             "not registered in this OpenFst build.\n";
                archive_ok = false;
                break;
            }

            const std::string key = reader->GetKey();
            const fst::Fst<fst::StdArc>* embedded = reader->GetFst();
            if (embedded == nullptr) {
                std::cerr << "FAIL " << path << ": entry '" << key
                          << "' has no readable FST payload. Check the "
                             "preceding OpenFst diagnostics for an unknown "
                             "FST type or missing registration module.\n";
                archive_ok = false;
                break;
            }

            ++entries;
            if (entries > 100000) {
                std::cerr << "FAIL " << path
                          << ": entry limit exceeded (possible malformed archive)\n";
                archive_ok = false;
                break;
            }
            reader->Next();
        }

        if (reader->Error()) {
            std::cerr << "FAIL " << path
                      << ": OpenFst reported an archive read error after "
                      << entries << " readable entries.\n";
            archive_ok = false;
        }

        if (entries == 0 && archive_ok) {
            std::cerr << "FAIL " << path
                      << ": no readable entries were returned. The file is "
                         "not assumed empty; verify embedded FST type support.\n";
            archive_ok = false;
        }

        if (archive_ok) {
            std::cout << "PASS " << path << ": " << entries
                      << " embedded FST entries readable\n";
        } else {
            std::cerr << "FAR DIAGNOSTIC: " << path << " contains a "
                      << "read/open failure; this result alone does not prove "
                         "that the FAR file is empty or corrupt.\n";
            all_ok = false;
        }
    }
    return all_ok ? 0 : 1;
}
