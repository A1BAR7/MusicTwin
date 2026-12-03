package com.musictwin.service;

import com.musictwin.algorithms.QuickSort;
import com.musictwin.algorithms.SymbolTable;
import com.musictwin.model.Artist;
import com.musictwin.model.UserProfile;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public final class DatasetLoader {
    private record Listening(int artistId, int weight) {}

    private final SymbolTable<Integer, Artist> artistsById = new SymbolTable<>();
    private final SymbolTable<Integer, UserProfile> usersById = new SymbolTable<>();
    private List<Artist> artists;
    private List<UserProfile> users;
    private int listeningRecords;

    public DatasetLoader(Path directory) throws IOException {
        Path artistsFile = directory.resolve("artists.dat");
        Path listeningFile = directory.resolve("user_artists.dat");
        if (!Files.isRegularFile(artistsFile) || !Files.isRegularFile(listeningFile)) {
            throw new IOException("Place artists.dat and user_artists.dat from the GroupLens "
                    + "HetRec 2011 Last.fm 2K download in " + directory.toAbsolutePath()
                    + ". See README.md for the download link.");
        }
        loadArtists(artistsFile);
        loadUsers(listeningFile);
    }

    private void loadArtists(Path file) throws IOException {
        List<Artist> loaded = new ArrayList<>();
        try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            checkHeader(reader, file, "id\tname\turl\tpictureURL");
            String line;
            int row = 1;
            while ((line = reader.readLine()) != null) {
                row++;
                if (line.isBlank()) {
                    continue;
                }
                String[] fields = line.split("\t", 4);
                int id = number(fields[0], file, row);
                if (fields.length != 4 || fields[1].isBlank() || artistsById.containsKey(id)) {
                    throw invalidRow(file, row);
                }
                Artist artist = new Artist(id, fields[1]);
                artistsById.put(id, artist);
                loaded.add(artist);
            }
        }
        Artist[] ordered = loaded.toArray(Artist[]::new);
        QuickSort.sort(ordered, Comparator.comparing(Artist::name, String.CASE_INSENSITIVE_ORDER)
                .thenComparingInt(Artist::id));
        artists = List.of(ordered);
    }

    private void loadUsers(Path file) throws IOException {
        Map<Integer, List<Listening>> histories = new TreeMap<>();
        Map<Integer, Set<Integer>> seenArtists = new HashMap<>();
        try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            checkHeader(reader, file, "userID\tartistID\tweight");
            String line;
            int row = 1;
            while ((line = reader.readLine()) != null) {
                row++;
                if (line.isBlank()) {
                    continue;
                }
                String[] fields = line.split("\t", -1);
                if (fields.length != 3) {
                    throw invalidRow(file, row);
                }
                int userId = number(fields[0], file, row);
                int artistId = number(fields[1], file, row);
                int weight = number(fields[2], file, row);
                if (!artistsById.containsKey(artistId)
                        || !seenArtists.computeIfAbsent(userId, key -> new HashSet<>()).add(artistId)) {
                    throw invalidRow(file, row);
                }
                histories.computeIfAbsent(userId, key -> new ArrayList<>()).add(new Listening(artistId, weight));
                listeningRecords++;
            }
        }
        List<UserProfile> loaded = new ArrayList<>();
        Comparator<Listening> order = Comparator.comparingInt(Listening::weight).reversed()
                .thenComparingInt(Listening::artistId);
        for (var history : histories.entrySet()) {
            Listening[] ranked = history.getValue().toArray(Listening[]::new);
            QuickSort.sort(ranked, order);
            List<Integer> ids = new ArrayList<>(ranked.length);
            for (Listening listening : ranked) {
                ids.add(listening.artistId());
            }
            UserProfile user = new UserProfile(history.getKey(), ids);
            usersById.put(user.id(), user);
            loaded.add(user);
        }
        users = List.copyOf(loaded);
    }

    private static void checkHeader(BufferedReader reader, Path file, String expected) throws IOException {
        String header = reader.readLine();
        if (header == null || !expected.equals(header.startsWith("\uFEFF") ? header.substring(1) : header)) {
            throw new IOException("Unexpected tab-separated header in " + file);
        }
    }

    private static int number(String value, Path file, int row) throws IOException {
        try {
            int number = Integer.parseInt(value);
            if (number > 0) {
                return number;
            }
        } catch (NumberFormatException ignored) {
            // Report the file and row to make malformed input easy to locate.
        }
        throw invalidRow(file, row);
    }

    private static IOException invalidRow(Path file, int row) {
        return new IOException("Invalid, duplicate, or unknown value in " + file + " at line " + row);
    }

    public Artist artist(int id) { return artistsById.get(id); }
    public UserProfile user(int id) { return usersById.get(id); }
    public List<Artist> artists() { return artists; }
    public List<UserProfile> users() { return users; }
    public int listeningRecords() { return listeningRecords; }
}
