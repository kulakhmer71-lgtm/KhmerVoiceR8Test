package com.kula.khmervoicer8;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Installs the Google KHM R8 .zvoice into app-private storage.
 * Extraction is staged and validated before replacing the previous model.
 */
final class VoicePackageInstaller {
    private static final String VOICE_FOLDER = "km-kh-x-khm_8";
    private static final long MAX_UNCOMPRESSED_BYTES = 64L * 1024L * 1024L;
    private static final int MAX_ENTRIES = 256;

    private VoicePackageInstaller() {}

    static int install(File archive, File appFilesDir) throws Exception {
        if (archive == null || !archive.isFile() || archive.length() < 1024) {
            throw new IllegalArgumentException("Voice archive missing or too small");
        }

        File stagingRoot = new File(appFilesDir, "voice-install-staging");
        File stagingVoice = new File(stagingRoot, VOICE_FOLDER);
        deleteRecursively(stagingRoot);
        if (!stagingVoice.mkdirs()) throw new IllegalStateException("Cannot create staging directory");

        int extracted = 0;
        int entries = 0;
        long totalBytes = 0;
        byte[] buffer = new byte[8192];
        String root = stagingRoot.getCanonicalPath() + File.separator;

        try (InputStream input = new FileInputStream(archive);
             ZipInputStream zip = new ZipInputStream(input)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (++entries > MAX_ENTRIES) throw new IllegalArgumentException("Too many archive entries");
                String name = entry.getName();
                if (name == null || name.isEmpty() || name.startsWith("/")
                        || name.indexOf('\\\\') >= 0) {
                    throw new SecurityException("Invalid archive path");
                }

                File target = new File(stagingRoot, name);
                String canonical = target.getCanonicalPath();
                if (!canonical.startsWith(root)) throw new SecurityException("Unsafe archive path");

                if (entry.isDirectory()) {
                    if (!target.exists() && !target.mkdirs()) {
                        throw new IllegalStateException("Cannot create voice directory");
                    }
                } else {
                    File parent = target.getParentFile();
                    if (parent != null && !parent.exists() && !parent.mkdirs()) {
                        throw new IllegalStateException("Cannot create voice subdirectory");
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

            File model = new File(stagingRoot, VOICE_FOLDER);
            validateModel(model);

            File liveRoot = new File(appFilesDir, "voice");
            File backup = new File(appFilesDir, "voice-install-backup");
            deleteRecursively(backup);
            if (liveRoot.exists() && !liveRoot.renameTo(backup)) {
                throw new IllegalStateException("Cannot move previous voice package to backup");
            }
            if (!stagingRoot.renameTo(liveRoot)) {
                if (backup.exists()) backup.renameTo(liveRoot);
                throw new IllegalStateException("Cannot activate new voice package");
            }
            deleteRecursively(backup);
            return extracted;
        } catch (Exception error) {
            deleteRecursively(stagingRoot);
            throw error;
        }
    }

    private static void validateModel(File voice) throws Exception {
        File metadata = new File(voice, "voice_metadata");
        File hmm = new File(voice, "hmm");
        if (!metadata.isFile() || metadata.length() == 0) {
            throw new IllegalArgumentException("KHM R8 voice_metadata missing");
        }
        if (!hmm.isDirectory()) throw new IllegalArgumentException("KHM R8 HMM folder missing");

        File[] files = hmm.listFiles();
        if (files == null || files.length < 10) {
            throw new IllegalArgumentException("KHM R8 HMM resources incomplete");
        }
        boolean pipeline = false;
        for (File file : files) {
            if (file.isFile() && file.length() > 0
                    && file.getName().toLowerCase(java.util.Locale.ROOT).contains("pipeline")) {
                pipeline = true;
                break;
            }
        }
        if (!pipeline) throw new IllegalArgumentException("KHM R8 pipeline resource missing");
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
