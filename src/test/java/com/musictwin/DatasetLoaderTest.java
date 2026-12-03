package com.musictwin;

import com.musictwin.service.DatasetLoader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DatasetLoaderTest {
    @TempDir Path directory;

    @Test
    void parsesUtf8HeadersTabsAndRanksArtistsByListeningWeightThenId() throws IOException {
        writeArtists();
        Files.writeString(directory.resolve("user_artists.dat"),
                "userID\tartistID\tweight\r\n30\t2\t10\r\n30\t1\t10\r\n30\t3\t90\r\n");
        DatasetLoader dataset = new DatasetLoader(directory);
        assertEquals("Björk & Gäste", dataset.artist(1).name());
        assertEquals("Sigur Rós", dataset.artist(2).name());
        assertEquals(List.of(3, 1, 2), dataset.user(30).artists());
        assertEquals("Listener 30", dataset.user(30).displayName());
        assertEquals(3, dataset.listeningRecords());
    }

    @Test
    void missingFilesProvideSetupInstructions() {
        IOException error = assertThrows(IOException.class, () -> new DatasetLoader(directory));
        assertTrue(error.getMessage().contains("artists.dat and user_artists.dat"));
        assertTrue(error.getMessage().contains("README.md"));
    }

    @Test
    void unknownArtistIsReportedWithFileAndLine() throws IOException {
        writeArtists();
        Files.writeString(directory.resolve("user_artists.dat"), "userID\tartistID\tweight\n30\t7\t10\n");
        IOException error = assertThrows(IOException.class, () -> new DatasetLoader(directory));
        assertTrue(error.getMessage().contains("user_artists.dat at line 2"));
    }

    private void writeArtists() throws IOException {
        Files.writeString(directory.resolve("artists.dat"),
                "\uFEFFid\tname\turl\tpictureURL\n1\tBjörk & Gäste\told-url\t\n"
                        + "2\tSigur Rós\told-url\t\n3\tartist name\told-url\t");
    }
}
