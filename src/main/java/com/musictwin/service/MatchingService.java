package com.musictwin.service;

import com.musictwin.algorithms.MergeSort;
import com.musictwin.algorithms.QuickSort;
import com.musictwin.algorithms.Similarity;
import com.musictwin.model.Match;
import com.musictwin.model.UserProfile;

import java.util.*;

public final class MatchingService {
    public static final int MIN_SELECTION = 5;
    public static final int MAX_SELECTION = 20;
    public static final int MATCH_LIMIT = 5;
    public record SearchResult(Match[] matches, int candidatesChecked) {}

    private final List<UserProfile> users;
    private final InvertedIndex index;
    private final Map<Integer, UserProfile> usersById = new HashMap<>();

    public MatchingService(List<UserProfile> users, InvertedIndex index) {
        this.users = users;
        this.index = index;
        for (UserProfile user : users) {
            usersById.put(user.id(), user);
        }
    }

    public SearchResult search(Set<Integer> selected, Similarity method, boolean indexed, int excludedUser) {
        List<Match> positive = new ArrayList<>();
        int checked = 0;
        if (indexed) {
            Set<Integer> candidates = new HashSet<>();
            for (int artist : selected) {
                for (var posting : index.listeners(artist)) {
                    if (posting.rank() < selected.size()) {
                        candidates.add(posting.userIndex());
                    }
                }
            }
            for (int candidate : candidates) {
                checked += evaluate(users.get(candidate), selected, method, excludedUser, positive);
            }
        } else {
            for (UserProfile user : users) {
                checked += evaluate(user, selected, method, excludedUser, positive);
            }
        }
        return new SearchResult(positive.toArray(Match[]::new), checked);
    }

    private int evaluate(UserProfile user, Set<Integer> selected, Similarity method,
                         int excludedUser, List<Match> positive) {
        if (user.id() == excludedUser) {
            return 0;
        }
        List<Integer> favorites = user.topArtists(selected.size());
        double similarity = method.score(selected, favorites, favorites.size());
        if (similarity > 0) {
            positive.add(new Match(user.id(), similarity));
        }
        return 1;
    }

    public SearchResult ranked(Set<Integer> selected, Similarity method, boolean indexed, int excludedUser) {
        SearchResult result = search(selected, method, indexed, excludedUser);
        if (indexed) {
            QuickSort.sort(result.matches(), Match.RANKING);
        } else {
            MergeSort.sort(result.matches(), Match.RANKING);
        }
        return result;
    }

    public static List<Integer> recommendations(UserProfile user, Set<Integer> selected, int limit) {
        List<Integer> recommendations = new ArrayList<>();
        for (int artist : user.artists()) {
            if (recommendations.size() == limit) {
                break;
            }
            if (!selected.contains(artist)) {
                recommendations.add(artist);
            }
        }
        return recommendations;
    }

    public Set<Integer> recommendations(Match[] ranked, Set<Integer> selected, int limit) {
        Set<Integer> recommendations = new LinkedHashSet<>();
        for (int i = 0; i < Math.min(MATCH_LIMIT, ranked.length); i++) {
            UserProfile user = usersById.get(ranked[i].userId());
            for (int artist : recommendations(user, selected, limit)) {
                recommendations.add(artist);
                if (recommendations.size() == limit) {
                    return recommendations;
                }
            }
        }
        return recommendations;
    }
}
