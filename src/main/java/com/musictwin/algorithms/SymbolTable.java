package com.musictwin.algorithms;

import java.util.Objects;

public final class SymbolTable<K, V> {
    private static final class Entry<K, V> {
        final K key;
        V value;
        Entry<K, V> next;

        Entry(K key, V value, Entry<K, V> next) {
            this.key = key;
            this.value = value;
            this.next = next;
        }
    }

    private Entry<K, V>[] buckets = newBuckets(16);
    private int size;

    @SuppressWarnings("unchecked")
    private Entry<K, V>[] newBuckets(int capacity) {
        return (Entry<K, V>[]) new Entry<?, ?>[capacity];
    }

    private int bucket(K key) {
        return Math.floorMod(Objects.requireNonNull(key).hashCode(), buckets.length);
    }

    private Entry<K, V> find(K key) {
        for (Entry<K, V> entry = buckets[bucket(key)]; entry != null; entry = entry.next) {
            if (entry.key.equals(key)) {
                return entry;
            }
        }
        return null;
    }

    public void put(K key, V value) {
        Entry<K, V> entry = find(key);
        if (entry != null) {
            entry.value = value;
            return;
        }
        if (size + 1 > buckets.length * 0.75) {
            resize();
        }
        int index = bucket(key);
        buckets[index] = new Entry<>(key, value, buckets[index]);
        size++;
    }

    public V get(K key) {
        Entry<K, V> entry = find(key);
        return entry == null ? null : entry.value;
    }

    public boolean containsKey(K key) {
        return find(key) != null;
    }

    public V remove(K key) {
        int index = bucket(key);
        Entry<K, V> previous = null;
        for (Entry<K, V> entry = buckets[index]; entry != null; entry = entry.next) {
            if (entry.key.equals(key)) {
                if (previous == null) {
                    buckets[index] = entry.next;
                } else {
                    previous.next = entry.next;
                }
                size--;
                return entry.value;
            }
            previous = entry;
        }
        return null;
    }

    public int size() {
        return size;
    }

    private void resize() {
        Entry<K, V>[] oldBuckets = buckets;
        buckets = newBuckets(oldBuckets.length * 2);
        for (Entry<K, V> chain : oldBuckets) {
            while (chain != null) {
                Entry<K, V> next = chain.next;
                int index = bucket(chain.key);
                chain.next = buckets[index];
                buckets[index] = chain;
                chain = next;
            }
        }
    }
}
