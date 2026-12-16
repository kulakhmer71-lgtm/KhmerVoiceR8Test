package com.kula.khmervoicer8;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.HashSet;
import java.util.Set;

/**
 * Installs the Google KHM R8 .zvoice into app-private storage.
 * Extraction is staged and validated before replacing the previous model.
 */
final class VoicePackageInstaller {
    private static final String VOICE_FOLDER = "km-kh-x-khm_8";
    private static final long MAX_UNCOMPRESSED_BYTES = 64L * 1024L * 1024L;
    private static final int MAX_ENTRIES = 256;

    private VoicePackageInstaller() {}

    static synchronized int install(File archive, File appFilesDir) throws Exception {
        if (archive == null || !archive.isFile() || archive.length() < 1024) {
            throw new IllegalArgumentException("Voice archive missing or too small");
        }

        File stagingRoot = new File(appFilesDir, "voice-install-staging");
        File stagingVoice = new File(stagingRoot, VOICE_FOLDER);
        deleteRecursively(stagingRoot);
        if (!stagingVoice.mkdirs()) throw new IllegalStateException("Cannot create staging directory");

        int extracted = 0;
        int entries = 0;
        int rootMode = 0; // 1 = wrapped km-kh-x-khm_8/, 2 = model files at ZIP root.
        Set<String> seenPaths = new HashSet<>();
        long totalBytes = 0;
        byte[] buffer = new byte[8192];
        String root = stagingVoice.getCanonicalPath() + File.separator;

        try (InputStream input = new FileInputStream(archive);
             ZipInputStream zip = new ZipInputStream(input)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (++entries > MAX_ENTRIES) throw new IllegalArgumentException("Too many archive entries");
                String name = entry.getName();
                if (name == null || name.isEmpty() || name.startsWith("/")
                        || name.indexOf('\\') >= 0) {
                    throw new SecurityException("Invalid archive path");
                }

                // Google .zvoice archives may store the model directly at ZIP root,
                // while exported khm.zip packages may wrap it in km-kh-x-khm_8/.
                // Normalize either exact layout into the same private model folder.
                String pathName = entry.isDirectory() && name.endsWith("/")
                        ? name.substring(0, name.length() - 1) : name;
                String[] segments = pathName.split("/", -1);
                for (String segment : segments) {
                    if (segment.isEmpty() || ".".equals(segment) || "..".equals(segment)) {
                        throw new SecurityException("Invalid archive path segment");
                    }
                }
                boolean wrapped = VOICE_FOLDER.equals(segments[0]);
                boolean directModel = "voice_metadata".equals(segments[0])
                        || "hmm".equals(segments[0]);
                int detectedMode = wrapped ? 1 : (directModel ? 2 : 0);
                if (detectedMode == 0 || (rootMode != 0 && rootMode != detectedMode)) {
                    throw new SecurityException("Unexpected voice archive root");
                }
                rootMode = detectedMode;

                if (wrapped && segments.length == 1) {
                    if (!entry.isDirectory()) {
                        throw new SecurityException("Voice archive root must be a directory");
                    }
                    zip.closeEntry();
                    continue;
                }
                int relativeStart = wrapped ? 1 : 0;
                if (segments.length <= relativeStart) {
                    throw new SecurityException("Invalid voice archive path");
                }
                StringBuilder relative = new StringBuilder();
                for (int i = relativeStart; i < segments.length; i++) {
                    if (relative.length() > 0) relative.append(File.separator);
                    relative.append(segments[i]);
                }
                String relativePath = relative.toString();
                if (!seenPaths.add(relativePath)) {
                    throw new SecurityException("Duplicate archive entry: " + relativePath);
                }

                File target = new File(stagingVoice, relativePath);
                String canonical = target.getCanonicalPath();
                if (!canonical.startsWith(root)) throw new SecurityException("Unsafe archive path");

                if (entry.isDirectory()) {
                    if (target.exists() && !target.isDirectory()) {
                        throw new SecurityException("Archive path collides with a file");
                    }
                    if (!target.exists() && !target.mkdirs()) {
                        throw new IllegalStateException("Cannot create voice directory");
                    }
                } else {
                    File parent = target.getParentFile();
                    if (parent != null && !parent.exists() && !parent.mkdirs()) {
                        throw new IllegalStateException("Cannot create voice subdirectory");
                    }
                    if (parent != null && !parent.isDirectory()) {
                        throw new SecurityException("Archive parent is not a directory");
                    }
                    if (target.exists()) {
                        throw new SecurityException("Archive file path already exists");
                    }
                    try (FileOutputStream output = new FileOutputStream(target)) {
                        int count;
                        while ((count = zip.read(buffer)) != -1) {
                            totalBytes += count;
                            if (totalBytes > MAX_UNCOMPRESSED_BYTES) {
                                throw new IllegalArgumentException("Voice archive exceeds size limit");
                            }
                            output.write(buffer, 0, count);
                        }
                        output.getFD().sync();
                    }
                    extracted++;
                }
                zip.closeEntry();
            }

            if (rootMode == 0) throw new SecurityException("Empty voice archive");
            File model = stagingVoice;
            validateModel(model);

            File liveRoot = new File(appFilesDir, "voice");
            File backup = new File(appFilesDir, "voice-install-backup");
            deleteRecursively(backup);
            if (liveRoot.exists() && !liveRoot.renameTo(backup)) {
                throw new IllegalStateException("Cannot move previous voice package to backup");
            }
            if (!stagingRoot.renameTo(liveRoot)) {
                boolean restored = !backup.exists() || backup.renameTo(liveRoot);
                if (!restored) {
                    throw new IllegalStateException(
                            "Cannot activate new voice package or restore previous package; "
                                    + "previous package remains in voice-install-backup");
                }
                throw new IllegalStateException("Cannot activate new voice package");
            }
            deleteRecursively(backup);
            return extracted;
        } catch (Exception error) {
            deleteRecursively(stagingRoot);
            throw error;
        }
    }

    /**
     * Verifies the binary protobuf voice_metadata identity, not just its filename.
     * Top-level fields used here: revision (field 3), voice id (field 9),
     * and locale (field 14). This rejects older KHM revision 5 packages.
     */
    static boolean isKhmR8Metadata(File metadata) {
        if (metadata == null || !metadata.isFile() || metadata.length() <= 0
                || metadata.length() > 65536) return false;
        try {
            byte[] data = new byte[(int) metadata.length()];
            try (FileInputStream input = new FileInputStream(metadata)) {
                int offset = 0;
                while (offset < data.length) {
                    int count = input.read(data, offset, data.length - offset);
                    if (count < 0) return false;
                    offset += count;
                }
            }
            int[] cursor = {0};
            boolean revision8 = false;
            boolean voiceId = false;
            boolean locale = false;
            while (cursor[0] < data.length) {
                long tag = readVarint(data, cursor);
                int field = (int) (tag >>> 3);
                int wire = (int) (tag & 7);
                if (field == 0) return false;
                if (wire == 0) {
                    long value = readVarint(data, cursor);
                    if (field == 3) revision8 = value == 8;
                } else if (wire == 1) {
                    cursor[0] = checkedAdvance(cursor[0], 8, data.length);
                } else if (wire == 2) {
                    long length = readVarint(data, cursor);
                    if (length < 0 || length > data.length - cursor[0]) return false;
                    int size = (int) length;
                    String value = new String(data, cursor[0], size,
                            java.nio.charset.StandardCharsets.UTF_8);
                    if (field == 9) voiceId = "km-kh-x-khm".equals(value);
                    if (field == 14) locale = "km-KH".equals(value);
                    cursor[0] += size;
                } else if (wire == 5) {
                    cursor[0] = checkedAdvance(cursor[0], 4, data.length);
                } else {
                    return false;
                }
            }
            return revision8 && voiceId && locale;
        } catch (Exception ignored) {
            return false;
        }
    }

    /** Read the actual locale tag stored in the installed KHM voice metadata. */
    static String readVoiceLocale(File metadata) {
        if (!isKhmR8Metadata(metadata)) return null;
        try {
            byte[] data = new byte[(int) metadata.length()];
            try (FileInputStream input = new FileInputStream(metadata)) {
                int offset = 0;
                while (offset < data.length) {
                    int count = input.read(data, offset, data.length - offset);
                    if (count < 0) return null;
                    offset += count;
                }
            }
            int[] cursor = {0};
            while (cursor[0] < data.length) {
                long tag = readVarint(data, cursor);
                int field = (int) (tag >>> 3);
                int wire = (int) (tag & 7);
                if (wire == 2) {
                    long length = readVarint(data, cursor);
                    if (length < 0 || length > data.length - cursor[0]) return null;
                    int size = (int) length;
                    String value = new String(data, cursor[0], size,
                            java.nio.charset.StandardCharsets.UTF_8);
                    cursor[0] += size;
                    if (field == 14) return value;
                } else if (wire == 0) {
                    readVarint(data, cursor);
                } else if (wire == 1) {
                    cursor[0] = checkedAdvance(cursor[0], 8, data.length);
                } else if (wire == 5) {
                    cursor[0] = checkedAdvance(cursor[0], 4, data.length);
                } else {
                    return null;
                }
            }
        } catch (Exception ignored) {
            return null;
        }
        return null;
    }

    /** Read the actual voice ID stored in the installed KHM voice metadata. */
    static String readVoiceId(File metadata) {
        if (!isKhmR8Metadata(metadata)) return null;
        try {
            byte[] data = new byte[(int) metadata.length()];
            try (FileInputStream input = new FileInputStream(metadata)) {
                int offset = 0;
                while (offset < data.length) {
                    int count = input.read(data, offset, data.length - offset);
                    if (count < 0) return null;
                    offset += count;
                }
            }
            int[] cursor = {0};
            while (cursor[0] < data.length) {
                long tag = readVarint(data, cursor);
                int field = (int) (tag >>> 3);
                int wire = (int) (tag & 7);
                if (wire == 2) {
                    long length = readVarint(data, cursor);
                    if (length < 0 || length > data.length - cursor[0]) return null;
                    int size = (int) length;
                    String value = new String(data, cursor[0], size,
                            java.nio.charset.StandardCharsets.UTF_8);
                    cursor[0] += size;
                    if (field == 9) return value;
                } else if (wire == 0) {
                    readVarint(data, cursor);
                } else if (wire == 1) {
                    cursor[0] = checkedAdvance(cursor[0], 8, data.length);
                } else if (wire == 5) {
                    cursor[0] = checkedAdvance(cursor[0], 4, data.length);
                } else {
                    return null;
                }
            }
        } catch (Exception ignored) {
            return null;
        }
        return null;
    }

    private static long readVarint(byte[] data, int[] cursor) {
        long value = 0;
        int shift = 0;
        while (cursor[0] < data.length && shift < 64) {
            int next = data[cursor[0]++] & 0xff;
            value |= (long) (next & 0x7f) << shift;
            if ((next & 0x80) == 0) return value;
            shift += 7;
        }
        throw new IllegalArgumentException("Malformed protobuf varint");
    }

    private static int checkedAdvance(int offset, int count, int limit) {
        if (offset < 0 || count < 0 || offset > limit - count) {
            throw new IllegalArgumentException("Malformed protobuf field length");
        }
        return offset + count;
    }

    private static void validateModel(File voice) throws Exception {
        File metadata = new File(voice, "voice_metadata");
        File hmm = new File(voice, "hmm");
        if (!isKhmR8Metadata(metadata)) {
            throw new IllegalArgumentException(
                    "Wrong voice package: expected km-kh-x-khm revision 8 (km-KH)");
        }
        if (!hmm.isDirectory()) throw new IllegalArgumentException("KHM R8 HMM folder missing");

        // Validate the complete resource set required by the native R8 bootstrap.
        // Merely finding metadata and a pipeline file is not enough to accept a usable package.
        String[] required = {
            "voice_metadata",
            "hmm/voice_metadata",
            "hmm/project_hq",
            "hmm/pipeline",
            "hmm/phonology.pb",
            "hmm/phonology.cfg",
            "hmm/engine_config_km_kh.pb",
            "hmm/phoneme_hmm.params",
            "hmm/compile_hmm_phoneme.cfg",
            "hmm/engine_hmm_22050_vocaine-embedded_mcep.cfg",
            "hmm/greco_hmm_voice_km_kh_khm_android_22050_phoneme_mcep_swop_ap_msd_bin_8bit.voice",
            "hmm/g2p_m3_syls0_stress0_km-KH.fst",
            "hmm/compressed_lexicon_km_kh.blex",
            "hmm/rewrite_android.far",
            "hmm/tokenize_and_classify_android.far",
            "hmm/verbalize_android.far",
            "hmm/km_verbalize_spec.pb",
            "hmm/textnorm_params.pb"
        };
        for (String relativePath : required) {
            File resource = new File(voice, relativePath);
            if (!resource.isFile() || resource.length() <= 0) {
                throw new IllegalArgumentException("KHM R8 resource missing or empty: "
                        + relativePath);
            }
        }

        // Reject corrupt or mismatched model assets during import, rather than
        // accepting a ZIP that can never pass the native runtime bootstrap.
        requirePrefix(new File(voice,
                "hmm/greco_hmm_voice_km_kh_khm_android_22050_phoneme_mcep_swop_ap_msd_bin_8bit.voice"),
                "PHONETIC-ARTS3".getBytes(java.nio.charset.StandardCharsets.US_ASCII),
                "Phonetic Arts voice");
        requirePrefix(new File(voice, "hmm/g2p_m3_syls0_stress0_km-KH.fst"),
                new byte[] {(byte) 0xd6, (byte) 0xfd, (byte) 0xb2, 0x7e}, "G2P FST");
        requirePrefix(new File(voice, "hmm/compressed_lexicon_km_kh.blex"),
                "PHONETIC_ARTS lexicon\nFormat 05\n".getBytes(
                        java.nio.charset.StandardCharsets.US_ASCII), "BLEX lexicon");
        byte[] farMagic = new byte[] {0x5c, (byte) 0xf3, (byte) 0xb2, 0x7e};
        requirePrefix(new File(voice, "hmm/rewrite_android.far"), farMagic, "rewrite FAR");
        requirePrefix(new File(voice, "hmm/tokenize_and_classify_android.far"),
                farMagic, "tokenize FAR");
        requirePrefix(new File(voice, "hmm/verbalize_android.far"), farMagic, "verbalize FAR");
    }

    private static void requirePrefix(File file, byte[] expected, String label) throws Exception {
        byte[] actual = new byte[expected.length];
        try (FileInputStream input = new FileInputStream(file)) {
            int offset = 0;
            while (offset < actual.length) {
                int count = input.read(actual, offset, actual.length - offset);
                if (count < 0) break;
                offset += count;
            }
            if (offset != expected.length) {
                throw new IllegalArgumentException("Invalid " + label + " signature");
            }
        }
        for (int i = 0; i < expected.length; i++) {
            if (actual[i] != expected[i]) {
                throw new IllegalArgumentException("Invalid " + label + " signature");
            }
        }
    }

    private static void deleteRecursively(File file) {
        if (file == null || !file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) deleteRecursively(child);
        }
        file.delete();
    }
}
