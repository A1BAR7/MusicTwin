package com.musictwin.algorithms;

import java.util.Comparator;

public final class QuickSort {
    private QuickSort() {}

    public static <T> long sort(T[] values, Comparator<T> order) {
        return sort(values, order, 0, values.length - 1);
    }

    private static <T> long sort(T[] values, Comparator<T> order, int low, int high) {
        long comparisons = 0;
        while (low < high) {
            T pivot = values[low + (high - low) / 2];
            int left = low;
            int right = high;
            while (left <= right) {
                comparisons++;
                while (order.compare(values[left], pivot) < 0) {
                    left++;
                    comparisons++;
                }
                comparisons++;
                while (order.compare(values[right], pivot) > 0) {
                    right--;
                    comparisons++;
                }
                if (left <= right) {
                    T temporary = values[left];
                    values[left++] = values[right];
                    values[right--] = temporary;
                }
            }

            // Recurse on the smaller partition to bound stack depth.
            if (right - low < high - left) {
                comparisons += sort(values, order, low, right);
                low = left;
            } else {
                comparisons += sort(values, order, left, high);
                high = right;
            }
        }
        return comparisons;
    }
}
