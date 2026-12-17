package se.sundsvall.financialaid.integration.ssbtek;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import se.sundsvall.dept44.problem.ThrowableProblem;
import se.sundsvall.dept44.requestid.RequestId;
import se.sundsvall.financialaid.api.model.AgencyStatus;
import se.sundsvall.financialaid.api.model.AgencyStatuses;
import ssbtek.ArbetsformedlingenSvar;
import ssbtek.CsnSvar;
import ssbtek.CsnSvarsData;
import ssbtek.FkSvarsData;
import ssbtek.ForsakringskassanSvar;
import ssbtek.KallaEnum;
import ssbtek.MigrationsverketSvar;
import ssbtek.SammansattBastjanstFraga;
import ssbtek.SammansattBastjanstSvar;
import ssbtek.SammansattBastjanstSvarData;

import static java.time.Month.AUGUST;
import static java.time.Month.FEBRUARY;
import static java.time.Month.JANUARY;
import static java.time.Month.JULY;
import static java.time.Month.JUNE;
import static java.time.Month.MAY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static se.sundsvall.financialaid.api.model.AgencyStatus.RESULT_DATA;
import static se.sundsvall.financialaid.api.model.AgencyStatus.RESULT_ERROR;
import static se.sundsvall.financialaid.api.model.AgencyStatus.RESULT_NOT_ASKED;
import static se.sundsvall.financialaid.api.model.AgencyStatus.RESULT_NO_DATA;

@ExtendWith({
	MockitoExtension.class, OutputCaptureExtension.class
})
class SSBTEKIntegrationTest {

	private static final String PERSONAL_NUMBER = "9001011234";
	private static final LocalDate FROM_DATE = LocalDate.of(2025, JANUARY, 1);
	private static final LocalDate TO_DATE = LocalDate.of(2025, JUNE, 30);
	private static final LocalDate TODAY = LocalDate.of(2025, JULY, 15);
	private static final ZoneId STOCKHOLM = ZoneId.of("Europe/Stockholm");

	@Mock
	private SSBTEKClient client;

	private SSBTEKIntegration integration;

	@BeforeEach
	void setUp() {
		integration = new SSBTEKIntegration(client, Clock.fixed(TODAY.atStartOfDay(STOCKHOLM).toInstant(), STOCKHOLM));
	}

	@Test
	void getFinancialAid_withToDateInTheFuture_throwsBadRequestWithoutCallingSsbtek() {
		assertThatThrownBy(() -> integration.getFinancialAid(PERSONAL_NUMBER, FROM_DATE, TODAY.plusDays(1)))
			.isInstanceOf(ThrowableProblem.class)
			.hasMessageContaining("toDate must not be in the future")
			.satisfies(thrown -> assertThat(((ThrowableProblem) thrown).getStatus().value()).isEqualTo(BAD_REQUEST.value()));
		verifyNoInteractions(client);
	}

	@Test
	void getFinancialAid_withToDateToday_callsSsbtek() {
		when(client.getBaseServiceInformation(any())).thenReturn(emptyResponse());

		integration.getFinancialAid(PERSONAL_NUMBER, FROM_DATE, TODAY);

		verify(client).getBaseServiceInformation(any());
	}

	@Test
	void getFinancialAid_withFromDateMoreThan24MonthsBack_throwsBadRequestWithoutCallingSsbtek() {
		assertThatThrownBy(() -> integration.getFinancialAid(PERSONAL_NUMBER, TODAY.minusMonths(24), TO_DATE))
			.isInstanceOf(ThrowableProblem.class)
			.hasMessageContaining("fromDate must not be more than 24 months back")
			.satisfies(thrown -> assertThat(((ThrowableProblem) thrown).getStatus().value()).isEqualTo(BAD_REQUEST.value()));
		verifyNoInteractions(client);
	}

