package com.musictwin.algorithms;

import java.util.*;

public final class DFS {
    private DFS() {}

    public static Set<Integer> traverse(Graph graph, int start) {
        Set<Integer> visited = new LinkedHashSet<>();
        if (graph.vertices().contains(start)) {
            visit(graph, start, visited, new ArrayList<>());
        }
        return visited;
    }

    public static List<List<Integer>> components(Graph graph) {
        Set<Integer> visited = new HashSet<>();
        List<List<Integer>> components = new ArrayList<>();
        for (int vertex : graph.vertices()) {
            if (!visited.contains(vertex)) {
                List<Integer> component = new ArrayList<>();
                visit(graph, vertex, visited, component);
                components.add(component);
            }
        }
        return components;
    }

    private static void visit(Graph graph, int start, Set<Integer> visited, List<Integer> component) {
        Deque<Integer> pending = new ArrayDeque<>();
        pending.push(start);
        visited.add(start);
        while (!pending.isEmpty()) {
            int vertex = pending.pop();
            component.add(vertex);
            for (Graph.Neighbor neighbor : graph.neighbors(vertex)) {
                if (visited.add(neighbor.userId())) {
                    pending.push(neighbor.userId());
                }
            }
        }
    }
}
