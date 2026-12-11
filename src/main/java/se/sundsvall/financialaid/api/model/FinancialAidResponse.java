package se.sundsvall.financialaid.api.model;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Map;

@Schema(description = "What the agencies know about the person for the period. An agency's object is empty when it gave no data; status says why")
public record FinancialAidResponse(
	@Schema(description = "Arbetsförmedlingen's answer") Map<String, Object> af,
	@Schema(description = "Centrala studiestödsnämnden's answer") Map<String, Object> csn,
	@Schema(description = "Försäkringskassan's answer, from LEFI") Map<String, Object> fk,
	@Schema(description = "Skatteverket's answer") Map<String, Object> skv,
	@Schema(description = "Arbetslöshetskassornas samorganisation's answer") Map<String, Object> so,
	@Schema(description = "Transportstyrelsen's answer") Map<String, Object> tns,
	@Schema(description = "Migrationsverket's answer") Map<String, Object> miv,
	@Schema(description = "Each agency's status") AgencyStatuses status) {
}
