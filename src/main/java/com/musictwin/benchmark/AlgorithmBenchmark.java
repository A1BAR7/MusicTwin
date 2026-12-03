package com.musictwin.benchmark;

import com.musictwin.algorithms.*;
import com.musictwin.model.Match;
import com.musictwin.model.UserProfile;
import com.musictwin.service.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.function.Function;
import java.util.function.Supplier;

public final class AlgorithmBenchmark {
    private static final int TOP_K = 20;
    private static final double DEFAULT_THRESHOLD = 0.2;
    private static final int WARMUPS = 3;
    private static final int TRIALS = 7;
    private static final int QUERY_COUNT = 30;
    private static final int RECOMMENDATION_LIMIT = 10;
    private static final long SEED = 222;

    private final Csv search = new Csv("search",
            "users,algorithm,queries,candidates,average_ms,median_ms,index_average_ms,index_median_ms,rankings_equal");
    private final Csv sorting = new Csv("sorting",
            "users,algorithm,inputs,matches,comparisons,average_ms,median_ms,correct");
    private final Csv communities = new Csv("communities",
            "users,algorithm,threshold,components,largest_component,average_ms,median_ms,memberships_equal");
    private final Csv thresholds = new Csv("thresholds",
            "users,threshold,edges,communities,largest_community,isolated_users,greedy_pairs,mean_pair_similarity,graph_average_ms,graph_median_ms");
    private final Csv greedy = new Csv("greedy",
            "users,algorithm,threshold,pairs,unmatched_users,mean_similarity,total_similarity,average_ms,median_ms");
    private final Csv recommendations = new Csv("recommendations",
            "users,similarity,queries,k,precision_at_k,recall_at_k,average_ms,median_ms");

    private record Query(int userId, Set<Integer> selected, Set<Integer> hidden) {}
    private record Timing<T>(T output, double averageMs, double medianMs) {}
    private record Sorted(Match[][] rankings, long comparisons) {}
    private record Quality(double precision, double recall) {}

    public static void main(String[] args) throws IOException {
        Path data = Path.of(args.length > 0 ? args[0] : "data");
        Path output = Path.of(args.length > 1 ? args[1] : "results");
        DatasetLoader dataset = new DatasetLoader(data);
        AlgorithmBenchmark benchmark = new AlgorithmBenchmark();
        Set<Integer> sizes = new LinkedHashSet<>();
        for (int size : new int[]{100, 500, 1_000, dataset.users().size()}) {
            if (size > 0 && size <= dataset.users().size()) {
                sizes.add(size);
            }
        }
        for (int size : sizes) {
            System.out.println("Benchmarking " + size + " real listener profiles...");
            benchmark.run(dataset.users().subList(0, size));
        }
        Files.createDirectories(output);
        for (Csv csv : List.of(benchmark.search, benchmark.sorting, benchmark.communities,
                benchmark.thresholds, benchmark.greedy, benchmark.recommendations)) {
            csv.write(output);
        }
        System.out.println("Wrote benchmark CSVs to " + output.toAbsolutePath());
    }

