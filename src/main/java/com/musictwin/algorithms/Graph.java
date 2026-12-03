package com.musictwin.algorithms;

import com.musictwin.model.Edge;

import java.util.*;

public final class Graph {
    public record Neighbor(int userId, double similarity) {}

    private final Map<Integer, List<Neighbor>> adjacencies = new LinkedHashMap<>();
    private final List<Edge> edges = new ArrayList<>();

    public void addVertex(int userId) {
        adjacencies.putIfAbsent(userId, new ArrayList<>());
    }

    // The caller supplies each unordered pair at most once.
    public void addEdge(int a, int b, double similarity) {
        if (a == b || !(similarity > 0 && similarity <= 1)) {
            throw new IllegalArgumentException("An edge needs distinct vertices and a weight in (0, 1].");
        }
        int first = Math.min(a, b);
        int second = Math.max(a, b);
        addVertex(first);
        addVertex(second);
        adjacencies.get(first).add(new Neighbor(second, similarity));
        adjacencies.get(second).add(new Neighbor(first, similarity));
        edges.add(new Edge(first, second, similarity));
    }

    public List<Neighbor> neighbors(int userId) {
        return Collections.unmodifiableList(adjacencies.getOrDefault(userId, List.of()));
    }

    public Set<Integer> vertices() { return Collections.unmodifiableSet(adjacencies.keySet()); }
    public List<Edge> edges() { return Collections.unmodifiableList(edges); }
    public int vertexCount() { return adjacencies.size(); }
    public int edgeCount() { return edges.size(); }
}
