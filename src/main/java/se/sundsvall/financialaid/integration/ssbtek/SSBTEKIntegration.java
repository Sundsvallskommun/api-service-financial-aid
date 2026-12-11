package se.sundsvall.financialaid.integration.ssbtek;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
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
import se.sundsvall.financialaid.api.model.AgencyStatus;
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
import ssbtek.KallaEnum;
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
import static se.sundsvall.financialaid.api.model.AgencyStatus.RESULT_DATA;
import static se.sundsvall.financialaid.api.model.AgencyStatus.RESULT_ERROR;
import static se.sundsvall.financialaid.api.model.AgencyStatus.RESULT_NOT_ASKED;
import static se.sundsvall.financialaid.api.model.AgencyStatus.RESULT_NO_DATA;

@Component
public class SSBTEKIntegration {

	private static final Logger LOG = LoggerFactory.getLogger(SSBTEKIntegration.class);

	private static final DatatypeFactory DATATYPE_FACTORY = createDatatypeFactory();
	private static final String ORGANISATION_NR = "162120002411";
	private static final String ORGANISATION_NAME = "Sundsvalls kommun";
	private static final String FK_AKTORSID = "026-51";
	private static final String FK_VERSION = "v9";
	private static final int MAX_MONTHS_BACK = 24;
	private static final int AF_MAX_MONTHS = 12;
	private static final int CSN_MAX_MONTHS_BACK = 2;
	private static final int ARENDEIDENTITET_MAX_LENGTH = 31;
	private static final int LOGGED_MESSAGE_MAX_LENGTH = 500;

	private static DatatypeFactory createDatatypeFactory() {
		try {
			return DatatypeFactory.newInstance();
		} catch (final Exception exception) {
			throw new IllegalStateException("Failed to init DatatypeFactory", exception);
		}
	}

	private final SSBTEKClient client;
	private final Clock clock;

	public SSBTEKIntegration(final SSBTEKClient client, final Clock clock) {
		this.client = client;
		this.clock = clock;
	}

	public Map<String, Map<String, Object>> getFinancialAid(final String personalNumber, final LocalDate fromDate, final LocalDate toDate) {
		final var today = LocalDate.now(clock);
		validatePeriod(fromDate, toDate, today);
		LOG.info("Received financial aid request: personalNumber={}, fromDate={}, toDate={}",
			sanitizeForLogging(personalNumber),
			sanitizeForLogging(fromDate.toString()),
			sanitizeForLogging(toDate.toString()));
		final var start = System.nanoTime();
		final var request = buildRequest(personalNumber, fromDate, toDate, today);
		final var response = client.getBaseServiceInformation(request);
		final var responseData = response.getSvarsdata();
		logAgencyOutcomes(request.getSpecifikaFrageparametrar(), responseData, SSBTEKClient.measureMillisecondsSince(start));

		final var result = mapResponse(responseData);
		result.put(Constants.RESPONSE_STATUS, createAgencyStatuses(request, responseData));
		return result;
	}

	private static Map<String, Object> createAgencyStatuses(final SammansattBastjanstFraga request, final SammansattBastjanstSvarData responseData) {
		final var asked = request.getSpecifikaFrageparametrar();
		final var generalPeriod = request.getGenerellaFrageparametrar().getTidsperiod();
		final var statuses = new LinkedHashMap<String, Object>();
		statuses.put(Constants.AGENCY_AF, createAgencyStatus(asked.getAF().isInkludera(), asked.getAF().getTidsperiod(), responseData.getAF(), ArbetsformedlingenSvar::getData, ArbetsformedlingenSvar::getError));
		statuses.put(Constants.AGENCY_CSN, createAgencyStatus(asked.getCSN().isInkludera(), asked.getCSN().getTidsperiod(), responseData.getCSN(), CsnSvar::getData, CsnSvar::getError));
		statuses.put(Constants.AGENCY_FK, createAgencyStatus(asked.getFK().isInkludera(), generalPeriod, responseData.getFK(), ForsakringskassanSvar::getData, ForsakringskassanSvar::getError));
		statuses.put(Constants.AGENCY_SKV, createAgencyStatus(asked.getSKV().isInkludera(), generalPeriod, responseData.getSKV(), SkatteverketSvar::getData, SkatteverketSvar::getError));
		statuses.put(Constants.AGENCY_SO, createAgencyStatus(asked.getSO().isInkludera(), generalPeriod, responseData.getSO(), AkassornasSamorganisationSvar::getData, AkassornasSamorganisationSvar::getError));
		statuses.put(Constants.AGENCY_TNS, createAgencyStatus(asked.getTNS().isInkludera(), generalPeriod, responseData.getTNS(), TransportstyrelsenSvar::getData, TransportstyrelsenSvar::getError));
		statuses.put(Constants.AGENCY_MIV, createAgencyStatus(asked.getMIV().isInkludera(), generalPeriod, responseData.getMIV(), MigrationsverketSvar::getData, MigrationsverketSvar::getError));
		return statuses;
	}