	@Test
	void getFinancialAid_withExactly24MonthsEndingToday_sendsWholePeriodInGeneralParameters() {
		when(client.getBaseServiceInformation(any())).thenReturn(emptyResponse());

		integration.getFinancialAid(PERSONAL_NUMBER, TODAY.minusMonths(24).plusDays(1), TODAY);

		final var tidsperiod = captureRequest().getGenerellaFrageparametrar().getTidsperiod();
		assertThat(tidsperiod.getFromDatum()).hasToString("2023-07-16");
		assertThat(tidsperiod.getTomDatum()).hasToString("2025-07-15");
	}

	@Test
	void getFinancialAid_withToDateAtEndOfFebruary_asksAfFromTheLeapDay() {
		when(client.getBaseServiceInformation(any())).thenReturn(emptyResponse());

		integration.getFinancialAid(PERSONAL_NUMBER, LocalDate.of(2023, AUGUST, 1), LocalDate.of(2025, FEBRUARY, 28));

		// Twelve calendar months counted inclusively hold 366 days when they span 29 February
		final var af = captureRequest().getSpecifikaFrageparametrar().getAF();
		assertThat(af.getTidsperiod().getFromDatum()).hasToString("2024-02-29");
		assertThat(af.getTidsperiod().getTomDatum()).hasToString("2025-02-28");
	}

	@Test
	void getFinancialAid_withPeriodLongerThan12Months_asksAfForTheLast12Months() {
		when(client.getBaseServiceInformation(any())).thenReturn(emptyResponse());

		integration.getFinancialAid(PERSONAL_NUMBER, TODAY.minusMonths(24).plusDays(1), LocalDate.of(2025, JUNE, 30));

		final var af = captureRequest().getSpecifikaFrageparametrar().getAF();
		assertThat(af.isInkludera()).isTrue();
		assertThat(af.getTidsperiod().getFromDatum()).hasToString("2024-07-01");
		assertThat(af.getTidsperiod().getTomDatum()).hasToString("2025-06-30");
	}

	@Test
	void getFinancialAid_withPeriodWithin12Months_asksAfForTheWholePeriod() {
		when(client.getBaseServiceInformation(any())).thenReturn(emptyResponse());

		integration.getFinancialAid(PERSONAL_NUMBER, FROM_DATE, TO_DATE);

		final var af = captureRequest().getSpecifikaFrageparametrar().getAF();
		assertThat(af.getTidsperiod().getFromDatum()).hasToString(FROM_DATE.toString());
		assertThat(af.getTidsperiod().getTomDatum()).hasToString(TO_DATE.toString());
	}

	@Test
	void getFinancialAid_withPeriodStartingMoreThan2MonthsBack_asksCsnFrom2MonthsBack() {
		when(client.getBaseServiceInformation(any())).thenReturn(emptyResponse());

		integration.getFinancialAid(PERSONAL_NUMBER, FROM_DATE, TO_DATE);

		final var csn = captureRequest().getSpecifikaFrageparametrar().getCSN();
		assertThat(csn.isInkludera()).isTrue();
		assertThat(csn.getTidsperiod().getFromDatum()).hasToString("2025-05-15");
		assertThat(csn.getTidsperiod().getTomDatum()).hasToString(TO_DATE.toString());
	}

	@Test
	void getFinancialAid_withPeriodWithin2Months_asksCsnForTheWholePeriod() {
		when(client.getBaseServiceInformation(any())).thenReturn(emptyResponse());

		integration.getFinancialAid(PERSONAL_NUMBER, LocalDate.of(2025, JUNE, 1), TO_DATE);

		final var csn = captureRequest().getSpecifikaFrageparametrar().getCSN();
		assertThat(csn.getTidsperiod().getFromDatum()).hasToString("2025-06-01");
	}

	@Test
	void getFinancialAid_withPeriodEndingMoreThan2MonthsBack_doesNotAskCsn() {
		when(client.getBaseServiceInformation(any())).thenReturn(emptyResponse());

		integration.getFinancialAid(PERSONAL_NUMBER, FROM_DATE, TODAY.minusMonths(2).minusDays(1));

		final var csn = captureRequest().getSpecifikaFrageparametrar().getCSN();
		assertThat(csn.isInkludera()).isFalse();
		assertThat(csn.getTidsperiod()).isNull();
	}

