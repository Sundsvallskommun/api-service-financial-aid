package se.sundsvall.financialaid.integration.ssbtek;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import jakarta.xml.bind.JAXBElement;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.stereotype.Component;
import org.springframework.ws.client.WebServiceIOException;
import org.springframework.ws.client.core.WebServiceTemplate;
import org.springframework.ws.soap.client.SoapFaultClientException;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.ThrowableProblem;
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
			// The fault string is left out: it is free text from SSBTEK and may quote the request
			LOG.warn("SSBTEK returned SOAP fault: faultCode={}", exception.getFaultCode());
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
		if (response instanceof JAXBElement<?> element) {
			return (SammansattBastjanstSvar) element.getValue();
		}
		return (SammansattBastjanstSvar) response;
	}

	static ThrowableProblem soapProblem() {
		return Problem.valueOf(BAD_GATEWAY, SANITIZED_DETAIL);
	}
}
