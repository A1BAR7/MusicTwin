package com.musictwin.model;

import java.util.Comparator;

public record Match(int userId, double similarity) {
    public static final Comparator<Match> RANKING = Comparator
            .comparingDouble(Match::similarity).reversed().thenComparingInt(Match::userId);
}