	@Test
	void getFinancialAid_withPeriodEndingExactly2MonthsBack_asksCsnForThatDay() {
		when(client.getBaseServiceInformation(any())).thenReturn(emptyResponse());

		integration.getFinancialAid(PERSONAL_NUMBER, FROM_DATE, TODAY.minusMonths(2));

		final var csn = captureRequest().getSpecifikaFrageparametrar().getCSN();
		assertThat(csn.isInkludera()).isTrue();
		assertThat(csn.getTidsperiod().getFromDatum()).hasToString("2025-05-15");
		assertThat(csn.getTidsperiod().getTomDatum()).hasToString("2025-05-15");
	}

	@Test
	void getFinancialAid_sendsArendeidentitetOfAtMost31Characters() {
		when(client.getBaseServiceInformation(any())).thenReturn(emptyResponse());

		integration.getFinancialAid(PERSONAL_NUMBER, FROM_DATE, TO_DATE);

		assertThat(captureRequest().getGenerellaFrageparametrar().getArendeidentitet()).matches("[0-9a-f]{31}");
	}

	@Test
	void getFinancialAid_withoutAgencyData_returnsEmptyObjectPerAgency() {
		when(client.getBaseServiceInformation(any())).thenReturn(emptyResponse());

		final var result = integration.getFinancialAid(PERSONAL_NUMBER, FROM_DATE, TO_DATE);

		assertThat(List.of(result.af(), result.csn(), result.fk(), result.skv(), result.so(), result.tns(), result.miv()))
			.containsOnly(Map.of());
	}

	@Test
	void getFinancialAid_returnsStatusWithResultAndPeriodPerAgency() {
		final var responseData = new SammansattBastjanstSvarData()
			.withAF(new ArbetsformedlingenSvar().withError(new ssbtek.Error()
				.withKalla(KallaEnum.BT)
				.withFelkod("303")
				.withFelmeddelande("Angiven period är större än tolv månader")))
			.withCSN(new CsnSvar().withData(new CsnSvarsData().withSvar("<svar><a>1</a></svar>".getBytes(StandardCharsets.UTF_8))))
			.withFK(new ForsakringskassanSvar());
		when(client.getBaseServiceInformation(any())).thenReturn(new SammansattBastjanstSvar().withSvarsdata(responseData));

		final var status = integration.getFinancialAid(PERSONAL_NUMBER, FROM_DATE, TO_DATE).status();

		assertThat(status).isEqualTo(new AgencyStatuses(
			new AgencyStatus(RESULT_ERROR, FROM_DATE, TO_DATE, "BT", "303"),
			new AgencyStatus(RESULT_DATA, LocalDate.of(2025, MAY, 15), TO_DATE, null, null),
			new AgencyStatus(RESULT_NO_DATA, FROM_DATE, TO_DATE, null, null),
			new AgencyStatus(RESULT_ERROR, FROM_DATE, TO_DATE, null, null),
			new AgencyStatus(RESULT_ERROR, FROM_DATE, TO_DATE, null, null),
			new AgencyStatus(RESULT_ERROR, FROM_DATE, TO_DATE, null, null),
			new AgencyStatus(RESULT_ERROR, FROM_DATE, TO_DATE, null, null)));
	}

	@Test
	void getFinancialAid_withPeriodLongerThan12Months_returnsAfPeriodOfTheLast12Months() {
		when(client.getBaseServiceInformation(any())).thenReturn(emptyResponse());

		final var status = integration.getFinancialAid(PERSONAL_NUMBER, TODAY.minusMonths(24).plusDays(1), TO_DATE).status();

		assertThat(status.af()).isEqualTo(new AgencyStatus(RESULT_ERROR, LocalDate.of(2024, JULY, 1), TO_DATE, null, null));
	}

