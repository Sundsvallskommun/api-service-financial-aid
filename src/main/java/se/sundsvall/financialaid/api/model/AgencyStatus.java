package se.sundsvall.financialaid.api.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.LocalDate;

import static com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL;

@JsonInclude(NON_NULL)
public record AgencyStatus(String result, LocalDate fromDate, LocalDate toDate, String errorSource, String errorCode) {

	public static final String RESULT_DATA = "DATA";
	public static final String RESULT_NO_DATA = "NO_DATA";
	public static final String RESULT_ERROR = "ERROR";
	public static final String RESULT_NOT_ASKED = "NOT_ASKED";
}
