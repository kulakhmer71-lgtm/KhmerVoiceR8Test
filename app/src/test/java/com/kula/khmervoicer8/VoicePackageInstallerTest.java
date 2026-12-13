package com.kula.khmervoicer8;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.Random;
import java.util.zip.ZipOutputStream;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class VoicePackageInstallerTest {
    private static final String ROOT = "km-kh-x-khm_8/";

    @Rule
    public TemporaryFolder temporary = new TemporaryFolder();

    @Test
    public void acceptsExpectedR8Metadata() throws Exception {
        File metadata = temporary.newFile("voice_metadata");
        try (FileOutputStream output = new FileOutputStream(metadata)) {
            output.write(validMetadata());
        }
        assertTrue(VoicePackageInstaller.isKhmR8Metadata(metadata));
    }

    @Test
    public void rejectsWrongRevisionAndTruncatedMetadata() throws Exception {
        File metadata = temporary.newFile("bad_metadata");
        try (FileOutputStream output = new FileOutputStream(metadata)) {
            output.write(new byte[] { 0x18, 0x07 });
        }
        assertFalse(VoicePackageInstaller.isKhmR8Metadata(metadata));

        try (FileOutputStream output = new FileOutputStream(metadata)) {
            output.write(new byte[] { 0x18, (byte) 0x80 });
        }
        assertFalse(VoicePackageInstaller.isKhmR8Metadata(metadata));
    }

    @Test
    public void installsCompleteR8PackageWithTopLevelDirectoryEntry() throws Exception {
        File archive = createArchive("complete.zip", completeEntries());
        File appFiles = temporary.newFolder("app-files");

        int extracted = VoicePackageInstaller.install(archive, appFiles);

        assertEquals(18, extracted);
        File installed = new File(appFiles, "voice/" + ROOT);
        assertTrue(new File(installed, "voice_metadata").isFile());
        assertTrue(new File(installed, "hmm/pipeline").isFile());
        assertTrue(new File(installed,
                "hmm/greco_hmm_voice_km_kh_khm_android_22050_phoneme_mcep_swop_ap_msd_bin_8bit.voice")
                .isFile());
    }

    @Test
    public void installsOfficialArchiveWithModelFilesAtZipRoot() throws Exception {
        String[] wrapped = completeEntries();
        String[] direct = new String[wrapped.length - 1];
        int index = 0;
        for (String entry : wrapped) {
            if (!entry.equals(ROOT)) {
                direct[index++] = entry.substring(ROOT.length());
            }
        }
        File archive = createArchive("official-root-layout.zvoice", direct);
        File appFiles = temporary.newFolder("direct-root-app-files");

        int extracted = VoicePackageInstaller.install(archive, appFiles);

        assertEquals(18, extracted);
        File installed = new File(appFiles, "voice/" + ROOT);
        assertTrue(new File(installed, "voice_metadata").isFile());
        assertTrue(new File(installed, "hmm/pipeline").isFile());
        assertTrue(new File(installed,
                "hmm/greco_hmm_voice_km_kh_khm_android_22050_phoneme_mcep_swop_ap_msd_bin_8bit.voice")
                .isFile());
    }

    @Test
    public void rejectsTraversalAndKeepsExistingInstalledVoice() throws Exception {
        File appFiles = temporary.newFolder("protected-app-files");
        File valid = createArchive("valid.zip", completeEntries());
        VoicePackageInstaller.install(valid, appFiles);

        File installedMetadata = new File(appFiles,
                "voice/km-kh-x-khm_8/voice_metadata");
        assertTrue(installedMetadata.isFile());

        File malicious = createArchive("malicious.zip",
                new String[] { ROOT, ROOT + "padding.bin", ROOT + "../escape.txt" });
        try {
            VoicePackageInstaller.install(malicious, appFiles);
            fail("Path traversal archive should be rejected");
        } catch (SecurityException expected) {
            // Expected: traversal is rejected before extraction.
        }

        assertTrue(installedMetadata.isFile());
        assertFalse(new File(appFiles, "escape.txt").exists());
    }

    @Test
    public void rejectsPackageWithInvalidBlexSignature() throws Exception {
        File archive = createArchive("bad-blex.zip", completeEntries(), true);
        File appFiles = temporary.newFolder("bad-blex-app-files");
        try {
            VoicePackageInstaller.install(archive, appFiles);
            fail("Invalid BLEX signature should be rejected");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("BLEX"));
        }
        assertFalse(new File(appFiles, "voice").exists());
    }

    @Test
    public void rejectsIncompletePackageWithoutReplacingExistingVoice() throws Exception {
        File appFiles = temporary.newFolder("rollback-app-files");
        File valid = createArchive("valid-for-rollback.zip", completeEntries());
        VoicePackageInstaller.install(valid, appFiles);

        File incomplete = createArchive("incomplete.zip",
                new String[] { ROOT, ROOT + "voice_metadata" });
        try {
            VoicePackageInstaller.install(incomplete, appFiles);
            fail("Incomplete package should be rejected");
        } catch (IllegalArgumentException expected) {
            // Expected: required R8 resources are missing.
        }

        assertTrue(new File(appFiles, "voice/km-kh-x-khm_8/voice_metadata").isFile());
        assertFalse(new File(appFiles, "voice-install-staging").exists());
    }

    private static String[] completeEntries() {
        return new String[] {
            ROOT,
            ROOT + "voice_metadata",
            ROOT + "hmm/",
            ROOT + "hmm/voice_metadata",
            ROOT + "hmm/project_hq",
            ROOT + "hmm/pipeline",
            ROOT + "hmm/phonology.pb",
            ROOT + "hmm/phonology.cfg",
            ROOT + "hmm/engine_config_km_kh.pb",
            ROOT + "hmm/phoneme_hmm.params",
            ROOT + "hmm/compile_hmm_phoneme.cfg",
            ROOT + "hmm/engine_hmm_22050_vocaine-embedded_mcep.cfg",
            ROOT + "hmm/greco_hmm_voice_km_kh_khm_android_22050_phoneme_mcep_swop_ap_msd_bin_8bit.voice",
            ROOT + "hmm/g2p_m3_syls0_stress0_km-KH.fst",
            ROOT + "hmm/compressed_lexicon_km_kh.blex",
            ROOT + "hmm/rewrite_android.far",
            ROOT + "hmm/tokenize_and_classify_android.far",
            ROOT + "hmm/verbalize_android.far",
            ROOT + "hmm/km_verbalize_spec.pb",
            ROOT + "hmm/textnorm_params.pb"
        };
    }

    private File createArchive(String name, String[] entries) throws Exception {
        return createArchive(name, entries, false);
    }

    private File createArchive(String name, String[] entries, boolean corruptBlex)
            throws Exception {
        File archive = new File(temporary.getRoot(), name);
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(archive))) {
            for (String entryName : entries) {
                zip.putNextEntry(new ZipEntry(entryName));
                if (!entryName.endsWith("/")) {
                    if (entryName.equals("voice_metadata")
                            || entryName.endsWith("/voice_metadata")) {
                        zip.write(validMetadata());
                    } else if (entryName.endsWith("padding.bin")) {
                        byte[] padding = new byte[2048];
                        new Random(7).nextBytes(padding);
                        zip.write(padding);
                    } else if (entryName.endsWith(".voice")) {
                        zip.write("PHONETIC-ARTS3".getBytes(StandardCharsets.US_ASCII));
                    } else if (entryName.endsWith(".fst")) {
                        zip.write(new byte[] {(byte) 0xd6, (byte) 0xfd, (byte) 0xb2, 0x7e});
                    } else if (entryName.endsWith(".blex")) {
                        zip.write((corruptBlex ? "INVALID" : "PHONETIC_ARTS lexicon\nFormat 05\n")
                                .getBytes(StandardCharsets.US_ASCII));
                    } else if (entryName.endsWith(".far")) {
                        zip.write(new byte[] {0x5c, (byte) 0xf3, (byte) 0xb2, 0x7e});
                    } else {
                        zip.write("resource".getBytes(StandardCharsets.UTF_8));
                    }
                }
                zip.closeEntry();
            }
        }
        return archive;
    }

    private static byte[] validMetadata() throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        output.write(0x18); // field 3, varint: revision
        output.write(0x08);
        writeStringField(output, 9, "km-kh-x-khm");
        writeStringField(output, 14, "km-KH");
        return output.toByteArray();
    }

    private static void writeStringField(ByteArrayOutputStream output, int field, String value)
            throws Exception {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        output.write((field << 3) | 2);
        output.write(bytes.length);
        output.write(bytes);
    }
}
