package se.sundsvall.financialaid.integration.ssbtek;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import jakarta.xml.bind.JAXBElement;
import java.io.IOException;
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
import ssbtek.BastjanstInformationFault;
import ssbtek.ObjectFactory;
import ssbtek.SammansattBastjanstFraga;
import ssbtek.SammansattBastjanstSvar;

import static org.springframework.http.HttpStatus.BAD_GATEWAY;
import static se.sundsvall.dept44.util.LogUtils.sanitizeForLogging;
import static se.sundsvall.financialaid.integration.ssbtek.configuration.SSBTEKConfiguration.CLIENT_ID;

@Component
public class SSBTEKClient {

	static final String SANITIZED_DETAIL = "Communication failure with SSBTEK";
	private static final Logger LOG = LoggerFactory.getLogger(SSBTEKClient.class);
	private static final ObjectFactory OBJECT_FACTORY = new ObjectFactory();

	private final WebServiceTemplate template;

	public SSBTEKClient(@Qualifier("ssbtekWebServiceTemplate") final WebServiceTemplate template) {
		this.template = template;
	}

	@CircuitBreaker(name = CLIENT_ID)
	public SammansattBastjanstSvar getBaseServiceInformation(final SammansattBastjanstFraga request) {
		try {
			final var requestElement = OBJECT_FACTORY.createHamtaBastjanstInformation(request);
			final var response = template.marshalSendAndReceive(requestElement);
			return extractResponse(response);
		} catch (final SoapFaultClientException exception) {
			// The fault string and felmeddelande are left out: they are free text from SSBTEK and may quote the request
			LOG.warn("SSBTEK returned SOAP fault: faultCode={}, felkod={}", exception.getFaultCode(), sanitizeForLogging(felkod(exception)));
			throw soapProblem();
		} catch (final WebServiceIOException exception) {
			// A transport failure (TLS handshake, connection reset, timeout) is an upstream problem like a SOAP fault
			// is: report it as 502 and keep the raw message out of the response, which would otherwise expose SSBTEK
			// connection internals.
			final var cause = NestedExceptionUtils.getMostSpecificCause(exception);
			LOG.warn("SSBTEK transport failure: {}: {}", cause.getClass().getName(), sanitizeForLogging(cause.getMessage()));
			throw soapProblem();
		}
	}

	private static SammansattBastjanstSvar extractResponse(final Object response) {
		return (SammansattBastjanstSvar) unwrap(response);
	}

	private String felkod(final SoapFaultClientException exception) {
		final var detail = exception.getSoapFault().getFaultDetail();
		if (detail == null) {
			return null;
		}
		try {
			final var entries = detail.getDetailEntries();
			while (entries.hasNext()) {
				if (unwrap(template.getUnmarshaller().unmarshal(entries.next().getSource())) instanceof final BastjanstInformationFault fault) {
					return fault.getFelkod();
				}
			}
		} catch (final IOException | XmlMappingException readException) {
			LOG.warn("Failed to read SSBTEK fault detail: {}", readException.getClass().getName());
		}
		return null;
	}

	private static Object unwrap(final Object object) {
		return object instanceof final JAXBElement<?> element ? element.getValue() : object;
	}

	static ThrowableProblem soapProblem() {
		return Problem.valueOf(BAD_GATEWAY, SANITIZED_DETAIL);
	}
}