	@Test
	void getFinancialAid_withCsnNotAsked_returnsNotAskedWithoutPeriod() {
		when(client.getBaseServiceInformation(any())).thenReturn(emptyResponse());

		final var status = integration.getFinancialAid(PERSONAL_NUMBER, FROM_DATE, TODAY.minusMonths(2).minusDays(1)).status();

		assertThat(status.csn()).isEqualTo(new AgencyStatus(RESULT_NOT_ASKED, null, null, null, null));
	}

	@Test
	void getFinancialAid_withAfAndMivNotKnowingThePerson_returnsNoData() {
		final var responseData = new SammansattBastjanstSvarData()
			.withAF(new ArbetsformedlingenSvar().withError(new ssbtek.Error()
				.withKalla(KallaEnum.BT)
				.withFelkod("500")
				.withFelmeddelande("Det finns inga uppgifter om den efterfrågade personen hos Arbetsförmedlingen.")))
			.withMIV(new MigrationsverketSvar().withError(new ssbtek.Error()
				.withKalla(KallaEnum.SSBT)
				.withFelkod("200")
				.withFelmeddelande("Det finns inga uppgifter om det efterfrågade personnumret hos Migrationsverket")));
		when(client.getBaseServiceInformation(any())).thenReturn(new SammansattBastjanstSvar().withSvarsdata(responseData));

		final var status = integration.getFinancialAid(PERSONAL_NUMBER, FROM_DATE, TO_DATE).status();

		assertThat(status.af()).isEqualTo(new AgencyStatus(RESULT_NO_DATA, FROM_DATE, TO_DATE, null, null));
		assertThat(status.miv()).isEqualTo(new AgencyStatus(RESULT_NO_DATA, FROM_DATE, TO_DATE, null, null));
	}

	@Test
	void getFinancialAid_withFkFailingToFetchActorInformation_returnsAndLogsNoData(final CapturedOutput output) {
		final var responseData = new SammansattBastjanstSvarData()
			.withFK(new ForsakringskassanSvar().withError(new ssbtek.Error()
				.withKalla(KallaEnum.BT)
				.withFelkod("403")
				.withFelmeddelande("Fel uppstod när aktörsinformation skulle hämtas.")));
		when(client.getBaseServiceInformation(any())).thenReturn(new SammansattBastjanstSvar().withSvarsdata(responseData));

		final var result = integration.getFinancialAid(PERSONAL_NUMBER, FROM_DATE, TO_DATE);

		assertThat(result.status().fk()).isEqualTo(new AgencyStatus(RESULT_NO_DATA, FROM_DATE, TO_DATE, null, null));
		assertThat(output.getOut()).contains("fk=NO_DATA(BT/403: Fel uppstod när aktörsinformation skulle hämtas.)");
	}

	@Test
	void getFinancialAid_withFk403AndAnotherMessage_returnsError() {
		final var responseData = new SammansattBastjanstSvarData()
			.withFK(new ForsakringskassanSvar().withError(new ssbtek.Error().withKalla(KallaEnum.BT).withFelkod("403").withFelmeddelande("Forbidden")));
		when(client.getBaseServiceInformation(any())).thenReturn(new SammansattBastjanstSvar().withSvarsdata(responseData));

		final var status = integration.getFinancialAid(PERSONAL_NUMBER, FROM_DATE, TO_DATE).status();

		assertThat(status.fk()).isEqualTo(new AgencyStatus(RESULT_ERROR, FROM_DATE, TO_DATE, "BT", "403"));
	}

