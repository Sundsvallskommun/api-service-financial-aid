package se.sundsvall.financialaid.api;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;
import se.sundsvall.dept44.problem.ProblemResponse;
import se.sundsvall.dept44.problem.violations.ConstraintViolationProblemResponse;
import se.sundsvall.dept44.problem.violations.Violation;
import se.sundsvall.financialaid.Application;
import se.sundsvall.financialaid.integration.ssbtek.SSBTEKIntegration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;
import static org.springframework.http.HttpStatus.BAD_REQUEST;

@SpringBootTest(classes = Application.class, webEnvironment = RANDOM_PORT)
@AutoConfigureWebTestClient
@ActiveProfiles("junit")
class FinancialAidResourceFailureTest {

	private static final String PATH = "/2281/financial-aid";
	private static final String INVALID_MUNICIPALITY_ID = "bad-municipality-id";
	private static final String PERSONAL_NUMBER = "199001011234";
	private static final String FROM_DATE = "2025-01-01";
	private static final String TO_DATE = "2025-06-30";

	@MockitoBean
	private SSBTEKIntegration ssbtekIntegrationMock;

	@Autowired
	private WebTestClient webTestClient;

	@ParameterizedTest
	@ValueSource(strings = {
		"personalNumber", "fromDate", "toDate"
	})
	void getFinancialAidBasis_withMissingParameter(final String missing) {
		final var response = webTestClient.get()
			.uri(builder -> {
				builder.path(PATH);
				if (!"personalNumber".equals(missing)) {
					builder.queryParam("personalNumber", PERSONAL_NUMBER);
				}
				if (!"fromDate".equals(missing)) {
					builder.queryParam("fromDate", FROM_DATE);
				}
				if (!"toDate".equals(missing)) {
					builder.queryParam("toDate", TO_DATE);
				}
				return builder.build();
			})
			.exchange()
			.expectStatus().isBadRequest()
			.expectBody(ProblemResponse.class)
			.returnResult()
			.getResponseBody();

		assertThat(response).isNotNull();
		assertThat(response.getStatus()).isEqualTo(BAD_REQUEST);
		assertThat(response.getDetail()).contains(missing);
		verifyNoInteractions(ssbtekIntegrationMock);
	}

	@Test
	void getFinancialAidBasis_withNonIsoDate() {
		final var response = webTestClient.get()
			.uri(builder -> builder.path(PATH)
				.queryParam("personalNumber", PERSONAL_NUMBER)
				.queryParam("fromDate", "01/01/2025")
				.queryParam("toDate", TO_DATE)
				.build())
			.exchange()
			.expectStatus().isBadRequest()
			.expectBody(ProblemResponse.class)
			.returnResult()
			.getResponseBody();

		assertThat(response).isNotNull();
		assertThat(response.getStatus()).isEqualTo(BAD_REQUEST);
		assertThat(response.getDetail()).contains("fromDate");
		verifyNoInteractions(ssbtekIntegrationMock);
	}

	@Test
	void getFinancialAidBasis_withInvalidMunicipalityId() {
		final var response = webTestClient.get()
			.uri(builder -> builder.path("/{municipalityId}/financial-aid")
				.queryParam("personalNumber", PERSONAL_NUMBER)
				.queryParam("fromDate", FROM_DATE)
				.queryParam("toDate", TO_DATE)
				.build(INVALID_MUNICIPALITY_ID))
			.exchange()
			.expectStatus().isBadRequest()
			.expectBody(ConstraintViolationProblemResponse.class)
			.returnResult()
			.getResponseBody();

		assertThat(response).isNotNull();
		assertThat(response.getViolations())
			.extracting(Violation::field, Violation::message)
			.containsExactly(tuple("getFinancialAidBasis.municipalityId", "not a valid municipality ID"));
		verifyNoInteractions(ssbtekIntegrationMock);
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"9001011234", "189001011234", "19900101123X"
	})
	void getFinancialAidBasis_withInvalidPersonalNumber(final String personalNumber) {
		final var response = webTestClient.get()
			.uri(builder -> builder.path(PATH)
				.queryParam("personalNumber", personalNumber)
				.queryParam("fromDate", FROM_DATE)
				.queryParam("toDate", TO_DATE)
				.build())
			.exchange()
			.expectStatus().isBadRequest()
			.expectBody(ConstraintViolationProblemResponse.class)
			.returnResult()
			.getResponseBody();

		assertThat(response).isNotNull();
		assertThat(response.getViolations())
			.extracting(Violation::field, Violation::message)
			.containsExactly(tuple("getFinancialAidBasis.personalNumber", "must match the regular expression ^(19|20)[0-9]{10}$"));
		verifyNoInteractions(ssbtekIntegrationMock);
	}
}