	/**
	 * An agency SSBTEK left out of the response is reported as ERROR without a source or code: whether it has data is
	 * unknown.
	 */
	private static <T> AgencyStatus createAgencyStatus(final boolean asked, final Tidsperiod period, final T agencyResponse, final Function<T, Object> data, final Function<T, ssbtek.Error> error) {
		if (!asked) {
			return new AgencyStatus(RESULT_NOT_ASKED, null, null, null, null);
		}
		final var fromDate = toLocalDate(period.getFromDatum());
		final var toDate = toLocalDate(period.getTomDatum());
		if (agencyResponse == null) {
			return new AgencyStatus(RESULT_ERROR, fromDate, toDate, null, null);
		}
		final var agencyError = error.apply(agencyResponse);
		if (agencyError != null) {
			final var errorSource = Optional.ofNullable(agencyError.getKalla()).map(KallaEnum::value).orElse(null);
			return new AgencyStatus(RESULT_ERROR, fromDate, toDate, errorSource, agencyError.getFelkod());
		}
		return Optional.ofNullable(data.apply(agencyResponse))
			.map(present -> new AgencyStatus(RESULT_DATA, fromDate, toDate, null, null))
			.orElse(new AgencyStatus(RESULT_NO_DATA, fromDate, toDate, null, null));
	}

	private static void logAgencyOutcomes(final SpecifikaFrageparametrar asked, final SammansattBastjanstSvarData responseData, final long durationMs) {
		LOG.info("SSBTEK response status: af={}, csn={}, fk={}, skv={}, so={}, tns={}, miv={}, durationMs={}",
			describeAgencyOutcome(asked.getAF().isInkludera(), responseData.getAF(), ArbetsformedlingenSvar::getData, ArbetsformedlingenSvar::getError),
			describeAgencyOutcome(asked.getCSN().isInkludera(), responseData.getCSN(), CsnSvar::getData, CsnSvar::getError),
			describeAgencyOutcome(asked.getFK().isInkludera(), responseData.getFK(), ForsakringskassanSvar::getData, ForsakringskassanSvar::getError),
			describeAgencyOutcome(asked.getSKV().isInkludera(), responseData.getSKV(), SkatteverketSvar::getData, SkatteverketSvar::getError),
			describeAgencyOutcome(asked.getSO().isInkludera(), responseData.getSO(), AkassornasSamorganisationSvar::getData, AkassornasSamorganisationSvar::getError),
			describeAgencyOutcome(asked.getTNS().isInkludera(), responseData.getTNS(), TransportstyrelsenSvar::getData, TransportstyrelsenSvar::getError),
			describeAgencyOutcome(asked.getMIV().isInkludera(), responseData.getMIV(), MigrationsverketSvar::getData, MigrationsverketSvar::getError),
			durationMs);
	}

	private static <T> String describeAgencyOutcome(final boolean asked, final T agencyResponse, final Function<T, Object> data, final Function<T, ssbtek.Error> error) {
		if (!asked) {
			return "NOT_ASKED";
		}
		if (agencyResponse == null) {
			return "MISSING";
		}
		final var agencyError = error.apply(agencyResponse);
		if (agencyError != null) {
			final var felmeddelande = String.join("; ", agencyError.getFelmeddelande());
			return "ERROR(%s/%s: %s)".formatted(agencyError.getKalla(), sanitizeForLogging(agencyError.getFelkod()), prepareMessageForLogging(felmeddelande));
		}
		return Optional.ofNullable(data.apply(agencyResponse))
			.map(present -> "DATA")
			.orElse("EMPTY");
	}

	/**
	 * Unlike sanitizeForLogging, which removes every character outside ASCII, keeps the Swedish letters of an agency's
	 * message. Line breaks and other control characters, Unicode ones included, become spaces.
	 */
	private static String prepareMessageForLogging(final String text) {
		final var oneLine = text.replaceAll("[\\p{Cc}\\p{Zl}\\p{Zp}]", " ");
		return oneLine.substring(0, Math.min(oneLine.length(), LOGGED_MESSAGE_MAX_LENGTH));
	}

	private static Map<String, Map<String, Object>> mapResponse(final SammansattBastjanstSvarData responseData) {
		final var result = new LinkedHashMap<String, Map<String, Object>>();
		result.put(Constants.AGENCY_AF, mapAgencyResponse(Constants.AGENCY_AF, () -> ResponseMapper.mapAf(responseData.getAF())));
		result.put(Constants.AGENCY_CSN, mapAgencyResponse(Constants.AGENCY_CSN, () -> ResponseMapper.mapCsn(responseData.getCSN())));
		result.put(Constants.AGENCY_FK, mapAgencyResponse(Constants.AGENCY_FK, () -> ResponseMapper.mapFk(responseData.getFK())));
		result.put(Constants.AGENCY_SKV, mapAgencyResponse(Constants.AGENCY_SKV, () -> ResponseMapper.mapSkv(responseData.getSKV())));
		result.put(Constants.AGENCY_SO, mapAgencyResponse(Constants.AGENCY_SO, () -> ResponseMapper.mapSo(responseData.getSO())));
		result.put(Constants.AGENCY_TNS, mapAgencyResponse(Constants.AGENCY_TNS, () -> ResponseMapper.mapTns(responseData.getTNS())));
		result.put(Constants.AGENCY_MIV, mapAgencyResponse(Constants.AGENCY_MIV, () -> ResponseMapper.mapMiv(responseData.getMIV())));
		return result;
	}