	@Test
	void getFinancialAid_withPersonUnknownCodeFromAnotherSourceOrAgency_returnsError() {
		final var responseData = new SammansattBastjanstSvarData()
			.withAF(new ArbetsformedlingenSvar().withError(new ssbtek.Error().withKalla(KallaEnum.SSBT).withFelkod("500").withFelmeddelande("Det finns inga uppgifter")))
			.withFK(new ForsakringskassanSvar().withError(new ssbtek.Error().withKalla(KallaEnum.BT).withFelkod("500").withFelmeddelande("Det finns inga uppgifter")))
			.withMIV(new MigrationsverketSvar().withError(new ssbtek.Error().withKalla(KallaEnum.BT).withFelkod("200").withFelmeddelande("Det finns inga uppgifter")));
		when(client.getBaseServiceInformation(any())).thenReturn(new SammansattBastjanstSvar().withSvarsdata(responseData));

		final var status = integration.getFinancialAid(PERSONAL_NUMBER, FROM_DATE, TO_DATE).status();

		assertThat(status.af()).isEqualTo(new AgencyStatus(RESULT_ERROR, FROM_DATE, TO_DATE, "SSBT", "500"));
		assertThat(status.fk()).isEqualTo(new AgencyStatus(RESULT_ERROR, FROM_DATE, TO_DATE, "BT", "500"));
		assertThat(status.miv()).isEqualTo(new AgencyStatus(RESULT_ERROR, FROM_DATE, TO_DATE, "BT", "200"));
	}

	@Test
	void getFinancialAid_withPersonUnknownCodeAndAnotherMessage_returnsError() {
		final var responseData = new SammansattBastjanstSvarData()
			.withAF(new ArbetsformedlingenSvar().withError(new ssbtek.Error().withKalla(KallaEnum.BT).withFelkod("500").withFelmeddelande("Internal Server Error")))
			.withMIV(new MigrationsverketSvar().withError(new ssbtek.Error().withKalla(KallaEnum.SSBT).withFelkod("200")));
		when(client.getBaseServiceInformation(any())).thenReturn(new SammansattBastjanstSvar().withSvarsdata(responseData));

		final var status = integration.getFinancialAid(PERSONAL_NUMBER, FROM_DATE, TO_DATE).status();

		assertThat(status.af()).isEqualTo(new AgencyStatus(RESULT_ERROR, FROM_DATE, TO_DATE, "BT", "500"));
		assertThat(status.miv()).isEqualTo(new AgencyStatus(RESULT_ERROR, FROM_DATE, TO_DATE, "SSBT", "200"));
	}

	@Test
	void getFinancialAid_withAgencyNotKnowingThePerson_logsNoDataWithErrorMessage(final CapturedOutput output) {
		final var responseData = new SammansattBastjanstSvarData()
			.withAF(new ArbetsformedlingenSvar().withError(new ssbtek.Error()
				.withKalla(KallaEnum.BT)
				.withFelkod("500")
				.withFelmeddelande("Det finns inga uppgifter om den efterfrågade personen hos Arbetsförmedlingen.")));
		when(client.getBaseServiceInformation(any())).thenReturn(new SammansattBastjanstSvar().withSvarsdata(responseData));

		integration.getFinancialAid(PERSONAL_NUMBER, FROM_DATE, TO_DATE);

		assertThat(output.getOut()).contains("af=NO_DATA(BT/500: Det finns inga uppgifter om den efterfrågade personen hos Arbetsförmedlingen.)");
	}

	@Test
	void getFinancialAid_withErrorWithoutKalla_returnsErrorWithoutSource() {
		final var responseData = new SammansattBastjanstSvarData()
			.withMIV(new MigrationsverketSvar().withError(new ssbtek.Error().withFelkod("200")));
		when(client.getBaseServiceInformation(any())).thenReturn(new SammansattBastjanstSvar().withSvarsdata(responseData));

		final var status = integration.getFinancialAid(PERSONAL_NUMBER, FROM_DATE, TO_DATE).status();

		assertThat(status.miv()).isEqualTo(new AgencyStatus(RESULT_ERROR, FROM_DATE, TO_DATE, null, "200"));
	}

	@Test
	void getFinancialAid_withFromDateAfterToDate_throwsBadRequestWithoutCallingSsbtek() {
		assertThatThrownBy(() -> integration.getFinancialAid(PERSONAL_NUMBER, TO_DATE, FROM_DATE))
			.isInstanceOf(ThrowableProblem.class)
			.hasMessageContaining("fromDate must not be after toDate")
			.satisfies(thrown -> assertThat(((ThrowableProblem) thrown).getStatus().value()).isEqualTo(BAD_REQUEST.value()));
		verifyNoInteractions(client);
	}

