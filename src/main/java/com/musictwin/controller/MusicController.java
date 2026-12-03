package com.musictwin.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.musictwin.algorithms.DFS;
import com.musictwin.algorithms.Graph;
import com.musictwin.algorithms.GreedyMatching;
import com.musictwin.algorithms.Similarity;
import com.musictwin.model.Artist;
import com.musictwin.model.Edge;
import com.musictwin.model.Match;
import com.musictwin.model.UserProfile;
import com.musictwin.service.CommunityService;
import com.musictwin.service.DatasetLoader;
import com.musictwin.service.InvertedIndex;
import com.musictwin.service.MatchingService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.nio.file.Path;
import java.util.*;

@RestController
@RequestMapping("/api")
public class MusicController {
    public enum Search { INDEXED, BRUTE_FORCE }

    public record ListenerMatch(int userId, String displayName, double similarity, int communityId,
                                List<Artist> commonArtists, List<Artist> favoriteArtists,
                                List<Artist> recommendedArtists) {}
    public record MatchResponse(List<ListenerMatch> matches, double executionMs, int candidatesChecked,
                                Search search, Similarity similarity) {}
    public record DatasetStats(int users, int artists, int listeningRecords) {}
    public record Vertex(int userId, String displayName, int communityId) {}
    public record GraphResponse(DatasetStats dataset, int vertexCount, int edgeCount, int isolatedUsers,
                                int topK, double threshold, List<Vertex> vertices, List<Edge> edges) {}

    private final DatasetLoader dataset;
    private final MatchingService matcher;
    private final CommunityService.Communities communities;
    private final GreedyMatching.Result pairs;
    private final GraphResponse graphResponse;

    public MusicController(@Value("${musictwin.data-directory}") String directory,
                           @Value("${musictwin.graph.top-k}") int topK,
                           @Value("${musictwin.graph.threshold}") double threshold) throws IOException {
        if (topK <= 0) {
            throw new IllegalArgumentException("musictwin.graph.top-k must be positive");
        }
        dataset = new DatasetLoader(Path.of(directory));
        InvertedIndex index = new InvertedIndex(dataset.users(), Math.max(topK, MatchingService.MAX_SELECTION));
        matcher = new MatchingService(dataset.users(), index);
        Graph graph = CommunityService.buildGraph(dataset.users(), index, topK, threshold);
        communities = CommunityService.describe(CommunityService.unionFindComponents(graph));
        if (!communities.membership().equals(CommunityService.describe(DFS.components(graph)).membership())) {
            throw new IllegalStateException("DFS and Union-Find disagree on community membership");
        }
        pairs = GreedyMatching.bySimilarity(graph);
        graphResponse = summarizeGraph(graph, topK, threshold);
    }

    @GetMapping("/artists")
    public List<Artist> artists(@RequestParam(defaultValue = "") String search) {
        String query = search.strip().toLowerCase(Locale.ROOT);
        List<Artist> found = new ArrayList<>();
        for (Artist artist : dataset.artists()) {
            if (artist.name().toLowerCase(Locale.ROOT).contains(query)) {
                found.add(artist);
                if (found.size() == 30) {
                    break;
                }
            }
        }
        return found;
    }

    @PostMapping("/match")
    public MatchResponse match(@RequestBody JsonNode request,
                               @RequestParam(defaultValue = "INDEXED") Search search,
                               @RequestParam(defaultValue = "JACCARD") Similarity similarity) {
        JsonNode artistIds = request.path("artistIds");
        if (!artistIds.isArray()) {
            throw new IllegalArgumentException("Provide artistIds as an array of integer artist IDs.");
        }
        Set<Integer> selected = new HashSet<>();
        for (JsonNode id : artistIds) {
            if (!id.isIntegralNumber() || !id.canConvertToInt()) {
                throw new IllegalArgumentException("Artist IDs must be integers.");
            }
            int value = id.intValue();
            if (dataset.artist(value) == null) {
                throw new IllegalArgumentException("Unknown artist ID " + value + ".");
            }
            selected.add(value);
        }
        if (selected.size() < MatchingService.MIN_SELECTION || selected.size() > MatchingService.MAX_SELECTION) {
            throw new IllegalArgumentException("Choose between 5 and 20 distinct artists.");
        }

        long start = System.nanoTime();
        var result = matcher.ranked(selected, similarity, search == Search.INDEXED, 0);
        double elapsed = (System.nanoTime() - start) / 1_000_000.0;
        List<ListenerMatch> matches = new ArrayList<>();
        for (int i = 0; i < Math.min(MatchingService.MATCH_LIMIT, result.matches().length); i++) {
            Match match = result.matches()[i];
            UserProfile user = dataset.user(match.userId());
            List<Artist> common = new ArrayList<>();
            for (int favorite : user.topArtists(selected.size())) {
                if (selected.contains(favorite)) {
                    common.add(dataset.artist(favorite));
                }
            }
            matches.add(new ListenerMatch(user.id(), user.displayName(), match.similarity(),
                    communities.membership().get(user.id()), common, artistDetails(user.topArtists(5)),
                    artistDetails(MatchingService.recommendations(user, selected, 5))));
        }
        return new MatchResponse(matches, elapsed, result.candidatesChecked(), search, similarity);
    }

    private List<Artist> artistDetails(List<Integer> ids) {
        List<Artist> artists = new ArrayList<>();
        for (int id : ids) {
            artists.add(dataset.artist(id));
        }
        return artists;
    }

    @GetMapping("/communities")
    public CommunityService.Communities communities() { return communities; }

    @GetMapping("/pairs")
    public GreedyMatching.Result pairs() { return pairs; }

    @GetMapping("/graph")
    public GraphResponse graph() { return graphResponse; }

    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail invalidRequest(IllegalArgumentException error) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, error.getMessage());
    }

    private GraphResponse summarizeGraph(Graph graph, int topK, double threshold) {
        final int vertexLimit = 28;
        final int edgeLimit = 90;
        int isolated = 0;
        int hub = 0;
        int highestDegree = -1;
        for (int vertex : graph.vertices()) {
            int degree = graph.neighbors(vertex).size();
            if (degree == 0) {
                isolated++;
            }
            if (degree > highestDegree) {
                highestDegree = degree;
                hub = vertex;
            }
        }

        // Start with the highest-degree listener for a sample with visible connections.
        Set<Integer> sample = new LinkedHashSet<>();
        if (highestDegree >= 0) {
            sample.add(hub);
            for (Graph.Neighbor neighbor : graph.neighbors(hub)) {
                if (sample.size() == vertexLimit) {
                    break;
                }
                sample.add(neighbor.userId());
            }
        }
        for (int vertex : graph.vertices()) {
            if (sample.size() == vertexLimit) {
                break;
            }
            sample.add(vertex);
        }

        List<Vertex> vertices = new ArrayList<>();
        for (int vertex : sample) {
            vertices.add(new Vertex(vertex, dataset.user(vertex).displayName(), communities.membership().get(vertex)));
        }
        List<Edge> edges = new ArrayList<>();
        for (Edge edge : graph.edges()) {
            if (edges.size() == edgeLimit) {
                break;
            }
            if (sample.contains(edge.first()) && sample.contains(edge.second())) {
                edges.add(edge);
            }
        }
        return new GraphResponse(new DatasetStats(dataset.users().size(), dataset.artists().size(),
                dataset.listeningRecords()), graph.vertexCount(), graph.edgeCount(), isolated, topK, threshold,
                List.copyOf(vertices), List.copyOf(edges));
    }
}
