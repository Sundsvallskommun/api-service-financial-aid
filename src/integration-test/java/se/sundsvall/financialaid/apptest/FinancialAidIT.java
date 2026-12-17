package se.sundsvall.financialaid.apptest;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import se.sundsvall.dept44.test.AbstractAppTest;
import se.sundsvall.dept44.test.annotation.wiremock.WireMockAppTestSuite;
import se.sundsvall.financialaid.Application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;
import static org.springframework.http.HttpStatus.OK;

@ExtendWith(OutputCaptureExtension.class)
@Import(FinancialAidIT.FixedClockConfiguration.class)
@WireMockAppTestSuite(
	files = "classpath:/FinancialAidIT/",
	classes = Application.class)
class FinancialAidIT extends AbstractAppTest {

	@TestConfiguration
	static class FixedClockConfiguration {

		@Bean
		@Primary
		Clock fixedClock() {
			return Clock.fixed(Instant.parse("2025-07-15T10:00:00Z"), ZoneId.of("Europe/Stockholm"));
		}
	}

	private static final String MUNICIPALITY_ID = "2281";
	private static final String SERVICE_PATH = "/" + MUNICIPALITY_ID + "/financial-aid?personalNumber=199001011234&fromDate=2025-01-01&toDate=2025-06-30";
	private static final String EXPECTED_RESPONSE = "expected-response.json";
	private static final Pattern LOG_ENTRY_START = Pattern.compile("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}");

	@Test
	void test01_getFinancialAid_csn() {
		setupCall()
			.withServicePath(SERVICE_PATH)
			.withHttpMethod(GET)
			.withExpectedResponseStatus(OK)
			.withExpectedResponse(EXPECTED_RESPONSE)
			.sendRequestAndVerifyResponse();
	}

	@Test
	void test02_getFinancialAid_af() {
		setupCall()
			.withServicePath(SERVICE_PATH)
			.withHttpMethod(GET)
			.withExpectedResponseStatus(OK)
			.withExpectedResponse(EXPECTED_RESPONSE)
			.sendRequestAndVerifyResponse();
	}

	@Test
	void test03_getFinancialAid_fk() {
		setupCall()
			.withServicePath(SERVICE_PATH)
			.withHttpMethod(GET)
			.withExpectedResponseStatus(OK)
			.withExpectedResponse(EXPECTED_RESPONSE)
			.sendRequestAndVerifyResponse();
	}

	@Test
	void test04_getFinancialAid_skv() {
		setupCall()
			.withServicePath(SERVICE_PATH)
			.withHttpMethod(GET)
			.withExpectedResponseStatus(OK)
			.withExpectedResponse(EXPECTED_RESPONSE)
			.sendRequestAndVerifyResponse();
	}

	@Test
	void test05_getFinancialAid_so() {
		setupCall()
			.withServicePath(SERVICE_PATH)
			.withHttpMethod(GET)
			.withExpectedResponseStatus(OK)
			.withExpectedResponse(EXPECTED_RESPONSE)
			.sendRequestAndVerifyResponse();
	}

	@Test
	void test06_getFinancialAid_tns() {
		setupCall()
			.withServicePath(SERVICE_PATH)
			.withHttpMethod(GET)
			.withExpectedResponseStatus(OK)
			.withExpectedResponse(EXPECTED_RESPONSE)
			.sendRequestAndVerifyResponse();
	}

	@Test
	void test07_getFinancialAid_miv() {
		setupCall()
			.withServicePath(SERVICE_PATH)
			.withHttpMethod(GET)
			.withExpectedResponseStatus(OK)
			.withExpectedResponse(EXPECTED_RESPONSE)
			.sendRequestAndVerifyResponse();
	}

	@Test
	void test08_getFinancialAid_allAgencies() {
		setupCall()
			.withServicePath(SERVICE_PATH)
			.withHttpMethod(GET)
			.withExpectedResponseStatus(OK)
			.withExpectedResponse(EXPECTED_RESPONSE)
			.sendRequestAndVerifyResponse();
	}

	@Test
	void test09_getFinancialAid_connectionReset(final CapturedOutput output) {
		assertTransportFailure(output, "java\\.net\\.SocketException: Connection reset, durationMs=\\d+");
	}

	@Test
	void test10_getFinancialAid_emptyResponse(final CapturedOutput output) {
		assertTransportFailure(output, "org\\.apache\\.hc\\.core5\\.http\\.NoHttpResponseException: localhost:\\d+ failed to respond, durationMs=\\d+");
	}

	@Test
	void test11_getFinancialAid_soapFault(final CapturedOutput output) {
		setupCall()
			.withServicePath(SERVICE_PATH)
			.withHttpMethod(GET)
			.withExpectedResponseStatus(BAD_GATEWAY)
			.withExpectedResponse(EXPECTED_RESPONSE)
			.sendRequestAndVerifyResponse();

		assertThat(readServiceLogLines(output))
			.anyMatch(line -> line.contains("SSBTEK returned SOAP fault: faultCode={http://schemas.xmlsoap.org/soap/envelope/}Server, felkod=SSBT-TEST"))
			.noneMatch(line -> line.contains("Fault string for") || line.contains("Felmeddelande for"));
	}

	@Test
	void test12_getFinancialAid_agencyErrors(final CapturedOutput output) {
		setupCall()
			.withServicePath(SERVICE_PATH)
			.withHttpMethod(GET)
			.withExpectedResponseStatus(OK)
			.withExpectedResponse(EXPECTED_RESPONSE)
			.sendRequestAndVerifyResponse();

		assertThat(readServiceLogLines(output))
			.anyMatch(line -> line.contains(
				"SSBTEK response status: af=NO_DATA(BT/500: Det finns inga uppgifter om den efterfrågade personen hos Arbetsförmedlingen.), csn=ERROR(BT/-1006: Felaktig period), fk=NO_DATA(BT/403: Fel uppstod när aktörsinformation skulle hämtas.)"));
	}

	/**
	 * Leaves out WireMock's own entries, continuation lines included: it logs the stubbed response, fault string and all.
	 */
	private static List<String> readServiceLogLines(final CapturedOutput output) {
		final var lines = new ArrayList<String>();
		var insideWireMockEntry = false;
		for (final var line : output.getOut().lines().toList()) {
			if (LOG_ENTRY_START.matcher(line).lookingAt()) {
				insideWireMockEntry = line.contains("WireMock");
			}
			if (!insideWireMockEntry) {
				lines.add(line);
			}
		}
		return lines;
	}

	private void assertTransportFailure(final CapturedOutput output, final String expectedSummaryPattern) {
		setupCall()
			.withServicePath(SERVICE_PATH)
			.withHttpMethod(GET)
			.withExpectedResponseStatus(BAD_GATEWAY)
			.withExpectedResponse(EXPECTED_RESPONSE)
			.sendRequestAndVerifyResponse();

		assertThat(output.getOut())
			.containsPattern("SSBTEK transport failure: " + expectedSummaryPattern + ".*\\R"
				+ "org.springframework.ws.client.WebServiceIOException");
	}
}