	private static Map<String, Object> mapAgencyResponse(final String agency, final Supplier<Map<String, Object>> mapper) {
		try {
			return mapper.get();
		} catch (final IllegalStateException exception) {
			throw new IllegalStateException("Failed to map %s response: %s".formatted(agency, exception.getMessage()));
		}
	}

	private static void validatePeriod(final LocalDate fromDate, final LocalDate toDate, final LocalDate today) {
		if (fromDate.isAfter(toDate)) {
			throw Problem.valueOf(BAD_REQUEST, "fromDate must not be after toDate");
		}
		if (toDate.isAfter(today)) {
			throw Problem.valueOf(BAD_REQUEST, "toDate must not be in the future");
		}
		if (fromDate.isBefore(today.minusMonths(MAX_MONTHS_BACK).plusDays(1))) {
			throw Problem.valueOf(BAD_REQUEST, "fromDate must not be more than %d months back".formatted(MAX_MONTHS_BACK));
		}
	}

	/**
	 * Arbetsförmedlingen rejects a period longer than twelve months, so it is asked for the last twelve months of the
	 * period.
	 */
	private static Arbetsformedlingen createAfQuestion(final LocalDate fromDate, final LocalDate toDate) {
		final var afFromDate = selectLaterDate(fromDate, toDate.minusMonths(AF_MAX_MONTHS).plusDays(1));
		return new Arbetsformedlingen()
			.withInkludera(true)
			.withTidsperiod(createTidsperiod(afFromDate, toDate));
	}

	/**
	 * CSN rejects a fromDate more than two months before today, so it is asked for the part of the period after that, and
	 * not asked at all when the period ends before it.
	 */
	private static Csn createCsnQuestion(final LocalDate fromDate, final LocalDate toDate, final LocalDate today) {
		final var csnFromDate = selectLaterDate(fromDate, today.minusMonths(CSN_MAX_MONTHS_BACK));
		if (csnFromDate.isAfter(toDate)) {
			return new Csn().withInkludera(false);
		}
		return new Csn()
			.withInkludera(true)
			.withTidsperiod(createTidsperiod(csnFromDate, toDate));
	}

	private static LocalDate selectLaterDate(final LocalDate first, final LocalDate second) {
		if (first.isAfter(second)) {
			return first;
		}
		return second;
	}

	private static Tidsperiod createTidsperiod(final LocalDate fromDate, final LocalDate toDate) {
		return new Tidsperiod()
			.withFromDatum(toXmlDate(fromDate))
			.withTomDatum(toXmlDate(toDate));
	}

	/**
	 * Kept within the 31 characters of CSN's household id, which SSBTEK appears to fill from the arendeidentitet: with a
	 * full UUID, CSN answered every call with a format error.
	 */
	private static String createArendeidentitet() {
		return UUID.randomUUID().toString().replace("-", "").substring(0, ARENDEIDENTITET_MAX_LENGTH);
	}

	private static SammansattBastjanstFraga buildRequest(final String personalNumber, final LocalDate fromDate, final LocalDate toDate, final LocalDate today) {
		return new SammansattBastjanstFraga()
			.withGenerellaFrageparametrar(new GenerellaFrageparametrar()
				.withKorrelationsid(RequestId.get())
				.withFraganSkallInkluderasISvaret(false)
				.withIngivare(new Ingivare()
					.withOrganisationsnummer(ORGANISATION_NR)
					.withNamn(ORGANISATION_NAME)
					.withHandlaggare("system"))
				.withPersonidentitet(personalNumber)
				.withArendeidentitet(createArendeidentitet())
				.withTidsperiod(createTidsperiod(fromDate, toDate))
				.withSyfte("Beslut om eller kontroll av Ekonomisk försörjningsstöd")
				.withLagtext("11 kap. 11 a § socialtjänstlagen (2001:453), 5 § förordning (2008:975) om uppgiftsskyldighet i vissa fall enligt socialtjänstlagen."))
			.withSpecifikaFrageparametrar(new SpecifikaFrageparametrar()
				.withAF(createAfQuestion(fromDate, toDate))
				.withCSN(createCsnQuestion(fromDate, toDate, today))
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

	private static LocalDate toLocalDate(final XMLGregorianCalendar date) {
		return LocalDate.of(date.getYear(), date.getMonth(), date.getDay());
	}
}
