package com.ektrepha.childupdate.dto.request;

import java.time.LocalDate;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record DailyReportRatingRequest(@NotNull LocalDate date, @Min(1) @Max(5) int stars) {
}
