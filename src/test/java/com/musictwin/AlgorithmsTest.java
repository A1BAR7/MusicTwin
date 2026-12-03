package com.musictwin;

import com.musictwin.algorithms.*;
import com.musictwin.model.Edge;
import com.musictwin.model.Match;
import com.musictwin.model.UserProfile;
import com.musictwin.service.CommunityService;
import com.musictwin.service.InvertedIndex;
import com.musictwin.service.MatchingService;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class AlgorithmsTest {
    @Test
    void symbolTableHandlesCollisionsUpdatesResizingAndDeletion() {
        SymbolTable<Integer, String> table = new SymbolTable<>();
        for (int i = 0; i < 150; i++) {
            table.put(i * 16, "entry " + i);
        }
        assertEquals(150, table.size());
        for (int i = 0; i < 150; i++) {
            assertEquals("entry " + i, table.get(i * 16));
        }
        table.put(16, null);
        assertTrue(table.containsKey(16));
        assertEquals(150, table.size());
        assertEquals("entry 0", table.remove(0));
        assertFalse(table.containsKey(0));
        assertEquals("entry 32", table.get(32 * 16));
        assertNull(table.remove(16));
        assertFalse(table.containsKey(16));
        assertNull(table.remove(-20));
        assertEquals(148, table.size());
    }

    @Test
    void jaccardUsesIntersectionOverUnionAndHandlesEmptyProfiles() {
        assertEquals(0.25, Similarity.JACCARD.score(Set.of(1, 2, 3), List.of(2, 4), 2), 1e-12);
        assertEquals(1, Similarity.JACCARD.score(Set.of(1), List.of(1), 1));
        assertEquals(0, Similarity.JACCARD.score(Set.of(), List.of(), 0));
    }

    @Test
    void cosineUsesBinaryVectorsAndHandlesEmptyProfiles() {
        assertEquals(1 / Math.sqrt(6), Similarity.COSINE.score(Set.of(1, 2, 3), List.of(2, 4), 2), 1e-12);
        assertEquals(0, Similarity.COSINE.score(Set.of(1), List.of(), 0));
        assertEquals(0, Similarity.COSINE.score(Set.of(1), List.of(2), 1));
    }

    @Test
    void sortsAgreeAndBreakScoreTiesByAscendingUserId() {
        Match[] quick = {new Match(5, .5), new Match(3, .8), new Match(7, .2), new Match(2, .8)};
        Match[] merge = quick.clone();
        Match[] expected = {new Match(2, .8), new Match(3, .8), new Match(5, .5), new Match(7, .2)};
        assertTrue(QuickSort.sort(quick, Match.RANKING) > 0);
        assertTrue(MergeSort.sort(merge, Match.RANKING) > 0);
        assertArrayEquals(expected, quick);
        assertArrayEquals(quick, merge);
        assertEquals(0, QuickSort.sort(new Match[0], Match.RANKING));
        assertEquals(0, MergeSort.sort(new Match[]{expected[0]}, Match.RANKING));
    }

    @Test
    void sortsHandleRepeatedValuesAndUnevenPartitions() {
        Random random = new Random(222);
        for (int length = 0; length < 150; length++) {
            Integer[] data = new Integer[length];
            for (int i = 0; i < data.length; i++) {
                data[i] = random.nextInt(20);
            }
            Integer[] merged = data.clone();
            Integer[] expected = data.clone();
            Arrays.sort(expected);
            QuickSort.sort(data, Integer::compare);
            MergeSort.sort(merged, Integer::compare);
            assertArrayEquals(expected, data);
            assertArrayEquals(expected, merged);
        }
    }

    @Test
    void graphHasTwoDirectionsAndDfsIncludesIsolatedVertices() {
        Graph graph = graph();
        assertEquals(List.of(new Graph.Neighbor(10, .6), new Graph.Neighbor(48, .9)), graph.neighbors(24));
        assertEquals(5, graph.vertexCount());
        assertEquals(3, graph.edgeCount());
        assertEquals(Set.of(10, 24, 48, 60), DFS.traverse(graph, 48));
        assertEquals(Set.of(100), DFS.traverse(graph, 100));
        assertTrue(DFS.traverse(graph, 404).isEmpty());
        assertEquals(2, DFS.components(graph).size());
    }

    @Test
    void unionFindTracksComponentsAndMatchesDfsMembership() {
        UnionFind unionFind = new UnionFind(5);
        unionFind.union(0, 1);
        unionFind.union(2, 3);
        unionFind.union(1, 3);
        unionFind.union(0, 2);
        assertTrue(unionFind.connected(0, 3));
        assertFalse(unionFind.connected(3, 4));
        assertEquals(2, unionFind.count());
        Graph graph = graph();
        var dfs = CommunityService.describe(DFS.components(graph));
        var union = CommunityService.describe(CommunityService.unionFindComponents(graph));
        assertEquals(dfs.membership(), union.membership());
        assertEquals(4, union.largestCommunity().size());
        assertEquals(10, union.membership().get(60));
        assertEquals(100, union.membership().get(100));
    }

    @Test
    void greedySelectsStrongestEdgeWithoutReusingListeners() {
        Graph graph = graph();
        var result = GreedyMatching.bySimilarity(graph);
        assertEquals(List.of(new Edge(24, 48, .9)), result.pairs());
        assertEquals(2, result.matchedUsers());
        assertEquals(3, result.unmatchedUsers());
        assertEquals(.9, result.averageSimilarity(), 1e-12);
        assertEquals(.9, result.totalSimilarity(), 1e-12);
        assertEquals(List.of(new Edge(10, 24, .6), new Edge(48, 60, .5)),
                GreedyMatching.firstAvailable(graph).pairs());
        assertEquals(0, GreedyMatching.bySimilarity(new Graph()).averageSimilarity());
    }

    @Test
    void graphThresholdIsInclusiveAndRebuildingSplitsComponents() {
        List<UserProfile> users = List.of(user(15, 1, 2, 3), user(18, 3, 2, 1), user(23, 7, 2, 3));
        InvertedIndex index = new InvertedIndex(users, 3);
        Graph graph = CommunityService.buildGraph(users, index, 2, 1.0 / 3);
        assertEquals(3, graph.edgeCount());
        assertEquals(1, CommunityService.unionFindComponents(graph).size());
        Graph strict = CommunityService.buildGraph(users, index, 2, .34);
        assertEquals(0, strict.edgeCount());
        assertEquals(3, CommunityService.unionFindComponents(strict).size());
        assertThrows(IllegalArgumentException.class, () -> CommunityService.buildGraph(users, index, 2, 0));
    }

    @Test
    void searchesUseTheSameTopKAndExcludeTheSourceListener() {
        List<UserProfile> users = List.of(user(7, 5, 6, 7, 8, 9, 1), user(42, 1, 2, 8, 9, 10),
                user(15, 3, 4, 5, 6, 7), user(60, 1, 2, 3, 4, 5), user(61, 4));
        var matcher = new MatchingService(users, new InvertedIndex(users, 20));
        Set<Integer> selected = Set.of(1, 2, 3, 4, 5);
        for (Similarity method : Similarity.values()) {
            var brute = matcher.ranked(selected, method, false, 60);
            var indexed = matcher.ranked(selected, method, true, 60);
            assertEquals(4, brute.candidatesChecked());
            assertEquals(4, indexed.candidatesChecked());
            assertArrayEquals(brute.matches(), indexed.matches());
            assertEquals(Set.of(7, 15, 42, 61), Arrays.stream(indexed.matches())
                    .map(Match::userId).collect(java.util.stream.Collectors.toSet()));
            for (Match match : indexed.matches()) {
                assertTrue(match.similarity() > 0 && match.similarity() <= 1);
            }
        }
        var oneArtist = matcher.ranked(Set.of(1), Similarity.JACCARD, true, 60);
        assertArrayEquals(new Match[]{new Match(42, 1)}, oneArtist.matches());
        assertEquals(1, oneArtist.candidatesChecked());
        assertEquals(0, matcher.ranked(Set.of(70), Similarity.JACCARD, true, 0).matches().length);
        assertEquals(List.of(8, 9, 10), MatchingService.recommendations(users.get(1), selected, 5));
    }

    private static UserProfile user(int id, Integer... artists) {
        return new UserProfile(id, List.of(artists));
    }

    private static Graph graph() {
        Graph graph = new Graph();
        graph.addEdge(10, 24, .6);
        graph.addEdge(24, 48, .9);
        graph.addEdge(48, 60, .5);
        graph.addVertex(100);
        return graph;
    }
}
