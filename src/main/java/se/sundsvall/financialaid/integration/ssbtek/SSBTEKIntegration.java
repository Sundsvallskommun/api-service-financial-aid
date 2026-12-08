package se.sundsvall.financialaid.integration.ssbtek;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import javax.xml.datatype.DatatypeFactory;
import javax.xml.datatype.XMLGregorianCalendar;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.requestid.RequestId;
import se.sundsvall.financialaid.Constants;
import se.sundsvall.financialaid.service.ResponseMapper;
import ssbtek.AkassornasSamorganisation;
import ssbtek.AkassornasSamorganisationSvar;
import ssbtek.Arbetsformedlingen;
import ssbtek.ArbetsformedlingenSvar;
import ssbtek.Csn;
import ssbtek.CsnSvar;
import ssbtek.Forsakringskassan;
import ssbtek.ForsakringskassanFraga;
import ssbtek.ForsakringskassanSvar;
import ssbtek.GenerellaFrageparametrar;
import ssbtek.Ingivare;
import ssbtek.Migrationsverket;
import ssbtek.MigrationsverketSvar;
import ssbtek.SammansattBastjanstFraga;
import ssbtek.SammansattBastjanstSvarData;
import ssbtek.Skatteverket;
import ssbtek.SkatteverketSvar;
import ssbtek.SpecifikaFrageparametrar;
import ssbtek.Tidsperiod;
import ssbtek.Transportstyrelsen;
import ssbtek.TransportstyrelsenSvar;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static se.sundsvall.dept44.util.LogUtils.sanitizeForLogging;

@Component
public class SSBTEKIntegration {

	private static final Logger LOG = LoggerFactory.getLogger(SSBTEKIntegration.class);

	private static final DatatypeFactory DATATYPE_FACTORY = createDatatypeFactory();
	private static final String ORGANISATION_NR = "162120002411";
	private static final String ORGANISATION_NAME = "Sundsvalls kommun";
	private static final String FK_AKTORSID = "026-51";
	private static final String FK_VERSION = "v9";

	private static DatatypeFactory createDatatypeFactory() {
		try {
			return DatatypeFactory.newInstance();
		} catch (final Exception exception) {
			throw new IllegalStateException("Failed to init DatatypeFactory", exception);
		}
	}

	private final SSBTEKClient client;

	public SSBTEKIntegration(final SSBTEKClient client) {
		this.client = client;
	}

	public Map<String, Map<String, Object>> getFinancialAid(final String personalNumber, final LocalDate fromDate, final LocalDate toDate) {
		if (fromDate.isAfter(toDate)) {
			throw Problem.valueOf(BAD_REQUEST, "fromDate must not be after toDate");
		}
		LOG.info("Received financial aid request: personalNumber={}, fromDate={}, toDate={}",
			sanitizeForLogging(personalNumber),
			sanitizeForLogging(fromDate.toString()),
			sanitizeForLogging(toDate.toString()));
		final var start = System.nanoTime();
		final var response = client.getBaseServiceInformation(buildRequest(personalNumber, fromDate, toDate));
		final var responseData = response.getSvarsdata();
		logResponseStatus(responseData, SSBTEKClient.elapsedMs(start));

		return mapResponse(responseData);
	}

	private static void logResponseStatus(final SammansattBastjanstSvarData responseData, final long durationMs) {
		LOG.info("SSBTEK response status: af={}, csn={}, fk={}, skv={}, so={}, tns={}, miv={}, durationMs={}",
			status(responseData.getAF(), ArbetsformedlingenSvar::getData, ArbetsformedlingenSvar::getError),
			status(responseData.getCSN(), CsnSvar::getData, CsnSvar::getError),
			status(responseData.getFK(), ForsakringskassanSvar::getData, ForsakringskassanSvar::getError),
			status(responseData.getSKV(), SkatteverketSvar::getData, SkatteverketSvar::getError),
			status(responseData.getSO(), AkassornasSamorganisationSvar::getData, AkassornasSamorganisationSvar::getError),
			status(responseData.getTNS(), TransportstyrelsenSvar::getData, TransportstyrelsenSvar::getError),
			status(responseData.getMIV(), MigrationsverketSvar::getData, MigrationsverketSvar::getError),
			durationMs);
	}

