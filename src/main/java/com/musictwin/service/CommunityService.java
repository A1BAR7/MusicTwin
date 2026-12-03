package com.musictwin.service;

import com.musictwin.algorithms.Graph;
import com.musictwin.algorithms.QuickSort;
import com.musictwin.algorithms.Similarity;
import com.musictwin.algorithms.UnionFind;
import com.musictwin.model.Edge;
import com.musictwin.model.UserProfile;

import java.util.*;

public final class CommunityService {
    public record Community(int id, int size, List<Integer> members) {}
    public record Communities(int communityCount, Community largestCommunity,
                              List<Community> communities, Map<Integer, Integer> membership) {}

    private CommunityService() {}

    public static Graph buildGraph(List<UserProfile> users, InvertedIndex index, int topK, double threshold) {
        if (topK <= 0 || !(threshold > 0 && threshold <= 1)) {
            throw new IllegalArgumentException("Graph Top-K must be positive and threshold must be in (0, 1].");
        }
        Graph graph = new Graph();
        for (UserProfile user : users) {
            graph.addVertex(user.id());
        }

        int[] shared = new int[users.size()];
        int[] candidates = new int[users.size()];
        for (int first = 0; first < users.size(); first++) {
            UserProfile source = users.get(first);
            List<Integer> favorites = source.topArtists(topK);
            int candidateCount = 0;
            for (int artist : favorites) {
                for (var posting : index.listeners(artist)) {
                    int second = posting.userIndex();
                    // Compare each unordered pair once and use only graph Top-K preferences.
                    if (second > first && posting.rank() < topK) {
                        if (shared[second]++ == 0) {
                            candidates[candidateCount++] = second;
                        }
                    }
                }
            }
            for (int i = 0; i < candidateCount; i++) {
                int second = candidates[i];
                UserProfile target = users.get(second);
                double similarity = Similarity.JACCARD.fromOverlap(shared[second],
                        favorites.size(), Math.min(topK, target.artists().size()));
                if (similarity >= threshold) {
                    graph.addEdge(source.id(), target.id(), similarity);
                }
                shared[second] = 0;
            }
        }
        return graph;
    }

    public static List<List<Integer>> unionFindComponents(Graph graph) {
        // Dataset IDs can have gaps. Union-Find uses consecutive array positions.
        Map<Integer, Integer> indices = new HashMap<>();
        for (int vertex : graph.vertices()) {
            indices.put(vertex, indices.size());
        }
        UnionFind unionFind = new UnionFind(indices.size());
        for (Edge edge : graph.edges()) {
            unionFind.union(indices.get(edge.first()), indices.get(edge.second()));
        }
        Map<Integer, List<Integer>> components = new LinkedHashMap<>();
        for (int vertex : graph.vertices()) {
            int root = unionFind.find(indices.get(vertex));
            components.computeIfAbsent(root, key -> new ArrayList<>()).add(vertex);
        }
        return new ArrayList<>(components.values());
    }

    public static Communities describe(List<List<Integer>> components) {
        Map<Integer, Integer> membership = new LinkedHashMap<>();
        List<Community> communities = new ArrayList<>();
        Community largest = null;
        for (List<Integer> members : components) {
            // The minimum user ID makes the community label independent of traversal order.
            int id = Collections.min(members);
            for (int member : members) {
                membership.put(member, id);
            }
            Community community = new Community(id, members.size(), List.copyOf(members));
            communities.add(community);
            if (largest == null || community.size() > largest.size()
                    || (community.size() == largest.size() && community.id() < largest.id())) {
                largest = community;
            }
        }
        Community[] ranked = communities.toArray(Community[]::new);
        QuickSort.sort(ranked, Comparator.comparingInt(Community::size).reversed().thenComparingInt(Community::id));
        return new Communities(components.size(), largest, List.of(ranked),
                Collections.unmodifiableMap(membership));
    }
}
