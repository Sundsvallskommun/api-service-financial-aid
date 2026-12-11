package se.sundsvall.financialaid.api.model;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "One status per agency")
public record AgencyStatuses(
	AgencyStatus af,
	AgencyStatus csn,
	AgencyStatus fk,
	AgencyStatus skv,
	AgencyStatus so,
	AgencyStatus tns,
	AgencyStatus miv) {
}
