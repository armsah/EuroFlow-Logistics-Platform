# EuroFlow DevSecOps Security Scanning

## Overview

EuroFlow integrates automated security scanning into its
GitLab CI/CD pipeline.

Pipeline stages:

    validate
    security
    test
    build
    scan
    publish

Security jobs must succeed before container publishing.

## Security tools

| Tool | Purpose | Enforcement |
| --- | --- | --- |
| Gitleaks | Source secret detection | Any finding fails |
| npm audit | Frontend dependency vulnerabilities | High or critical |
| OWASP Dependency-Check | Java dependency vulnerabilities | CVSS >= 7.0 |
| Trivy configuration | Infrastructure misconfigurations | High or critical |
| Trivy image | OS and application vulnerabilities | High or critical |

Unfixed high and critical vulnerabilities are not automatically
excluded from container scanning.

## Security policy files

    .trivy.yaml
    .trivyignore
    .gitleaks.toml
    security/dependency-check.properties
    security/dependency-check-suppressions.xml

The OWASP properties file documents the intended policy.
The Maven command-line arguments enforce the active scan policy.

No vulnerability exceptions or OWASP suppressions are
approved in the initial configuration.

## Local validation

Validate the security policy configuration:

    ./scripts/validate-security-policy.ps1

Execute source secret detection and npm dependency auditing:

    ./scripts/validate-security.ps1

Execute infrastructure and container image scanning:

    ./scripts/validate-security.ps1 -Full

Execute all security scans, including Java dependency analysis:

    ./scripts/validate-security.ps1 -Full -DependencyCheck

The full scan requires all four local EuroFlow container
images tagged 0.1.0.

Scanner images, vulnerability databases and dependency
metadata require network access.

## OWASP Dependency-Check

Obtain an NVD API key and configure it as the NVD_API_KEY
environment variable for local scanning.

For GitLab, configure NVD_API_KEY as a masked CI/CD variable.

Do not store the API key in source control, Maven configuration
files, shell scripts or security reports.

The initial vulnerability database download may take
considerable time.

Missing API credentials or scanner failures must not be
treated as successful vulnerability scans.

## Reports

Generated reports are stored under:

    security-reports/gitleaks/
    security-reports/npm/
    security-reports/trivy/
    security-reports/images/
    security-reports/dependency-check/

GitLab retains scanner reports for seven days.

Reports and scanner databases are excluded from Git.

Reports can contain sensitive infrastructure details.
Restrict report access appropriately.

## Secret detection scope

Local Gitleaks validation scans the tracked source snapshot,
including staged files.

Ignored runtime configuration such as .env is not copied
into the scanner input directory.

The GitLab job scans the checked-out source directory.

Neither job performs a complete historical Git audit.

Historical secret exposure requires separate incident
response, credential rotation and repository history review.

## Vulnerability management

Investigate all high and critical findings.

Prefer dependency upgrades, patched base images and secure
infrastructure configuration.

Do not automatically suppress findings to obtain a passing
pipeline.

Any approved exception must document:

- Vulnerability or misconfiguration identifier.
- Affected component.
- Technical justification.
- Compensating controls.
- Responsible owner.
- Expiration date.

## CI enforcement

The pipeline does not mark security jobs as allowed failures.

Container images are scanned after their build and before
registry publishing.

The four application image scans use parallel matrix jobs.

No application deployment or cloud provisioning is performed.

## Verification status

Policy validation verifies configuration and intended
enforcement thresholds.

Actual vulnerability status depends on executed scans and
the vulnerability database available at execution time.

Local source scanning is not equivalent to historical
secret detection.

A successful policy validation does not establish that
all application dependencies and images are vulnerability-free.

GitLab runner execution and registry publishing require
verification in a configured GitLab project.

## Security remediation record

The December 10, 2026 security validation identified and
remediated application container and infrastructure findings.

Remediation includes:

- LZ4 Java upgraded to 1.11.4.
- Snappy Java upgraded to 1.1.10.9.
- OpenTelemetry Java agent upgraded to 2.26.1.
- Ubuntu and Alpine runtime packages upgraded.
- Dashboard migrated to NGINX mainline 1.31.7.
- Non-root container execution preserved.
- AWS EKS public API endpoint disabled.
- AWS EKS customer-managed KMS encryption enabled.
- Trivy upgraded to 0.77.0.
- Helm scanner Kubernetes compatibility configured.

All four application images passed HIGH and CRITICAL
vulnerability scanning after remediation.

Backend images were verified using Trivy 0.69.3.
The dashboard was verified using Trivy 0.77.0.

No vulnerability suppressions were introduced.

### Validation limitations

OWASP Dependency-Check execution remains pending unless
an NVD API key is configured and the scan completes.

GitLab pipeline execution requires a configured GitLab
project, runner, registry and protected CI variables.

Gitleaks snapshot validation does not establish that
historical Git commits are free of exposed credentials.

AWS infrastructure has not been provisioned.