	@Test
	void getFinancialAid_withSameFromAndToDate_callsSsbtek() {
		when(client.getBaseServiceInformation(any())).thenReturn(emptyResponse());

		integration.getFinancialAid(PERSONAL_NUMBER, FROM_DATE, FROM_DATE);

		verify(client).getBaseServiceInformation(any());
	}

	@Test
	void getFinancialAid_buildsRequestWithPersonAndDates() {
		when(client.getBaseServiceInformation(any())).thenReturn(emptyResponse());

		integration.getFinancialAid(PERSONAL_NUMBER, FROM_DATE, TO_DATE);

		final var request = captureRequest();
		final var generella = request.getGenerellaFrageparametrar();
		assertThat(generella.getPersonidentitet()).isEqualTo(PERSONAL_NUMBER);
		assertThat(generella.getTidsperiod().getFromDatum().toString()).isEqualTo(FROM_DATE.toString());
		assertThat(generella.getTidsperiod().getTomDatum().toString()).isEqualTo(TO_DATE.toString());
		assertThat(generella.getArendeidentitet()).isNotBlank();
		assertThat(generella.getSyfte()).isEqualTo("Beslut om eller kontroll av Ekonomisk försörjningsstöd");
		assertThat(generella.getLagtext()).isEqualTo("11 kap. 11 a § socialtjänstlagen (2001:453), 5 § förordning (2008:975) om uppgiftsskyldighet i vissa fall enligt socialtjänstlagen.");
		assertThat(generella.isFraganSkallInkluderasISvaret()).isFalse();
	}

	@Test
	void getFinancialAid_buildsRequestWithIngivareDetails() {
		when(client.getBaseServiceInformation(any())).thenReturn(emptyResponse());

		integration.getFinancialAid(PERSONAL_NUMBER, FROM_DATE, TO_DATE);

		final var ingivare = captureRequest().getGenerellaFrageparametrar().getIngivare();
		assertThat(ingivare.getOrganisationsnummer()).isEqualTo("162120002411");
		assertThat(ingivare.getNamn()).isEqualTo("Sundsvalls kommun");
		assertThat(ingivare.getHandlaggare()).isEqualTo("system");
	}

	@Test
	void getFinancialAid_buildsRequestWithAllAgenciesIncluded() {
		when(client.getBaseServiceInformation(any())).thenReturn(emptyResponse());

		integration.getFinancialAid(PERSONAL_NUMBER, FROM_DATE, TO_DATE);

		final var specifika = captureRequest().getSpecifikaFrageparametrar();
		assertThat(specifika.getAF().isInkludera()).isTrue();
		assertThat(specifika.getCSN().isInkludera()).isTrue();
		assertThat(specifika.getFK().isInkludera()).isTrue();
		assertThat(specifika.getSKV().isInkludera()).isTrue();
		assertThat(specifika.getSO().isInkludera()).isTrue();
		assertThat(specifika.getTNS().isInkludera()).isTrue();
		assertThat(specifika.getMIV().isInkludera()).isTrue();
	}

	@Test
	void getFinancialAid_buildsFkLefiJsonRequestWithPersonAndDates() {
		when(client.getBaseServiceInformation(any())).thenReturn(emptyResponse());

		integration.getFinancialAid(PERSONAL_NUMBER, FROM_DATE, TO_DATE);

		final var fkFraga = captureRequest().getSpecifikaFrageparametrar().getFK().getFraga();
		assertThat(fkFraga.getVersion()).isEqualTo("v9");
		assertThat(fkFraga.getAktorsid()).isEqualTo("026-51");
		final var lefiJson = new String(fkFraga.getLefiJsonFraga(), StandardCharsets.UTF_8);
		assertThat(lefiJson)
			.contains("\"personnummer\": \"" + PERSONAL_NUMBER + "\"")
			.contains("\"from\": \"" + FROM_DATE + "\"")
			.contains("\"tom\": \"" + TO_DATE + "\"");
	}

