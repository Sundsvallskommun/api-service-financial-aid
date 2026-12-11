package se.sundsvall.financialaid.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import java.time.LocalDate;
import java.util.Map;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import se.sundsvall.dept44.common.validators.annotation.ValidMunicipalityId;
import se.sundsvall.dept44.common.validators.annotation.ValidPersonalNumber;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.violations.ConstraintViolationProblem;
import se.sundsvall.financialaid.integration.ssbtek.SSBTEKIntegration;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;
import static org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON_VALUE;

@RestController
@Validated
@RequestMapping("/{municipalityId}/financial-aid")
@ApiResponses(value = {
	@ApiResponse(responseCode = "400",
		description = "The request is invalid: a parameter is missing or malformed, fromDate is after toDate, toDate is in the future, or fromDate is more than 24 months back",
		content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(oneOf = {
			Problem.class, ConstraintViolationProblem.class
		}))),
	@ApiResponse(responseCode = "500", description = "An agency's answer could not be parsed", content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class))),
	@ApiResponse(responseCode = "502",
		description = "SSBTEK answered with a fault or could not be reached",
		content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class))),
	@ApiResponse(responseCode = "503",
		description = "Calls to SSBTEK are paused after repeated failures. Never caused by the person asked about",
		content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class)))
})
class FinancialAidResource {

	private final SSBTEKIntegration ssbtekIntegration;

	FinancialAidResource(final SSBTEKIntegration ssbtekIntegration) {
		this.ssbtekIntegration = ssbtekIntegration;
	}

	@GetMapping(produces = APPLICATION_JSON_VALUE)
	@Operation(summary = "Fetch what the agencies know about a person for a period", responses = {
		@ApiResponse(responseCode = "200",
			description = """
				One object per agency (af, csn, fk, skv, so, tns, miv) with its data, empty when there is none, \
				and an object status with one entry per agency. An entry has result: DATA, NO_DATA, ERROR or NOT_ASKED; \
				fromDate and toDate: the period the agency was asked about, absent when NOT_ASKED; errorSource (SSBT or BT) \
				and errorCode when the agency answered with an error, absent when SSBTEK left the agency out of its answer. \
				Anything that depends on the person, such as an agency not knowing them, is reported here and never as 4xx.""",
			useReturnTypeSchema = true)
	})
	ResponseEntity<Map<String, Map<String, Object>>> getFinancialAidBasis(
		@PathVariable @ValidMunicipalityId final String municipalityId,
		@RequestParam @ValidPersonalNumber final String personalNumber,
		@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) final LocalDate fromDate,
		@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) final LocalDate toDate) {

		return ResponseEntity.ok(ssbtekIntegration.getFinancialAid(personalNumber, fromDate, toDate));
	}
}
