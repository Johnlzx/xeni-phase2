package com.cosxai.legalcase.service.search;

/**
 * Service interface for performing vector-based similarity searches. This is a
 * placeholder for a future RAG (Retrieval-Augmented Generation) implementation.
 */
public interface VectorSearchService {

    /**
     * Searches for text chunks relevant to a user query within a specific case.
     * @param caseId The ID of the case to search within.
     * @param userQuery The user's query to find relevant information for.
     * @return A string containing the most relevant text snippets, or an empty string if
     * none are found.
     */
    String searchForRelevantChunks(String caseId, String userQuery);

}
