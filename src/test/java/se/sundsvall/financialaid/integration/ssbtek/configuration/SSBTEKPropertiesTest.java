package se.sundsvall.financialaid.integration.ssbtek.configuration;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

class SSBTEKPropertiesTest {

	private static final String URL = "http://localhost/ssbtek";

	private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

	@Test
	void record_exposesAllFields() {
		final var properties = new SSBTEKProperties(URL, 5, 30, "base64data", "secret", true);

		assertThat(properties.url()).isEqualTo(URL);
		assertThat(properties.connectTimeout()).isEqualTo(5);
		assertThat(properties.readTimeout()).isEqualTo(30);
		assertThat(properties.keyStoreAsBase64()).isEqualTo("base64data");
		assertThat(properties.keyStorePassword()).isEqualTo("secret");
		assertThat(properties.logTransportFailureStackTrace()).isTrue();
	}

	@Test
	void bind_withoutLogTransportFailureStackTrace_defaultsToTrue() {
		final var source = new MapConfigurationPropertySource(Map.of("integration.ssbtek.url", URL));

		final var properties = new Binder(source).bind("integration.ssbtek", SSBTEKProperties.class).get();

		assertThat(properties.logTransportFailureStackTrace()).isTrue();
	}

	@Test
	void bind_withLogTransportFailureStackTraceFalse_turnsItOff() {
		final var source = new MapConfigurationPropertySource(Map.of(
			"integration.ssbtek.url", URL,
			"integration.ssbtek.log-transport-failure-stack-trace", "false"));

		final var properties = new Binder(source).bind("integration.ssbtek", SSBTEKProperties.class).get();

		assertThat(properties.logTransportFailureStackTrace()).isFalse();
	}

	@Test
	void validate_withNullFields_reportsConstraintViolations() {
		final var properties = new SSBTEKProperties(null, 5, 30, null, null, true);

		final var violations = validator.validate(properties);

		assertThat(violations)
			.extracting(violation -> violation.getPropertyPath().toString())
			.containsExactlyInAnyOrder("url", "keyStoreAsBase64", "keyStorePassword");
	}

	@Test
	void validate_withBlankFields_reportsConstraintViolations() {
		final var properties = new SSBTEKProperties("  ", 5, 30, "  ", "", true);

		final var violations = validator.validate(properties);

		assertThat(violations)
			.extracting(violation -> violation.getPropertyPath().toString())
			.containsExactlyInAnyOrder("url", "keyStoreAsBase64", "keyStorePassword");
	}

	@Test
	void validate_withPopulatedFields_reportsNoViolations() {
		final var properties = new SSBTEKProperties(URL, 5, 30, "base64data", "secret", true);

		final var violations = validator.validate(properties);

		assertThat(violations).isEmpty();
	}

	@Test
	void record_equalsAndHashCode_followValueSemantics() {
		final var original = new SSBTEKProperties(URL, 5, 30, "keystore", "password", true);
		final var identical = new SSBTEKProperties(URL, 5, 30, "keystore", "password", true);
		final var different = new SSBTEKProperties(URL, 5, 30, "otherKeystore", "password", true);

		assertThat(original).isEqualTo(identical).hasSameHashCodeAs(identical);
		assertThat(original).isNotEqualTo(different);
	}
}
