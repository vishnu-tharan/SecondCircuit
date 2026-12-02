package com.secondcircuit.dto;

import com.secondcircuit.model.CollectionRequest.Condition;
import com.secondcircuit.model.DeviceCategory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public final class AiDtos {

    private AiDtos() {
    }

    public record DevicePrompt(@NotBlank @Size(max = 300) String description) {
        public DevicePrompt {
            description = description == null ? null : description.strip();
        }
    }

    public record DeviceSuggestion(
            String name,
            DeviceCategory category,
            String brand,
            String model,
            Condition condition,
            int quantity,
            BigDecimal estimatedWeightKg,
            String safetyNotes,
            String tip,
            String source) {
    }
}
