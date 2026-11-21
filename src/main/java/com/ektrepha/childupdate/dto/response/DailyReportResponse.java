package com.ektrepha.childupdate.dto.response;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * The ParentReport screen's body, aggregated on the fly from one day's {@code BookingDutyUpdate}
 * rows rather than read from a stored report (see migration 058's own comment on
 * {@code daily_report_rating}). {@code mealQualityBreakdown} is a simple payload-string-match
 * bucketing (FULL/HALF/REFUSED/UNSPECIFIED/OTHER), not a controlled vocabulary the nanny app sends.
 */
public record DailyReportResponse(
		LocalDate date,
		long napMinutes,
		boolean ongoingNap,
		int mealCount,
		Map<String, Integer> mealQualityBreakdown,
		int diaperCount,
		int medicineGivenCount,
		int medicineTotalCount,
		List<MedicineStatusResponse> medicines,
		List<String> photoUrls,
		List<String> notes,
		Integer ratingStars) {
}
