package com.cosxai.legalcase.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request DTO for updating a single profile field Simplified design: All operations are
 * SET operations (full replacement for arrays)
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Request for updating a single profile field with simplified SET operation")
public class ProfileFieldUpdateRequest {

    @Schema(description = "The new value for the field. For simple fields, provide the new value. For array fields, provide the complete array to replace existing data.",
            example = "John Doe")
    private Object value;

    /**
     * Validate the request
     */
    public void validate() {
        if (value == null) {
            throw new IllegalArgumentException("Value is required for field update");
        }
    }

    @Override
    public String toString() {
        return "ProfileFieldUpdateRequest{" + "value=" + value + '}';
    }

    @Override
    public boolean equals(Object o) {
        if (this == o)
            return true;
        if (o == null || getClass() != o.getClass())
            return false;
        ProfileFieldUpdateRequest that = (ProfileFieldUpdateRequest) o;
        return java.util.Objects.equals(value, that.value);
    }

    @Override
    public int hashCode() {
        return java.util.Objects.hash(value);
    }

}