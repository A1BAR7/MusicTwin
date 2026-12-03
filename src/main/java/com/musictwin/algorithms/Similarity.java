package com.musictwin.algorithms;

import java.util.Set;

public enum Similarity {
    JACCARD, COSINE;

    public double score(Set<Integer> selected, Iterable<Integer> profile, int profileSize) {
        int shared = 0;
        for (int artist : profile) {
            if (selected.contains(artist)) {
                shared++;
            }
        }
        return fromOverlap(shared, selected.size(), profileSize);
    }

    public double fromOverlap(int shared, int firstSize, int secondSize) {
        if (shared == 0) {
            return 0;
        }
        return switch (this) {
            case JACCARD -> (double) shared / (firstSize + secondSize - shared);
            case COSINE -> shared / Math.sqrt((double) firstSize * secondSize);
        };
    }
}
