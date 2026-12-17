package com.intentcoral.activities;

import java.util.Map;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/** Request body for POST /activities (kept separate from the stored document). */
public record ActivityRequest(
        @NotNull @Positive Long contactId,
        @NotNull Activity.Type type,
        @NotBlank String body,
        Map<String, Object> metadata) {
}
