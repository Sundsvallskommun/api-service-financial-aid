package se.sundsvall.financialaid.integration.ssbtek;

import jakarta.xml.bind.JAXBElement;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.util.Locale;
import javax.xml.namespace.QName;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.oxm.Unmarshaller;
import org.springframework.oxm.UnmarshallingFailureException;
import org.springframework.oxm.jaxb.Jaxb2Marshaller;
import org.springframework.ws.client.WebServiceIOException;
import org.springframework.ws.client.WebServiceTransportException;
import org.springframework.ws.client.core.WebServiceTemplate;
import org.springframework.ws.soap.SoapMessage;
import org.springframework.ws.soap.client.SoapFaultClientException;
import org.springframework.ws.soap.saaj.SaajSoapMessageFactory;
import se.sundsvall.dept44.problem.ThrowableProblem;
import se.sundsvall.financialaid.integration.ssbtek.configuration.SSBTEKProperties;
import ssbtek.BastjanstInformationFault;
import ssbtek.ObjectFactory;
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

	private static final String SSBTEK_NAMESPACE = "http://schema.forsakringskassan.se/integration/ssbt/10";
	private static final Jaxb2Marshaller MARSHALLER = createMarshaller();

	@Mock
	private WebServiceTemplate template;

	private SSBTEKClient client;

	@BeforeEach
	void createClient() {
		client = new SSBTEKClient(template, createProperties(true));
	}

	private static SSBTEKProperties createProperties(final boolean logTransportFailureStackTrace) {
		return new SSBTEKProperties("http://localhost/ssbtek", 5, 30, "keystore", "password", logTransportFailureStackTrace);
	}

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
	void getBaseServiceInformation_onSoapFault_throwsSanitizedBadGatewayProblemAndLogsFelkod(final CapturedOutput output) throws Exception {
		final var faultMessage = faultMessage();
		final var detail = faultMessage.getSoapBody().getFault().addFaultDetail();
		MARSHALLER.marshal(new ObjectFactory().createHamtaBastjanstInformationFault(new BastjanstInformationFault()
			.withFelkod("SSBT-TIMEOUT")
			.withFelmeddelande("Timeout for 199001011234")), detail.getResult());
		when(template.getUnmarshaller()).thenReturn(MARSHALLER);
		when(template.marshalSendAndReceive(any(Object.class))).thenThrow(new SoapFaultClientException(faultMessage));

		assertThatThrownBy(() -> client.getBaseServiceInformation(new SammansattBastjanstFraga()))
			.isInstanceOf(ThrowableProblem.class)
			.hasMessageContaining(SSBTEKClient.SANITIZED_DETAIL)
			.satisfies(thrown -> assertThat(((ThrowableProblem) thrown).getStatus().value()).isEqualTo(BAD_GATEWAY.value()));
		assertThat(output.getOut())
			.contains("SSBTEK returned SOAP fault: faultCode={http://schemas.xmlsoap.org/soap/envelope/}Server, felkod=SSBT-TIMEOUT, faultDetail=[{http://schema.forsakringskassan.se/integration/ssbt/10}hamtaBastjanstInformationFault], durationMs=")
			.doesNotContain("199001011234")
			.doesNotContain("Fault string");
	}

	@Test
	void getBaseServiceInformation_onSoapFaultWithoutDetail_logsFaultCodeOnly(final CapturedOutput output) throws Exception {
		when(template.marshalSendAndReceive(any(Object.class))).thenThrow(new SoapFaultClientException(faultMessage()));

		assertThatThrownBy(() -> client.getBaseServiceInformation(new SammansattBastjanstFraga()))
			.isInstanceOf(ThrowableProblem.class);
		assertThat(output.getOut()).contains("SSBTEK returned SOAP fault: faultCode={http://schemas.xmlsoap.org/soap/envelope/}Server, felkod=null, faultDetail=[], durationMs=");
	}

	@Test
	void getBaseServiceInformation_onSoapFaultWithUnreadableDetail_logsFaultCodeOnly(final CapturedOutput output) throws Exception {
		final var faultMessage = faultMessage();
		faultMessage.getSoapBody().getFault().addFaultDetail().addFaultDetailElement(new QName(SSBTEK_NAMESPACE, "hamtaBastjanstInformationFault"));
		final var unmarshaller = mock(Unmarshaller.class);
		when(unmarshaller.unmarshal(any())).thenThrow(new UnmarshallingFailureException("unknown element"));
		when(template.getUnmarshaller()).thenReturn(unmarshaller);
		when(template.marshalSendAndReceive(any(Object.class))).thenThrow(new SoapFaultClientException(faultMessage));

		assertThatThrownBy(() -> client.getBaseServiceInformation(new SammansattBastjanstFraga()))
			.isInstanceOf(ThrowableProblem.class);
		assertThat(output.getOut())
			.contains("Failed to read SSBTEK fault detail: org.springframework.oxm.UnmarshallingFailureException")
			.contains("SSBTEK returned SOAP fault: faultCode={http://schemas.xmlsoap.org/soap/envelope/}Server, felkod=null, faultDetail=[{" + SSBTEK_NAMESPACE + "}hamtaBastjanstInformationFault], durationMs=");
	}

	@Test
	void getBaseServiceInformation_onFaultFromOtherLayer_logsDetailNameWithoutText(final CapturedOutput output) throws Exception {
		final var faultMessage = faultMessage();
		faultMessage.getSoapBody().getFault().addFaultDetail()
			.addFaultDetailElement(new QName("http://schema.forsakringskassan.se/emottagning", "FK.Emot.ErrorResponse"))
			.addText("Internt tekniskt fel");
		when(template.marshalSendAndReceive(any(Object.class))).thenThrow(new SoapFaultClientException(faultMessage));

		assertThatThrownBy(() -> client.getBaseServiceInformation(new SammansattBastjanstFraga()))
			.isInstanceOf(ThrowableProblem.class);
		assertThat(output.getOut())
			.containsPattern("felkod=null, faultDetail=\\[\\{http://schema.forsakringskassan.se/emottagning}FK.Emot.ErrorResponse], durationMs=\\d+")
			.doesNotContain("Internt tekniskt fel")
			.doesNotContain("Failed to read SSBTEK fault detail");
	}

	@Test
	void getBaseServiceInformation_onHttpErrorStatus_throwsSanitizedBadGatewayProblem(final CapturedOutput output) {
		when(template.marshalSendAndReceive(any(Object.class))).thenThrow(new WebServiceTransportException("Service Unavailable [503]"));

		assertThatThrownBy(() -> client.getBaseServiceInformation(new SammansattBastjanstFraga()))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", BAD_GATEWAY);
		assertThat(output.getOut()).contains("SSBTEK transport failure: org.springframework.ws.client.WebServiceTransportException: Service Unavailable [503], durationMs=");
	}

	private static SoapMessage faultMessage() throws Exception {
		final var messageFactory = new SaajSoapMessageFactory();
		messageFactory.afterPropertiesSet();
		final var message = messageFactory.createWebServiceMessage();
		message.getSoapBody().addServerOrReceiverFault("Fault string", Locale.ENGLISH);
		return message;
	}

	private static Jaxb2Marshaller createMarshaller() {
		final var marshaller = new Jaxb2Marshaller();
		marshaller.setPackagesToScan("ssbtek");
		try {
			marshaller.afterPropertiesSet();
		} catch (final Exception exception) {
			throw new IllegalStateException(exception);
		}
		return marshaller;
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
		assertThat(output.getOut()).contains("SSBTEK transport failure: java.net.SocketTimeoutException: Read timed out, durationMs=");
	}

	@Test
	void getBaseServiceInformation_onTransportFailure_logsStackTrace(final CapturedOutput output) {
		when(template.marshalSendAndReceive(any(Object.class)))
			.thenThrow(new WebServiceIOException("I/O error: Connection reset", new SocketException("Connection reset")));

		assertThatThrownBy(() -> client.getBaseServiceInformation(new SammansattBastjanstFraga()))
			.isInstanceOf(ThrowableProblem.class);
		assertThat(output.getOut())
			.containsPattern("SSBTEK transport failure: java.net.SocketException: Connection reset, durationMs=\\d+\\R"
				+ "org.springframework.ws.client.WebServiceIOException: I/O error: Connection reset")
			.contains("Caused by: java.net.SocketException: Connection reset")
			.contains("at se.sundsvall.financialaid.integration.ssbtek.SSBTEKClientTest");
	}

	@Test
	void getBaseServiceInformation_onTransportFailureWithStackTraceOff_logsSummaryOnly(final CapturedOutput output) {
		final var clientWithoutStackTrace = new SSBTEKClient(template, createProperties(false));
		when(template.marshalSendAndReceive(any(Object.class)))
			.thenThrow(new WebServiceIOException("I/O error: Connection reset", new SocketException("Connection reset")));

		assertThatThrownBy(() -> clientWithoutStackTrace.getBaseServiceInformation(new SammansattBastjanstFraga()))
			.isInstanceOf(ThrowableProblem.class);
		assertThat(output.getOut())
			.contains("SSBTEK transport failure: java.net.SocketException: Connection reset, durationMs=")
			.doesNotContain("Caused by:")
			.doesNotContain("at se.sundsvall.financialaid.integration.ssbtek.SSBTEKClientTest");
	}
}
