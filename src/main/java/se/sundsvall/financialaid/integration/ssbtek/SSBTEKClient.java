package se.sundsvall.financialaid.integration.ssbtek;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import jakarta.xml.bind.JAXBElement;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import javax.xml.namespace.QName;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.oxm.XmlMappingException;
import org.springframework.stereotype.Component;
import org.springframework.ws.client.WebServiceIOException;
import org.springframework.ws.client.core.WebServiceTemplate;
import org.springframework.ws.soap.client.SoapFaultClientException;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.ThrowableProblem;
import se.sundsvall.financialaid.integration.ssbtek.configuration.SSBTEKProperties;
import ssbtek.BastjanstInformationFault;
import ssbtek.ObjectFactory;
import ssbtek.SammansattBastjanstFraga;
import ssbtek.SammansattBastjanstSvar;

import static java.util.concurrent.TimeUnit.NANOSECONDS;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;
import static se.sundsvall.dept44.util.LogUtils.sanitizeForLogging;
import static se.sundsvall.financialaid.integration.ssbtek.configuration.SSBTEKConfiguration.CLIENT_ID;

@Component
public class SSBTEKClient {

	static final String SANITIZED_DETAIL = "Communication failure with SSBTEK";
	private static final Logger LOG = LoggerFactory.getLogger(SSBTEKClient.class);
	private static final String TRANSPORT_FAILURE_MESSAGE = "SSBTEK transport failure: {}: {}, durationMs={}";
	private static final ObjectFactory OBJECT_FACTORY = new ObjectFactory();
	private static final QName SSBTEK_FAULT = new QName("http://schema.forsakringskassan.se/integration/ssbt/10", "hamtaBastjanstInformationFault");

	private final WebServiceTemplate template;
	private final boolean logTransportFailureStackTrace;

	public SSBTEKClient(@Qualifier("ssbtekWebServiceTemplate") final WebServiceTemplate template, final SSBTEKProperties properties) {
		this.template = template;
		this.logTransportFailureStackTrace = properties.logTransportFailureStackTrace();
	}

	@CircuitBreaker(name = CLIENT_ID)
	public SammansattBastjanstSvar getBaseServiceInformation(final SammansattBastjanstFraga request) {
		final var start = System.nanoTime();
		try {
			final var requestElement = OBJECT_FACTORY.createHamtaBastjanstInformation(request);
			final var response = template.marshalSendAndReceive(requestElement);
			return extractResponse(response);
		} catch (final SoapFaultClientException exception) {
			// The fault string and felmeddelande are left out: they are free text from SSBTEK and may quote the request
			LOG.warn("SSBTEK returned SOAP fault: faultCode={}, felkod={}, faultDetail={}, durationMs={}",
				exception.getFaultCode(), sanitizeForLogging(readSsbtekFelkod(exception)), sanitizeForLogging(readFaultDetailNames(exception).toString()), measureMillisecondsSince(start));
			throw createUpstreamProblem();
		} catch (final WebServiceIOException exception) {
			// A transport failure (TLS handshake, connection reset, timeout) is an upstream problem like a SOAP fault
			// is: report it as 502 and keep the raw message out of the response, which would otherwise expose SSBTEK
			// connection internals.
			final var cause = NestedExceptionUtils.getMostSpecificCause(exception);
			final var causeClass = cause.getClass().getName();
			final var causeMessage = sanitizeForLogging(cause.getMessage());
			final var durationMs = measureMillisecondsSince(start);
			if (logTransportFailureStackTrace) {
				// A reset during the TLS handshake and one after the request was sent throw the same exception; only the
				// stack trace tells them apart. It holds no request content.
				LOG.warn(TRANSPORT_FAILURE_MESSAGE, causeClass, causeMessage, durationMs, exception);
			} else {
				LOG.warn(TRANSPORT_FAILURE_MESSAGE, causeClass, causeMessage, durationMs);
			}
			throw createUpstreamProblem();
		}
	}

	static long measureMillisecondsSince(final long start) {
		return NANOSECONDS.toMillis(System.nanoTime() - start);
	}

	private static SammansattBastjanstSvar extractResponse(final Object response) {
		return (SammansattBastjanstSvar) unwrapJaxbElement(response);
	}

	private String readSsbtekFelkod(final SoapFaultClientException exception) {
		final var detail = exception.getSoapFault().getFaultDetail();
		if (detail == null) {
			return null;
		}
		try {
			final var entries = detail.getDetailEntries();
			while (entries.hasNext()) {
				final var entry = entries.next();
				if (SSBTEK_FAULT.equals(entry.getName())
					&& unwrapJaxbElement(template.getUnmarshaller().unmarshal(entry.getSource())) instanceof final BastjanstInformationFault fault) {
					return fault.getFelkod();
				}
			}
		} catch (final IOException | XmlMappingException readException) {
			LOG.warn("Failed to read SSBTEK fault detail: {}", readException.getClass().getName());
		}
		return null;
	}

	/**
	 * Names the detail elements only, so that a fault from another layer than SSBTEK (e.g. FK.Emot.ErrorResponse) can be
	 * told apart without logging its free text.
	 */
	private static List<QName> readFaultDetailNames(final SoapFaultClientException exception) {
		final var detail = exception.getSoapFault().getFaultDetail();
		final var names = new ArrayList<QName>();
		if (detail != null) {
			detail.getDetailEntries().forEachRemaining(entry -> names.add(entry.getName()));
		}
		return names;
	}

	private static Object unwrapJaxbElement(final Object object) {
		if (object instanceof final JAXBElement<?> element) {
			return element.getValue();
		}
		return object;
	}

	private static ThrowableProblem createUpstreamProblem() {
		return Problem.valueOf(BAD_GATEWAY, SANITIZED_DETAIL);
	}
}
