package com.musictwin.algorithms;

import java.util.Comparator;

public final class MergeSort {
    private MergeSort() {}

    public static <T> long sort(T[] values, Comparator<T> order) {
        return sort(values, values.clone(), order, 0, values.length);
    }

    private static <T> long sort(T[] values, T[] buffer, Comparator<T> order, int start, int end) {
        if (end - start < 2) {
            return 0;
        }

        int middle = start + (end - start) / 2;
        long comparisons = sort(values, buffer, order, start, middle)
                + sort(values, buffer, order, middle, end);
        System.arraycopy(values, start, buffer, start, end - start);
        int left = start;
        int right = middle;
        int output = start;
        while (left < middle && right < end) {
            comparisons++;
            if (order.compare(buffer[left], buffer[right]) <= 0) {
                values[output++] = buffer[left++];
            } else {
                values[output++] = buffer[right++];
            }
        }
        while (left < middle) {
            values[output++] = buffer[left++];
        }
        while (right < end) {
            values[output++] = buffer[right++];
        }
        return comparisons;
    }
}
