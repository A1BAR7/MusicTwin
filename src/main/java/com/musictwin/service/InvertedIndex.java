package com.musictwin.service;

import com.musictwin.algorithms.SymbolTable;
import com.musictwin.model.UserProfile;

import java.util.ArrayList;
import java.util.List;

public final class InvertedIndex {
    // Store the user's position and the artist's weight rank, both zero-based.
    public record Posting(int userIndex, int rank) {}

    private final SymbolTable<Integer, List<Posting>> byArtist = new SymbolTable<>();

    public InvertedIndex(List<UserProfile> users, int topK) {
        for (int index = 0; index < users.size(); index++) {
            List<Integer> favorites = users.get(index).topArtists(topK);
            for (int rank = 0; rank < favorites.size(); rank++) {
                int artist = favorites.get(rank);
                List<Posting> postings = byArtist.get(artist);
                if (postings == null) {
                    postings = new ArrayList<>();
                    byArtist.put(artist, postings);
                }
                postings.add(new Posting(index, rank));
            }
        }
    }

    public List<Posting> listeners(int artistId) {
        List<Posting> postings = byArtist.get(artistId);
        return postings == null ? List.of() : postings;
    }
}
