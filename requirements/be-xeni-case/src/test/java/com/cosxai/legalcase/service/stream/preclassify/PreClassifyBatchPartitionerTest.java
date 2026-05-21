package com.cosxai.legalcase.service.stream.preclassify;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PreClassifyBatchPartitionerTest {

    @Test
    @DisplayName("should partition items into correct batch sizes")
    void shouldPartitionItemsIntoCorrectBatchSizes() {
        int batchSize = 10;
        List<Integer> items = new ArrayList<>();
        for (int i = 0; i < 25; i++) {
            items.add(i);
        }

        List<List<Integer>> batches = PreClassifyBatchPartitioner.partition(items, batchSize);

        assertThat(batches).hasSize(3);
        assertThat(batches.get(0)).hasSize(10);
        assertThat(batches.get(1)).hasSize(10);
        assertThat(batches.get(2)).hasSize(5);
    }

    @Test
    @DisplayName("should handle exact batch size multiple")
    void shouldHandleExactBatchSizeMultiple() {
        int batchSize = 10;
        List<Integer> items = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            items.add(i);
        }

        List<List<Integer>> batches = PreClassifyBatchPartitioner.partition(items, batchSize);

        assertThat(batches).hasSize(2);
        assertThat(batches.get(0)).hasSize(10);
        assertThat(batches.get(1)).hasSize(10);
    }

    @Test
    @DisplayName("should handle fewer items than batch size")
    void shouldHandleFewerItemsThanBatchSize() {
        int batchSize = 10;
        List<Integer> items = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            items.add(i);
        }

        List<List<Integer>> batches = PreClassifyBatchPartitioner.partition(items, batchSize);

        assertThat(batches).hasSize(1);
        assertThat(batches.get(0)).hasSize(5);
    }

}