    private void run(List<UserProfile> users) {
        int size = users.size();
        List<Query> queries = queries(users);
        Timing<InvertedIndex> index = measure(() -> new InvertedIndex(users, TOP_K));
        MatchingService matcher = new MatchingService(users, index.output());

        var brute = measure(() -> searches(matcher, queries, false));
        var inverted = measure(() -> searches(matcher, queries, true));
        Match[][] raw = new Match[queries.size()][];
        int matches = 0;
        for (int i = 0; i < raw.length; i++) {
            raw[i] = brute.output().get(i).matches();
            matches += raw[i].length;
        }
        var quick = measure(() -> copy(raw), rankings -> sort(rankings, true));
        var merge = measure(() -> copy(raw), rankings -> sort(rankings, false));
        Match[][] indexedRankings = new Match[raw.length][];
        for (int i = 0; i < raw.length; i++) {
            indexedRankings[i] = inverted.output().get(i).matches().clone();
        }
        sort(indexedRankings, true);
        boolean sortsAgree = Arrays.deepEquals(quick.output().rankings(), merge.output().rankings())
                && isSorted(quick.output().rankings());
        boolean rankingsAgree = Arrays.deepEquals(quick.output().rankings(), indexedRankings);
        require(sortsAgree && rankingsAgree, "Search or sort rankings differ at " + size);
        addSearch(size, "Brute force", queries.size(), brute, 0, 0, rankingsAgree);
        addSearch(size, "Inverted index", queries.size(), inverted, index.averageMs(), index.medianMs(), rankingsAgree);
        addSort(size, "Quick Sort", raw.length, matches, quick, sortsAgree);
        addSort(size, "Merge Sort", raw.length, matches, merge, sortsAgree);

        for (double threshold : new double[]{0.1, 0.2, 0.3, 0.4, 0.5}) {
            var build = measure(() -> CommunityService.buildGraph(users, index.output(), TOP_K, threshold));
            Graph graph = build.output();
            if (threshold == DEFAULT_THRESHOLD) {
                compareComponents(graph);
                addGreedy(size, "Similarity order", measure(() -> GreedyMatching.bySimilarity(graph)));
                addGreedy(size, "First available", measure(() -> GreedyMatching.firstAvailable(graph)));
            }
            var components = CommunityService.describe(CommunityService.unionFindComponents(graph));
            var pairs = GreedyMatching.bySimilarity(graph);
            int isolated = 0;
            for (int vertex : graph.vertices()) {
                if (graph.neighbors(vertex).isEmpty()) {
                    isolated++;
                }
            }
            thresholds.row(size, threshold, graph.edgeCount(), components.communityCount(),
                    largestSize(components), isolated, pairs.pairs().size(), pairs.averageSimilarity(),
                    build.averageMs(), build.medianMs());
        }

        for (Similarity method : Similarity.values()) {
            var quality = measure(() -> evaluate(matcher, queries, method));
            recommendations.row(size, method, queries.size(), RECOMMENDATION_LIMIT,
                    quality.output().precision(), quality.output().recall(), quality.averageMs(), quality.medianMs());
        }
    }

    private void compareComponents(Graph graph) {
        var dfs = measure(() -> DFS.components(graph));
        var union = measure(() -> CommunityService.unionFindComponents(graph));
        var dfsSummary = CommunityService.describe(dfs.output());
        var unionSummary = CommunityService.describe(union.output());
        boolean equivalent = dfsSummary.membership().equals(unionSummary.membership());
        require(equivalent, "DFS and Union-Find memberships differ");
        addCommunities(graph.vertexCount(), "DFS", dfsSummary, dfs, equivalent);
        addCommunities(graph.vertexCount(), "Union-Find", unionSummary, union, equivalent);
    }

    private static List<Query> queries(List<UserProfile> users) {
        Random random = new Random(SEED);
        List<UserProfile> shuffled = new ArrayList<>(users);
        Collections.shuffle(shuffled, random);
        List<Query> queries = new ArrayList<>();
        for (UserProfile user : shuffled) {
            List<Integer> artists = new ArrayList<>(user.topArtists(12));
            if (artists.size() < 7) {
                continue;
            }
            Collections.shuffle(artists, random);
            queries.add(new Query(user.id(), Set.copyOf(artists.subList(2, artists.size())),
                    Set.copyOf(artists.subList(0, 2))));
            if (queries.size() == QUERY_COUNT) {
                break;
            }
        }
        require(!queries.isEmpty(), "Dataset has no users with enough history for holdout queries");
        return queries;
    }

    private static List<MatchingService.SearchResult> searches(MatchingService matcher, List<Query> queries,
                                                               boolean indexed) {
        List<MatchingService.SearchResult> results = new ArrayList<>();
        for (Query query : queries) {
            results.add(matcher.search(query.selected(), Similarity.JACCARD, indexed, query.userId()));
        }
        return results;
    }

    private static Match[][] copy(Match[][] input) {
        Match[][] copies = new Match[input.length][];
        for (int i = 0; i < input.length; i++) {
            copies[i] = input[i].clone();
        }
        return copies;
    }

