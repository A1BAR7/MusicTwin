package com.musictwin.model;

import java.util.List;

public record UserProfile(int id, List<Integer> artists) {
    public UserProfile {
        artists = List.copyOf(artists);
    }

    public List<Integer> topArtists(int limit) {
        return artists.subList(0, Math.min(limit, artists.size()));
    }

    public String displayName() {
        return "Listener " + id;
    }
}