	/**
	 * Logs only kalla and felkod of an agency error: felmeddelande is free text from the agency and may hold personal data.
	 */
	private static <T> String status(final T agencyResponse, final Function<T, Object> data, final Function<T, ssbtek.Error> error) {
		if (agencyResponse == null) {
			return "MISSING";
		}
		final var agencyError = error.apply(agencyResponse);
		if (agencyError != null) {
			return "ERROR(%s/%s)".formatted(agencyError.getKalla(), sanitizeForLogging(agencyError.getFelkod()));
		}
		return data.apply(agencyResponse) == null ? "EMPTY" : "DATA";
	}

	private static Map<String, Map<String, Object>> mapResponse(final SammansattBastjanstSvarData responseData) {
		final var result = new LinkedHashMap<String, Map<String, Object>>();
		result.put(Constants.AGENCY_AF, map(Constants.AGENCY_AF, () -> ResponseMapper.mapAf(responseData.getAF())));
		result.put(Constants.AGENCY_CSN, map(Constants.AGENCY_CSN, () -> ResponseMapper.mapCsn(responseData.getCSN())));
		result.put(Constants.AGENCY_FK, map(Constants.AGENCY_FK, () -> ResponseMapper.mapFk(responseData.getFK())));
		result.put(Constants.AGENCY_SKV, map(Constants.AGENCY_SKV, () -> ResponseMapper.mapSkv(responseData.getSKV())));
		result.put(Constants.AGENCY_SO, map(Constants.AGENCY_SO, () -> ResponseMapper.mapSo(responseData.getSO())));
		result.put(Constants.AGENCY_TNS, map(Constants.AGENCY_TNS, () -> ResponseMapper.mapTns(responseData.getTNS())));
		result.put(Constants.AGENCY_MIV, map(Constants.AGENCY_MIV, () -> ResponseMapper.mapMiv(responseData.getMIV())));
		return result;
	}

	private static Map<String, Object> map(final String agency, final Supplier<Map<String, Object>> mapper) {
		try {
			return mapper.get();
		} catch (final IllegalStateException exception) {
			throw new IllegalStateException("Failed to map %s response: %s".formatted(agency, exception.getMessage()));
		}
	}

	private static SammansattBastjanstFraga buildRequest(final String personalNumber, final LocalDate fromDate, final LocalDate toDate) {
		return new SammansattBastjanstFraga()
			.withGenerellaFrageparametrar(new GenerellaFrageparametrar()
				.withKorrelationsid(RequestId.get())
				.withFraganSkallInkluderasISvaret(false)
				.withIngivare(new Ingivare()
					.withOrganisationsnummer(ORGANISATION_NR)
					.withNamn(ORGANISATION_NAME)
					.withHandlaggare("system"))
				.withPersonidentitet(personalNumber)
				.withArendeidentitet(UUID.randomUUID().toString())
				.withTidsperiod(new Tidsperiod()
					.withFromDatum(toXmlDate(fromDate))
					.withTomDatum(toXmlDate(toDate)))
				.withSyfte("Beslut om eller kontroll av Ekonomisk försörjningsstöd")
				.withLagtext("11 kap. 11 a § socialtjänstlagen (2001:453), 5 § förordning (2008:975) om uppgiftsskyldighet i vissa fall enligt socialtjänstlagen."))
			.withSpecifikaFrageparametrar(new SpecifikaFrageparametrar()
				.withAF(new Arbetsformedlingen().withInkludera(true))
				.withCSN(new Csn().withInkludera(true))
				.withFK(new Forsakringskassan()
					.withInkludera(true)
					.withFraga(new ForsakringskassanFraga()
						.withVersion(FK_VERSION)
						.withAktorsid(FK_AKTORSID)
						.withLefiJsonFraga(buildLefiJsonRequest(personalNumber, fromDate, toDate))))
				.withSKV(new Skatteverket().withInkludera(true))
				.withSO(new AkassornasSamorganisation().withInkludera(true))
				.withTNS(new Transportstyrelsen().withInkludera(true))
				.withMIV(new Migrationsverket().withInkludera(true)));
	}

	private static byte[] buildLefiJsonRequest(final String personalNumber, final LocalDate fromDate, final LocalDate toDate) {
		return Constants.LEFI_JSON_TEMPLATE.formatted(personalNumber, fromDate, toDate).getBytes(StandardCharsets.UTF_8);
	}

	private static XMLGregorianCalendar toXmlDate(final LocalDate date) {
		return DATATYPE_FACTORY.newXMLGregorianCalendar(date.toString());
	}
}
