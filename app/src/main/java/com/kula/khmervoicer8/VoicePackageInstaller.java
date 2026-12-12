package com.kula.khmervoicer8;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Safely unpacks the downloaded .zvoice ZIP into app-private storage. */
final class VoicePackageInstaller {
    private VoicePackageInstaller() {}

    static int install(File archive, File appFilesDir) throws Exception {
        File destination = new File(appFilesDir, "voice");
        if (!destination.exists() && !destination.mkdirs()) {
            throw new IllegalStateException("Cannot create voice directory");
        }
        String root = destination.getCanonicalPath() + File.separator;
        int extracted = 0;
        byte[] buffer = new byte[8192];
        try (InputStream input = new FileInputStream(archive);
             ZipInputStream zip = new ZipInputStream(input)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                File target = new File(destination, entry.getName());
                String canonical = target.getCanonicalPath();
                if (!canonical.startsWith(root) && !canonical.equals(destination.getCanonicalPath())) {
                    throw new SecurityException("Unsafe archive path");
                }
                if (entry.isDirectory()) {
                    if (!target.exists() && !target.mkdirs()) {
                        throw new IllegalStateException("Cannot create voice folder");
                    }
                } else {
                    File parent = target.getParentFile();
                    if (parent != null && !parent.exists() && !parent.mkdirs()) {
                        throw new IllegalStateException("Cannot create voice subfolder");
                    }
                    try (FileOutputStream output = new FileOutputStream(target)) {
                        int count;
                        while ((count = zip.read(buffer)) != -1) {
                            output.write(buffer, 0, count);
                        }
                    }
                    extracted++;
                }
                zip.closeEntry();
            }
        }
        File marker = new File(destination, "km-kh-x-khm_8/voice_metadata");
        if (!marker.isFile()) throw new IllegalArgumentException("Khmer R8 voice_metadata missing");
        return extracted;
    }
}