	@Test
	void getFinancialAid_eachCallProducesUniqueArendeidentitet() {
		when(client.getBaseServiceInformation(any())).thenReturn(emptyResponse());

		integration.getFinancialAid(PERSONAL_NUMBER, FROM_DATE, TO_DATE);
		integration.getFinancialAid(PERSONAL_NUMBER, FROM_DATE, TO_DATE);

		final var captor = ArgumentCaptor.forClass(SammansattBastjanstFraga.class);
		verify(client, times(2)).getBaseServiceInformation(captor.capture());
		final var ids = captor.getAllValues().stream()
			.map(request -> request.getGenerellaFrageparametrar().getArendeidentitet())
			.toList();
		assertThat(ids).doesNotHaveDuplicates();
	}

	@Test
	void getFinancialAid_usesRequestIdAsKorrelationsid() {
		when(client.getBaseServiceInformation(any())).thenReturn(emptyResponse());
		RequestId.init("request-id-123");
		try {
			integration.getFinancialAid(PERSONAL_NUMBER, FROM_DATE, TO_DATE);
		} finally {
			RequestId.reset();
		}

		assertThat(captureRequest().getGenerellaFrageparametrar().getKorrelationsid()).isEqualTo("request-id-123");
	}

	@Test
	void getFinancialAid_logsPersonalNumberOnlyInRequestLine(final CapturedOutput output) {
		when(client.getBaseServiceInformation(any())).thenReturn(emptyResponse());

		integration.getFinancialAid(PERSONAL_NUMBER, FROM_DATE, TO_DATE);

		assertThat(output.getOut())
			.contains("Received financial aid request: personalNumber=" + PERSONAL_NUMBER + ", fromDate=" + FROM_DATE + ", toDate=" + TO_DATE)
			.containsOnlyOnce(PERSONAL_NUMBER);
	}

	@Test
	void getFinancialAid_logsStatusPerAgencyWithErrorMessage(final CapturedOutput output) {
		final var responseData = new SammansattBastjanstSvarData()
			.withAF(new ArbetsformedlingenSvar().withError(new ssbtek.Error()
				.withKalla(KallaEnum.SSBT)
				.withFelkod("TIMEOUT")
				.withFelmeddelande("Timeout in AF", "Try again later")))
			.withCSN(new CsnSvar().withData(new CsnSvarsData().withSvar("<svar><a>1</a></svar>".getBytes(StandardCharsets.UTF_8))))
			.withFK(new ForsakringskassanSvar());
		when(client.getBaseServiceInformation(any())).thenReturn(new SammansattBastjanstSvar().withSvarsdata(responseData));

		integration.getFinancialAid(PERSONAL_NUMBER, FROM_DATE, TO_DATE);

		assertThat(output.getOut())
			.containsPattern("SSBTEK response status: af=ERROR\\(SSBT/TIMEOUT: Timeout in AF; Try again later\\), csn=DATA, fk=EMPTY, skv=MISSING, so=MISSING, tns=MISSING, miv=MISSING, durationMs=\\d+");
	}

	@Test
	void getFinancialAid_withLineBreakInErrorMessage_logsItOnOneLine(final CapturedOutput output) {
		final var responseData = new SammansattBastjanstSvarData()
			.withFK(new ForsakringskassanSvar().withError(new ssbtek.Error()
				.withKalla(KallaEnum.BT)
				.withFelkod("403")
				.withFelmeddelande("Forbidden\nINFO forged line\r\tend")));
		when(client.getBaseServiceInformation(any())).thenReturn(new SammansattBastjanstSvar().withSvarsdata(responseData));

		integration.getFinancialAid(PERSONAL_NUMBER, FROM_DATE, TO_DATE);

		assertThat(output.getOut()).contains("fk=ERROR(BT/403: Forbidden INFO forged line  end)");
	}

