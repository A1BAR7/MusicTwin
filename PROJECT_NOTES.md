# MusicTwin defense notes

## Explain one search end to end

1. The browser sends 5–20 distinct artist IDs. The controller checks that they are known and keeps them only for this request.
2. `InvertedIndex` looks up listeners who played those artists. It stores the artist's position in each listener's favorite list. For a five-artist query, the index ignores postings below each listener's first five positions.
3. `MatchingService` compares the selection with each candidate's first five favorites, or fewer for a short profile. With five selections, five favorites, and two shared artists, Jaccard is 2 / 8 = 25%. Binary cosine is 2 / √(5 × 5) = 40%.
4. `QuickSort` puts the largest scores first for indexed search. `MergeSort` does the same for brute force. A tie goes to the smaller listener ID. The controller returns at most five positive matches, plus the listener's favorites and some artists absent from the request.

## What to explain for each course topic

**Symbol tables.** `algorithms/SymbolTable.java` hashes the key to a bucket. Entries that land in the same bucket form a linked list. When the load passes 0.75, the table allocates more buckets and rehashes its entries. `DatasetLoader` uses it for artist and user lookups, and `InvertedIndex` uses it for artist-to-listener lookups. Hashing gives fast expected lookups. A poor key distribution can make a chain linear.

**Sorting.** `QuickSort.java` moves elements to either side of a pivot and sorts those partitions. It usually takes O(n log n) time and can take O(n²) on unfavorable inputs. `MergeSort.java` orders two halves and merges them into one array. It guarantees O(n log n) time and uses an extra array. The benchmark feeds both algorithms copies of the same matches, counts comparator calls, and checks that both outputs are correctly ranked.

**Undirected graph.** `Graph.java` stores an adjacency list for each listener, with entries in both directions for every qualifying weighted edge. `CommunityService` counts overlaps through the inverted index using each listener's Top-K artists. It visits only pairs sharing an artist and calculates the Jaccard score once per unordered pair. The default threshold is 0.2. `DFS.java` follows edges with a stack and starts another traversal at the next unvisited listener. Each traversal finds one component in O(V + E) total time across the graph.

**Greedy Matching.** `GreedyMatching.java` sorts graph edges by similarity and takes an edge if both listeners are still available. This gives each listener at most one partner, with isolates left unmatched. Suppose the edges A–B, B–C, and C–D have weights 0.6, 0.9, and 0.5. Greedy picks B–C for 0.9. Picking A–B and C–D would produce two pairs worth 1.1 together. That is why the project measures both the number of pairs and the total score.

**Union-Find.** `UnionFind.java` starts with one parent entry per listener. Every edge joins the sets of two endpoints. The smaller set's root attaches to the larger set's root. A find operation makes future queries faster by shortening the paths it follows. `CommunityService` gives each complete group the ID of its lowest-ID listener and checks membership against DFS. If A connects to B and B connects to C, all three share a component even when A and C share no edge. A higher threshold can remove edges and split groups, so the graph and sets are rebuilt when the configuration changes.

## Explain the experiment controls

- The app runs on the real Last.fm HetRec 2011 dataset. The four benchmark sizes use fixed dataset-ID subsets and the same queries for competing methods within each size.
- The search benchmark separates candidate evaluation, ranking, and index construction. Candidate counts and exact ranking agreement show what the index changes even when timings vary.
- DFS and Union-Find receive the same graph. Their component IDs are normalized to minimum listener ID before comparing memberships. A match in component counts alone would be insufficient.
- Sorting by similarity improved the total pair score in this run and yielded fewer pairs. A stronger early pairing can use up two listeners who would each have had another partner.
- The recommendation test removes two actual favorites per sampled listener and excludes that listener from the match pool. Precision@10 divides the number of recovered artists by ten. Recall@10 divides it by two. The seeded full-dataset sample produced the same scores with both metrics, which is a result for those inputs and that recommendation policy.
