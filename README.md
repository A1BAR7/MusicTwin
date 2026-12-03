# MusicTwin

MusicTwin is a CSS 222 Algorithms project that matches a visitor's 5–20 favorite artists against real Last.fm listening profiles. The second page shows a listener compatibility graph, its music communities, greedy pairs, and six experiments. The Spring Boot app serves both pages and keeps the dataset in memory. Each selection is used for one search request.

## Start the application

Install Java 17 or newer and Maven 3.6.3 or newer. Run these commands from the directory containing `pom.xml`.

```sh
mvn test
mvn spring-boot:run
```

Open [MusicTwin](http://localhost:8080) and [Algorithm Analysis](http://localhost:8080/analysis.html). To build and run the packaged app, use `mvn package` followed by `java -jar target/musictwin-1.0.0.jar` from the same directory.

The default compatibility graph uses Jaccard similarity, each listener's top 20 artists, and a threshold of 0.2. Configure it in `src/main/resources/application.properties` or restart with a command-line override:

```sh
java -jar target/musictwin-1.0.0.jar --musictwin.graph.threshold=0.3
```

The graph, communities, greedy pairs, and graph sample are calculated at startup. Changing the threshold or graph Top-K requires a restart to rebuild them. The historical CSVs retain the thresholds and inputs used when they were generated.

## Dataset

The included files come from [GroupLens HetRec 2011 Last.fm 2K](https://grouplens.org/datasets/hetrec-2011/). The archive's original terms and citation are in [data/readme.txt](data/readme.txt). The release is for non-commercial use.

The two original tab-separated files were inspected and decoded as UTF-8. Artist names keep their accents and punctuation. The loader validates headers, accepts a UTF-8 BOM, and uses ID, artist name, and listening weight. It ranks each user's listening history by descending weight and then ascending artist ID.

| File | Fields | Records |
| --- | --- | ---: |
| `data/artists.dat` | `id`, `name`, `url`, `pictureURL` | 17,632 artists |
| `data/user_artists.dat` | `userID`, `artistID`, `weight` | 92,834 records from 1,892 listeners |

If either file is missing, download the [official ZIP](https://files.grouplens.org/datasets/hetrec2011/hetrec2011-lastfm-2k.zip) and extract those two files into `data/` beside `pom.xml`. The application reports the exact expected folder at startup. To use another folder, set `musictwin.data-directory`.

The dataset omits usernames. A name such as **Listener 125** is a display label derived from numeric dataset ID 125. Scores measure overlap in musical preferences. They provide no evidence about personal compatibility.

## Architecture and API

- `model/` holds the artist, listener profile, match, and edge records. `algorithms/` contains the standalone Java algorithms.
- `service/` loads the dataset, builds the inverted index and graph, and combines the algorithms into searches and community results.
- `controller/MusicController.java` initializes the services and exposes the five APIs. `resources/static/` contains plain HTML, CSS, and JavaScript.
- `benchmark/AlgorithmBenchmark.java` runs the same core Java logic from the console. `results/` contains its CSVs and is served by the app at `/results/*.csv`.

| Endpoint | Response |
| --- | --- |
| `GET /api/artists?search=radiohead` | Up to 30 case-insensitive substring matches, ordered by artist name. The query is optional. |
| `POST /api/match` | Up to five positive matches with IDs, scores, common artists, favorites, recommendations, and community IDs, plus elapsed milliseconds and evaluated candidates. |
| `GET /api/communities` | Total communities, largest community, sizes, and membership by listener ID. |
| `GET /api/pairs` | Greedy pairs, each pair's similarity, matched and unmatched counts, and mean and total similarity. |
| `GET /api/graph` | Dataset and graph totals, threshold, Top-K, and a sample of up to 28 vertices and 90 edges. |

Send `{"artistIds":[51,52,53,54,55]}` to the match API. The backend accepts 5–20 distinct known integer IDs after removing duplicates. The default is indexed Jaccard search. Optional query parameters are `search=BRUTE_FORCE` and `similarity=COSINE`.

## Algorithms and complexity

Here, *U* is the number of listeners, *K* is the relevant Top-K, *R* is the number of results to sort, *V* is the number of graph vertices, and *E* is the number of graph edges. Auxiliary space below excludes the returned data unless noted.

| Algorithm | How MusicTwin uses it | Time and space |
| --- | --- | --- |
| Chained hash table | Stores artist ID → artist, listener ID → profile, and artist ID → postings. A posting contains a listener's position in the profile list and the artist's rank. At load factor 0.75, the table doubles and rehashes. | Expected amortized O(1) insertion and expected O(1) lookup/deletion. Worst case O(n), including one resize. O(n) storage. |
| Jaccard and binary cosine | Count shared artists using a selection set. Jaccard divides the intersection by the union. Cosine divides the intersection by the geometric mean of both set sizes. Empty sets score zero. | Expected O(K) per search comparison and O(1) extra space once the selection set exists. |
| Brute force | Scores every dataset user. Each profile is truncated to the selection size, or its available history if shorter. | O(UK) expected scoring time and O(R) result space. |
| Inverted index | Adds a candidate only when a selected artist occurs within that user's comparable top picks. The same scoring function evaluates each candidate once. | Build O(UK) expected time and space for K indexed positions per listener. Query O(P + CK), where P is postings visited and C is candidates evaluated. O(C + R) query space. |
| Quick Sort | Partitions around a middle-element pivot. Indexed search uses it to rank scores by descending similarity and ascending user ID. | Average O(R log R), worst-case O(R²). O(log R) stack because it recurses on the smaller partition. |
| Merge Sort | Splits the array, recursively sorts both halves, and merges them. Brute force uses it for ranking, and greedy matching uses it to order edges. | O(R log R) time and O(R) extra space. For edge sorting, substitute E for R. |
| Graph construction | Uses postings to count overlaps for shared-artist pairs, calculates each pair's Jaccard score once, and adds both adjacency directions for qualifying edges. | Expected O(VK + P + E) time, with P the total posting visits across the graph build. O(V) workspace plus O(V + E) for the graph. The index is built separately. |
| DFS | An explicit stack walks neighbor lists. Restarting at unvisited vertices finds all components, including isolates. | O(V + E) time and O(V) auxiliary space. |
| Union-Find | Maps dataset IDs to array positions, unions edge endpoints by size, and compresses paths. The community ID is its lowest dataset listener ID. | O((V + E) α(V)) time for the operations and O(V) auxiliary space. The response separately orders community summaries by size. |
| Greedy Matching | Scans edges in descending similarity and takes an edge only if both endpoints are unused. The baseline scans the same edges in graph insertion order. | O(E log E + V) time and O(E + V) space for the sorted method. The baseline uses O(E + V) time and O(V) auxiliary space. |

## Run the experiments

```sh
mvn compile
java -cp target/classes com.musictwin.benchmark.AlgorithmBenchmark
```

The main class uses just Java and can also run independently of Spring dependencies. It accepts optional positional arguments for the dataset directory and output directory, which default to `data` and `results`.

The four subsets are the first 100, 500, 1,000, and all 1,892 listeners ordered by dataset ID. Each measured operation has three warm-ups and seven timed trials using `System.nanoTime()`. CSV values include means and medians. Search timing excludes sorting and index construction. Sort inputs are cloned before the timer starts. Graph timing excludes index construction, and DFS, Union-Find, and greedy timings use the same prebuilt graph. Measurements depend on the machine and JVM.

| CSV | Experiment |
| --- | --- |
| [search.csv](results/search.csv) | Runs both search methods on the same batch of up to 30 queries, counts evaluated candidates, times index construction separately, and checks complete positive rankings. |
| [sorting.csv](results/sorting.csv) | Sorts identical copies of real result arrays, counts comparator calls, and verifies the order and agreement. |
| [communities.csv](results/communities.csv) | Compares DFS and Union-Find at threshold 0.2. Membership equality uses each component's minimum listener ID as its label. |
| [thresholds.csv](results/thresholds.csv) | Rebuilds the graph for thresholds 0.1 through 0.5 and records edges, components, largest community, isolates, and greedy pair statistics. |
| [greedy.csv](results/greedy.csv) | Compares strongest-first greedy and first-available matching on the same threshold-0.2 graph. |
| [recommendations.csv](results/recommendations.csv) | Uses seed 222 to sample up to 30 eligible listeners per subset, hides two artists from each listener's top 12 (or available history), and excludes the source listener. It collects distinct unseen recommendations in match rank order and reports mean Precision@10 and Recall@10. Precision uses ten slots even when fewer recommendations are available. |

In the full dataset search experiment, brute force evaluated 56,730 candidates and the inverted index evaluated 9,507, with identical positive rankings. At threshold 0.2, the graph had 19,776 edges and 1,025 communities. DFS and Union-Find agreed on membership, and the largest community had 815 listeners. Strongest-first greedy chose 355 pairs with a total similarity of 103.60. First-available found 385 pairs with a total similarity of 89.96. Both similarity measures recorded 3.33% Precision@10 and 16.67% Recall@10 on this full-dataset holdout.

## Limitations

The source is a historical snapshot. Binary similarity uses favorite-artist membership and uses listen counts only to rank the recorded profiles. Communities reflect paths through the graph. Two listeners in the same community may have no direct edge. Greedy matching is a heuristic whose choices can lower the number of pairs or the total similarity compared with a global optimum. The displayed graph sample starts at a high-degree listener and is intended to illustrate how edges look. The holdout scores describe a small seeded sample and can miss relevant recommendations outside its two hidden artists.

See [PROJECT_NOTES.md](PROJECT_NOTES.md) for a short defense guide.
