package se.sundsvall.financialaid.integration.ssbtek;

import jakarta.xml.bind.JAXBElement;
import java.net.SocketTimeoutException;
import javax.xml.namespace.QName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.ws.client.WebServiceIOException;
import org.springframework.ws.client.core.WebServiceTemplate;
import org.springframework.ws.soap.client.SoapFaultClientException;
import se.sundsvall.dept44.problem.ThrowableProblem;
import ssbtek.SammansattBastjanstFraga;
import ssbtek.SammansattBastjanstSvar;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;

@ExtendWith({
	MockitoExtension.class, OutputCaptureExtension.class
})
class SSBTEKClientTest {

	@Mock
	private WebServiceTemplate template;

	@InjectMocks
	private SSBTEKClient client;

	@Test
	void getBaseServiceInformation_withJaxbElementResponse_returnsUnwrappedValue() {
		final var expected = new SammansattBastjanstSvar();
		final var wrapped = new JAXBElement<>(new QName("ns", "hamtaBastjanstInformationResponse"), SammansattBastjanstSvar.class, expected);
		when(template.marshalSendAndReceive(any(Object.class))).thenReturn(wrapped);

		final var result = client.getBaseServiceInformation(new SammansattBastjanstFraga());

		assertThat(result).isSameAs(expected);
	}

	@Test
	void getBaseServiceInformation_withRawResponse_returnsAsIs() {
		final var expected = new SammansattBastjanstSvar();
		when(template.marshalSendAndReceive(any(Object.class))).thenReturn(expected);

		final var result = client.getBaseServiceInformation(new SammansattBastjanstFraga());

		assertThat(result).isSameAs(expected);
	}

	@Test
	void getBaseServiceInformation_onSoapFault_throwsSanitizedBadGatewayProblem(final CapturedOutput output) {
		final var fault = mock(SoapFaultClientException.class);
		when(fault.getFaultCode()).thenReturn(new QName("http://schemas.xmlsoap.org/soap/envelope/", "Server"));
		when(template.marshalSendAndReceive(any(Object.class))).thenThrow(fault);

		assertThatThrownBy(() -> client.getBaseServiceInformation(new SammansattBastjanstFraga()))
			.isInstanceOf(ThrowableProblem.class)
			.hasMessageContaining(SSBTEKClient.SANITIZED_DETAIL)
			.satisfies(thrown -> assertThat(((ThrowableProblem) thrown).getStatus().value()).isEqualTo(BAD_GATEWAY.value()));
		assertThat(output.getOut()).contains("SSBTEK returned SOAP fault: faultCode={http://schemas.xmlsoap.org/soap/envelope/}Server");
	}

	@Test
	void getBaseServiceInformation_onTransportFailure_throwsSanitizedBadGatewayProblem(final CapturedOutput output) {
		when(template.marshalSendAndReceive(any(Object.class)))
			.thenThrow(new WebServiceIOException("I/O error: Read timed out", new SocketTimeoutException("Read timed out")));

		assertThatThrownBy(() -> client.getBaseServiceInformation(new SammansattBastjanstFraga()))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", BAD_GATEWAY)
			.hasMessageContaining(SSBTEKClient.SANITIZED_DETAIL)
			.hasMessageNotContaining("Read timed out");
		assertThat(output.getOut()).contains("SSBTEK transport failure: java.net.SocketTimeoutException: Read timed out");
	}
}
