package com.cosxai.legalcase.client.workspace.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * DTO for model resolution response from workspace service. Contains the resolved model
 * to use after applying workspace AI policy.
 *
 * @author COSX AI Team
 * @since 2.4.0
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ModelResolutionResponse implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * The model that was originally requested.
     */
    private String requestedModel;

    /**
     * The model that should actually be used (may be fallback).
     */
    private String resolvedModel;

    /**
     * Whether a fallback was applied (resolved != requested).
     */
    private boolean wasFallback;

}
