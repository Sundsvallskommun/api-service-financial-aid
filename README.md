# Financial Aid

_The service is a proxy for Försäkringskassan's SSBTEK composite service (Sammansatt Bastjänst för Ekonomiskt Bistånd). It aggregates data from seven Swedish government agencies (CSN, FK, AF, SKV, SO, TNS, MIV) into a single JSON response used as decision support in social welfare casework._

## Getting Started

### Prerequisites

- **Java 25 or higher**
- **Maven**
- **Git**

### Installation

1. **Clone the repository:**

```bash
git clone https://github.com/Sundsvallskommun/api-service-financial-aid.git
cd api-service-financial-aid
```

2. **Configure the application:**

   Before running the application, you need to set up configuration settings.
   See [Configuration](#configuration)

   **Note:** Ensure all required configurations are set; otherwise, the application may fail to start.

3. **Ensure dependent services are running:**

   *SSBTEK (Försäkringskassan)*

   - Purpose: Composite service that aggregates data from CSN, FK, AF, SKV, SO, TNS and MIV.
   - Setup Instructions: Ensure you have access to the SSBTEK endpoint and a valid mTLS keystore issued for the consuming organisation.
4. **Build and run the application:**

- Using Maven:

```bash
mvn spring-boot:run
```

## API Documentation

Access the API documentation via:

- **Swagger UI:** [http://localhost:8080/api-docs](http://localhost:8080/api-docs)

## Usage

### API Endpoints

See the [API Documentation](#api-documentation) for detailed information on available endpoints.

### Example Request

```bash
curl -X 'GET' 'http://localhost:8080/2281/financial-aid?personalNumber=199001011234&fromDate=2025-01-01&toDate=2025-06-30'
```

### The period

The service answers 400 when `toDate` is after today or `fromDate` is earlier than 24 months before today, counted so
that the longest period is exactly 24 months ending today. Today is the date in Europe/Stockholm.

Two agencies reject periods the others accept, so the service asks them about part of the period only. The response
does not say so:

|             Agency              |                                                        Answers for                                                        |
|---------------------------------|---------------------------------------------------------------------------------------------------------------------------|
| `af` (Arbetsförmedlingen)       | The last twelve months of the period, ending on `toDate`                                                                  |
| `csn`                           | The part of the period from two months before today. Not asked when the period ends before that, and then an empty object |
| `fk`, `skv`, `so`, `tns`, `miv` | The whole period                                                                                                          |

Example, asked on 2026-12-09 for `fromDate=2025-01-01&toDate=2026-11-30`: `af` answers for 2025-12-01 to 2026-11-30,
`csn` for 2026-10-09 to 2026-11-30, the others for the whole period. The rules and their sources are in
[docs/ssbtek.md](docs/ssbtek.md).

## Configuration

Configuration is crucial for the application to run successfully. Ensure all necessary settings are configured in
`application.yml`.

### Key Configuration Parameters

|                        Property                        |    Environment variable    |    Default     |                                                Meaning                                                |
|--------------------------------------------------------|----------------------------|----------------|-------------------------------------------------------------------------------------------------------|
| `integration.ssbtek.url`                               | `SSBTEK_URL`               | none, required | SSBTEK endpoint URL                                                                                   |
| `integration.ssbtek.connect-timeout`                   |                            | `5`            | Connect timeout to SSBTEK, in seconds                                                                 |
| `integration.ssbtek.read-timeout`                      |                            | `30`           | Read timeout for the SSBTEK response, in seconds                                                      |
| `integration.ssbtek.key-store-as-base64`               | `SSBTEK_KEYSTORE_BASE64`   | none, required | Base64-encoded keystore with the client certificate for mTLS                                          |
| `integration.ssbtek.key-store-password`                | `SSBTEK_KEYSTORE_PASSWORD` | none, required | Password for the keystore                                                                             |
| `integration.ssbtek.log-transport-failure-stack-trace` |                            | `true`         | Log the stack trace with an SSBTEK transport failure. Set to `false` to log only the one-line summary |

The service does not start if a required property is blank.

### Additional Notes

- **Application Profiles:**

  Use Spring profiles (`dev`, `prod`, etc.) to manage different configurations for different environments.

- **Logging Configuration:**

  Adjust logging levels if necessary.

## Contributing

Contributions are welcome! Please
see [CONTRIBUTING.md](https://github.com/Sundsvallskommun/.github/blob/main/.github/CONTRIBUTING.md) for guidelines.

## License

This project is licensed under the [MIT License](LICENSE).

## Status

[![Quality Gate Status](https://sonarcloud.io/api/project_badges/measure?project=Sundsvallskommun_api-service-financial-aid&metric=alert_status)](https://sonarcloud.io/summary/overall?id=Sundsvallskommun_api-service-financial-aid)
[![Reliability Rating](https://sonarcloud.io/api/project_badges/measure?project=Sundsvallskommun_api-service-financial-aid&metric=reliability_rating)](https://sonarcloud.io/summary/overall?id=Sundsvallskommun_api-service-financial-aid)
[![Security Rating](https://sonarcloud.io/api/project_badges/measure?project=Sundsvallskommun_api-service-financial-aid&metric=security_rating)](https://sonarcloud.io/summary/overall?id=Sundsvallskommun_api-service-financial-aid)
[![Maintainability Rating](https://sonarcloud.io/api/project_badges/measure?project=Sundsvallskommun_api-service-financial-aid&metric=sqale_rating)](https://sonarcloud.io/summary/overall?id=Sundsvallskommun_api-service-financial-aid)
[![Vulnerabilities](https://sonarcloud.io/api/project_badges/measure?project=Sundsvallskommun_api-service-financial-aid&metric=vulnerabilities)](https://sonarcloud.io/summary/overall?id=Sundsvallskommun_api-service-financial-aid)
[![Bugs](https://sonarcloud.io/api/project_badges/measure?project=Sundsvallskommun_api-service-financial-aid&metric=bugs)](https://sonarcloud.io/summary/overall?id=Sundsvallskommun_api-service-financial-aid)

## 

&copy; 2026 Sundsvalls kommun
