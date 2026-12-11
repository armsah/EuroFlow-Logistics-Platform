# GitLab Release Verification

## Pipeline Stages

1. Validate
2. Security
3. Test
4. Build
5. Scan
6. Publish

## Required CI/CD Variables

| Variable | Purpose | Handling |
|---|---|---|
| NVD_API_KEY | OWASP vulnerability database | Masked secret |
| SONAR_HOST_URL | Reachable SonarQube instance | Configuration |
| SONAR_TOKEN | SonarQube authentication | Masked secret |
| E2E_BASE_URL | Reachable verification deployment | Configuration |
| K6_BASE_URL | Performance verification endpoint | Configuration |
| K6_ACCESS_TOKEN | Authorized API access | Masked secret |

Use protected variables where appropriate and ensure the intended
branch or tag is eligible to receive them.

## Runner Requirements

- Docker-in-Docker support for container builds and Testcontainers.
- Sufficient CPU, memory, storage and execution quota.
- Network access to dependency repositories and vulnerability feeds.
- Network access to the configured SonarQube and verification services.

A local loopback endpoint cannot be reached by an unrelated hosted runner.

## Verification Procedure

Push the sanitized repository to GitLab.

Configure the required variables and compatible runners.

Inspect every mandatory pipeline job.

Verify published container images correspond to the intended commit.

Retain pipeline identifiers and job artifacts as release evidence.

## Current Verification Boundary

Pipeline configuration exists and local validation has been exercised.

A successful complete remote pipeline has not yet been established
by the available evidence.

The OWASP job remains mandatory. NVD API authentication is currently
an outstanding blocker.

External system and performance tests require reachable environments
and valid authentication.

Do not interpret pipeline configuration as successful pipeline execution.
