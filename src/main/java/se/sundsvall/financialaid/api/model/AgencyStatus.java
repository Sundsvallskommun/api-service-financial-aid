package se.sundsvall.financialaid.api.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;

import static com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL;

@JsonInclude(NON_NULL)
@Schema(description = "Whether an agency answered, and for which period")
public record AgencyStatus(
	@Schema(
		description = "DATA: answered with data. NO_DATA: answered with neither data nor an error, or with the error af or miv gives for a person they hold nothing on, or for now the error fk gives when it fails to fetch actor information. ERROR: answered with an error, or SSBTEK left the agency out of its answer. NOT_ASKED: the agency was not asked",
		allowableValues = {
			"DATA", "NO_DATA", "ERROR", "NOT_ASKED"
		},
		examples = "DATA") String result,
	@Schema(description = "First day of the period the agency was asked about, which for af and csn can be shorter than the one asked for. Absent when NOT_ASKED", examples = "2025-01-01") LocalDate fromDate,
	@Schema(description = "Last day of the period the agency was asked about. Absent when NOT_ASKED", examples = "2025-06-30") LocalDate toDate,
	@Schema(description = "Where the error comes from: SSBT for SSBTEK itself, BT for the agency. Absent unless the agency answered with an error",
		allowableValues = {
			"SSBT", "BT"
		},
		examples = "BT") String errorSource,
	@Schema(description = "The error code. Absent unless the agency answered with an error. The error message is never passed on, as it may hold personal data", examples = "303") String errorCode) {

	public static final String RESULT_DATA = "DATA";
	public static final String RESULT_NO_DATA = "NO_DATA";
	public static final String RESULT_ERROR = "ERROR";
	public static final String RESULT_NOT_ASKED = "NOT_ASKED";
}
