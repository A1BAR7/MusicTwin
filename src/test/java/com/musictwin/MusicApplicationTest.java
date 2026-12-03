package com.musictwin;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class MusicApplicationTest {
    @Autowired TestRestTemplate client;

    @Test
    void servesBothPagesAndARealArtistSearch() {
        var finder = client.getForEntity("/", String.class);
        var analysis = client.getForEntity("/analysis.html", String.class);
        assertEquals(HttpStatus.OK, finder.getStatusCode());
        assertTrue(finder.getBody().contains("Find My Music Twin"));
        assertEquals(HttpStatus.OK, analysis.getStatusCode());
        assertTrue(analysis.getBody().contains("Benchmark results"));
        assertEquals(HttpStatus.OK, client.getForEntity("/script.js", String.class).getStatusCode());
        assertTrue(client.getForObject("/api/artists?search={search}", String.class, "Röyksopp").contains("Röyksopp"));
        assertEquals(30, client.getForObject("/api/artists", JsonNode.class).size());
    }

    @Test
    void matchDeduplicatesValidIdsAndIndexedRankingAgreesWithBruteForce() {
        Set<Integer> picked = Set.of(51, 52, 53, 54, 55);
        var request = Map.of("artistIds", List.of(51, 52, 53, 54, 55, 55));
        var indexed = client.postForEntity("/api/match", request, JsonNode.class);
        var brute = client.postForEntity("/api/match?search=BRUTE_FORCE", request, JsonNode.class);
        assertEquals(HttpStatus.OK, indexed.getStatusCode());
        assertEquals(HttpStatus.OK, brute.getStatusCode());
        JsonNode matches = indexed.getBody().path("matches");
        assertEquals(matches, brute.getBody().path("matches"));
        assertEquals(5, matches.size());
        assertTrue(indexed.getBody().path("candidatesChecked").asInt() < 1_892);
        assertEquals(1_892, brute.getBody().path("candidatesChecked").asInt());
        assertEquals(2, matches.get(0).path("userId").asInt());
        assertEquals(1, matches.get(0).path("similarity").asDouble());
        for (JsonNode match : matches) {
            assertFalse(match.path("commonArtists").isEmpty());
            assertTrue(match.path("communityId").asInt() > 0);
            for (JsonNode artist : match.path("recommendedArtists")) {
                assertFalse(picked.contains(artist.path("id").asInt()));
            }
        }
    }

    @Test
    void matchRejectsNonIntegerUnknownAndInsufficientSelections() {
        for (List<?> ids : List.of(List.of(51, 52, 53, 54, 54),
                List.of(51, 52, 53, 54, 999_999), List.of(51, 52, 53, 54, 55.5),
                List.of(51, 52, 53, 54, "55"))) {
            ResponseEntity<JsonNode> result = client.postForEntity("/api/match", Map.of("artistIds", ids), JsonNode.class);
            assertEquals(HttpStatus.BAD_REQUEST, result.getStatusCode());
            assertTrue(result.getBody().hasNonNull("detail"));
        }
    }

    @Test
    void analysisEndpointsReturnRealDatasetStatisticsAndABoundedGraphSample() {
        JsonNode graph = client.getForObject("/api/graph", JsonNode.class);
        assertEquals(1_892, graph.path("vertexCount").asInt());
        assertEquals(17_632, graph.path("dataset").path("artists").asInt());
        assertEquals(92_834, graph.path("dataset").path("listeningRecords").asInt());
        assertTrue(graph.path("edgeCount").asInt() > 0);
        assertTrue(graph.path("vertices").size() <= 28);
        assertTrue(graph.path("edges").size() <= 90);
        JsonNode communities = client.getForObject("/api/communities", JsonNode.class);
        assertEquals(1_892, communities.path("membership").size());
        assertTrue(communities.path("largestCommunity").path("size").asInt() > 1);
        JsonNode pairs = client.getForObject("/api/pairs", JsonNode.class);
        assertEquals(1_892, pairs.path("matchedUsers").asInt() + pairs.path("unmatchedUsers").asInt());
        assertEquals(pairs.path("matchedUsers").asInt(), 2 * pairs.path("pairs").size());
    }
}
