package com.musictwin.algorithms;

import com.musictwin.model.Edge;

import java.util.*;

public final class GreedyMatching {
    public record Result(List<Edge> pairs, int matchedUsers, int unmatchedUsers,
                         double averageSimilarity, double totalSimilarity) {}

    private GreedyMatching() {}

    public static Result bySimilarity(Graph graph) {
        Edge[] ranked = graph.edges().toArray(Edge[]::new);
        MergeSort.sort(ranked, Edge.RANKING);
        return selectPairs(graph.vertexCount(), Arrays.asList(ranked));
    }

    public static Result firstAvailable(Graph graph) {
        return selectPairs(graph.vertexCount(), graph.edges());
    }

    private static Result selectPairs(int userCount, Iterable<Edge> edges) {
        List<Edge> pairs = new ArrayList<>();
        Set<Integer> matched = new HashSet<>();
        double total = 0;
        for (Edge edge : edges) {
            if (!matched.contains(edge.first()) && !matched.contains(edge.second())) {
                matched.add(edge.first());
                matched.add(edge.second());
                pairs.add(edge);
                total += edge.similarity();
            }
        }
        double average = pairs.isEmpty() ? 0 : total / pairs.size();
        return new Result(List.copyOf(pairs), matched.size(), userCount - matched.size(), average, total);
    }
}
