package com.musictwin.model;

import java.util.Comparator;

public record Edge(int first, int second, double similarity) {
    public static final Comparator<Edge> RANKING = Comparator
            .comparingDouble(Edge::similarity).reversed()
            .thenComparingInt(Edge::first).thenComparingInt(Edge::second);
}
