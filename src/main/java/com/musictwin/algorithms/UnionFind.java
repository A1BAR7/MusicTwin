package com.musictwin.algorithms;

public final class UnionFind {
    private final int[] parent;
    private final int[] size;
    private int count;

    public UnionFind(int elements) {
        parent = new int[elements];
        size = new int[elements];
        count = elements;
        for (int i = 0; i < elements; i++) {
            parent[i] = i;
            size[i] = 1;
        }
    }

    public int find(int x) {
        int root = x;
        while (root != parent[root]) {
            root = parent[root];
        }
        while (x != root) {
            int next = parent[x];
            parent[x] = root;
            x = next;
        }
        return root;
    }

    public void union(int a, int b) {
        int first = find(a);
        int second = find(b);
        if (first == second) {
            return;
        }
        if (size[first] < size[second]) {
            int temporary = first;
            first = second;
            second = temporary;
        }
        parent[second] = first;
        size[first] += size[second];
        count--;
    }

    public boolean connected(int a, int b) { return find(a) == find(b); }
    public int count() { return count; }
}