    private static Sorted sort(Match[][] batches, boolean quick) {
        long comparisons = 0;
        for (Match[] batch : batches) {
            comparisons += quick ? QuickSort.sort(batch, Match.RANKING) : MergeSort.sort(batch, Match.RANKING);
        }
        return new Sorted(batches, comparisons);
    }

    private static boolean isSorted(Match[][] batches) {
        for (Match[] batch : batches) {
            for (int i = 1; i < batch.length; i++) {
                if (Match.RANKING.compare(batch[i - 1], batch[i]) > 0) {
                    return false;
                }
            }
        }
        return true;
    }

    private static Quality evaluate(MatchingService matcher, List<Query> queries, Similarity method) {
        double precision = 0;
        double recall = 0;
        for (Query query : queries) {
            var result = matcher.ranked(query.selected(), method, true, query.userId());
            var predicted = matcher.recommendations(result.matches(), query.selected(), RECOMMENDATION_LIMIT);
            int hits = 0;
            for (int artist : predicted) {
                if (query.hidden().contains(artist)) {
                    hits++;
                }
            }
            precision += (double) hits / RECOMMENDATION_LIMIT;
            recall += (double) hits / query.hidden().size();
        }
        return new Quality(precision / queries.size(), recall / queries.size());
    }

    private static <T> Timing<T> measure(Supplier<T> operation) {
        return measure(() -> null, ignored -> operation.get());
    }

    private static <I, T> Timing<T> measure(Supplier<I> preparation, Function<I, T> operation) {
        for (int i = 0; i < WARMUPS; i++) {
            operation.apply(preparation.get());
        }
        Long[] times = new Long[TRIALS];
        long total = 0;
        T output = null;
        for (int i = 0; i < TRIALS; i++) {
            I input = preparation.get();
            long start = System.nanoTime();
            output = operation.apply(input);
            times[i] = System.nanoTime() - start;
            total += times[i];
        }
        MergeSort.sort(times, Long::compare);
        return new Timing<>(output, total / (TRIALS * 1_000_000.0), times[TRIALS / 2] / 1_000_000.0);
    }

    private void addSearch(int size, String name, int queries, Timing<List<MatchingService.SearchResult>> timing,
                           double indexAverage, double indexMedian, boolean equal) {
        int candidates = 0;
        for (var result : timing.output()) {
            candidates += result.candidatesChecked();
        }
        search.row(size, name, queries, candidates, timing.averageMs(), timing.medianMs(),
                indexAverage, indexMedian, equal);
    }

    private void addSort(int size, String name, int inputs, int matches, Timing<Sorted> timing, boolean correct) {
        sorting.row(size, name, inputs, matches, timing.output().comparisons(),
                timing.averageMs(), timing.medianMs(), correct);
    }

    private void addCommunities(int size, String name, CommunityService.Communities summary,
                                Timing<?> timing, boolean equal) {
        communities.row(size, name, DEFAULT_THRESHOLD, summary.communityCount(), largestSize(summary),
                timing.averageMs(), timing.medianMs(), equal);
    }

    private void addGreedy(int size, String name, Timing<GreedyMatching.Result> timing) {
        var result = timing.output();
        greedy.row(size, name, DEFAULT_THRESHOLD, result.pairs().size(), result.unmatchedUsers(),
                result.averageSimilarity(), result.totalSimilarity(), timing.averageMs(), timing.medianMs());
    }

    private static int largestSize(CommunityService.Communities communities) {
        return communities.largestCommunity() == null ? 0 : communities.largestCommunity().size();
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalStateException(message);
        }
    }

    private static final class Csv {
        private final String name;
        private final StringBuilder content;

        private Csv(String name, String columns) {
            this.name = name;
            content = new StringBuilder(columns).append('\n');
        }

        private void row(Object... values) {
            for (int i = 0; i < values.length; i++) {
                if (i > 0) {
                    content.append(',');
                }
                Object value = values[i];
                content.append(value instanceof Double number ? String.format(Locale.ROOT, "%.6f", number) : value);
            }
            content.append('\n');
        }

        private void write(Path output) throws IOException {
            Files.writeString(output.resolve(name + ".csv"), content, StandardCharsets.UTF_8);
        }
    }
}
