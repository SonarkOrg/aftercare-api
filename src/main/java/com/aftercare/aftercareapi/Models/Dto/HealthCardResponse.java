package com.aftercare.aftercareapi.Models.Dto;

import java.util.List;

public record HealthCardResponse(CardDTO card, List<String> warnings) {
}
