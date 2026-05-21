package com.cosxai.legalcase.service.stream.preclassify;

import java.util.List;
import java.util.stream.IntStream;

final class PreClassifyBatchPartitioner {

    private PreClassifyBatchPartitioner() {
    }

    static <T> List<List<T>> partition(List<T> items, int batchSize) {
        if (items == null || items.isEmpty()) {
            return List.of();
        }

        int safeBatchSize = Math.max(batchSize, 1);
        return IntStream.range(0, (items.size() + safeBatchSize - 1) / safeBatchSize)
            .mapToObj(i -> items.subList(i * safeBatchSize, Math.min((i + 1) * safeBatchSize, items.size())))
            .toList();
    }

}