	@Test
	void getFinancialAid_withSwedishLettersInErrorMessage_keepsThem(final CapturedOutput output) {
		final var responseData = new SammansattBastjanstSvarData()
			.withAF(new ArbetsformedlingenSvar().withError(new ssbtek.Error()
				.withKalla(KallaEnum.BT)
				.withFelkod("303")
				.withFelmeddelande("Angiven period är större än tolv månader, korrigera frågan och ställ om den.")));
		when(client.getBaseServiceInformation(any())).thenReturn(new SammansattBastjanstSvar().withSvarsdata(responseData));

		integration.getFinancialAid(PERSONAL_NUMBER, FROM_DATE, TO_DATE);

		assertThat(output.getOut()).contains("af=ERROR(BT/303: Angiven period är större än tolv månader, korrigera frågan och ställ om den.)");
	}

	@Test
	void getFinancialAid_withUnicodeLineBreaksInErrorMessage_logsItOnOneLine(final CapturedOutput output) {
		final var responseData = new SammansattBastjanstSvarData()
			.withFK(new ForsakringskassanSvar().withError(new ssbtek.Error()
				.withKalla(KallaEnum.BT)
				.withFelkod("403")
				.withFelmeddelande(String.join("", "a", Character.toString(0x85), "b", Character.toString(0x2028), "c", Character.toString(0x2029), "d"))));
		when(client.getBaseServiceInformation(any())).thenReturn(new SammansattBastjanstSvar().withSvarsdata(responseData));

		integration.getFinancialAid(PERSONAL_NUMBER, FROM_DATE, TO_DATE);

		assertThat(output.getOut()).contains("fk=ERROR(BT/403: a b c d)");
	}

	@Test
	void getFinancialAid_withLongErrorMessage_logsTheFirst500Characters(final CapturedOutput output) {
		final var responseData = new SammansattBastjanstSvarData()
			.withAF(new ArbetsformedlingenSvar().withError(new ssbtek.Error()
				.withKalla(KallaEnum.BT)
				.withFelkod("500")
				.withFelmeddelande("x".repeat(500) + "y")));
		when(client.getBaseServiceInformation(any())).thenReturn(new SammansattBastjanstSvar().withSvarsdata(responseData));

		integration.getFinancialAid(PERSONAL_NUMBER, FROM_DATE, TO_DATE);

		assertThat(output.getOut())
			.contains("af=ERROR(BT/500: " + "x".repeat(500) + ")")
			.doesNotContain("xy");
	}

	@Test
	void getFinancialAid_withCsnNotAsked_logsNotAsked(final CapturedOutput output) {
		when(client.getBaseServiceInformation(any())).thenReturn(emptyResponse());

		integration.getFinancialAid(PERSONAL_NUMBER, FROM_DATE, TODAY.minusMonths(2).minusDays(1));

		assertThat(output.getOut()).contains("SSBTEK response status: af=MISSING, csn=NOT_ASKED, fk=MISSING");
	}

	@Test
	void getFinancialAid_onUnparsableAgencyResponse_namesAgencyInError() {
		final var responseData = new SammansattBastjanstSvarData()
			.withFK(new ForsakringskassanSvar().withData(new FkSvarsData().withLefiJsonSvar("not json".getBytes(StandardCharsets.UTF_8))));
		when(client.getBaseServiceInformation(any())).thenReturn(new SammansattBastjanstSvar().withSvarsdata(responseData));

		assertThatThrownBy(() -> integration.getFinancialAid(PERSONAL_NUMBER, FROM_DATE, TO_DATE))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageStartingWith("Failed to map fk response: Failed to parse FK JSON response")
			.hasNoCause();
	}

	private SammansattBastjanstFraga captureRequest() {
		final var captor = ArgumentCaptor.forClass(SammansattBastjanstFraga.class);
		verify(client).getBaseServiceInformation(captor.capture());
		return captor.getValue();
	}

	private static SammansattBastjanstSvar emptyResponse() {
		return new SammansattBastjanstSvar().withSvarsdata(new SammansattBastjanstSvarData());
	}
}
