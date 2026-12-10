# EuroFlow GitLab CI/CD

## Overview

EuroFlow provides a modular GitLab CI/CD pipeline for automated
testing, infrastructure validation, application builds and
container registry publishing.

## Pipeline configuration

    .gitlab-ci.yml
    .gitlab/ci/backend.yml
    .gitlab/ci/frontend.yml
    .gitlab/ci/infrastructure.yml
    .gitlab/ci/containers.yml
    .gitlab/ci/security.yml

## Pipeline stages

### Validate

- Azure Terraform formatting and provider validation.
- AWS Terraform formatting and provider validation.
- Helm strict linting, rendering and packaging.
- Kubernetes Kustomize rendering and schema validation.

Terraform initialization disables backend configuration.
No cloud resources are created.

### Security

- Gitleaks source secret detection.
- npm dependency vulnerability auditing.
- OWASP Dependency-Check Java vulnerability analysis.
- Trivy infrastructure misconfiguration scanning.

### Test

- Java 21 and Maven backend verification.
- Spring Boot unit and integration tests.
- PostgreSQL and Kafka Testcontainers integration.
- Angular TypeScript type checking.
- ESLint validation.
- Frontend unit tests.
- Backend and frontend JUnit test reports.

### Build

- Angular production application build.
- Order service container image.
- Inventory service container image.
- Shipment service container image.
- Dashboard container image.

The four container builds use parallel matrix jobs.

### Scan

- Parallel Trivy scanning of all four application images.
- HIGH and CRITICAL vulnerability enforcement.
- Security report retention.

### Publish

Container images are published only after preceding stages
succeed and only for the default branch or semantic release tags.

Images use commit SHA tags for traceability.

Semantic release tags additionally receive their release version
as an image tag.

The pipeline does not publish a mutable latest tag.

## Pipeline execution rules

Merge requests and branch pushes execute validation, testing
and build jobs.

Duplicate branch pipelines are suppressed when an open merge
request already exists.

Default branch pipelines and semantic release tags additionally
execute container registry publishing.

## Dependency caching

Maven dependencies are cached under .m2/repository.

Node dependencies use an npm download cache under .npm.

Dependency caches are performance optimizations rather than
trusted release artifacts.

## Build artifacts

JUnit reports and application build artifacts are retained
for seven days.

Container image archives are retained for one day.

Helm packages and rendered infrastructure manifests are
retained for seven days.

Container image archive transfer requires sufficient GitLab
artifact size limits and runner storage.

## GitLab runner requirements

A Linux AMD64 Docker executor is required.

Backend integration tests and container jobs require
Docker-in-Docker support.

The configured Docker-in-Docker service requires a runner
capable of privileged service execution.

Use dedicated, isolated runners for these jobs.

The Docker daemon connection is unencrypted inside the
isolated CI job network. It must not be exposed publicly
or shared with untrusted workloads.

Runner network access must permit dependency downloads,
container image pulls and Testcontainers image downloads.

## GitLab Container Registry

Enable the GitLab Container Registry for the project.

Publishing uses GitLab-provided CI_REGISTRY,
CI_REGISTRY_IMAGE, CI_REGISTRY_USER and
CI_REGISTRY_PASSWORD variables.

No static registry credentials are stored in the repository.

Published image names follow this pattern:

    CI_REGISTRY_IMAGE/order-service:COMMIT_SHA
    CI_REGISTRY_IMAGE/inventory-service:COMMIT_SHA
    CI_REGISTRY_IMAGE/shipment-service:COMMIT_SHA
    CI_REGISTRY_IMAGE/dashboard:COMMIT_SHA

Protect the default branch and release tags before enabling
registry publishing.

## GitLab project setup

The GitHub repository remains the primary development repository.

To execute the pipeline:

1. Create or import the repository into a GitLab project.
2. Configure repository synchronization as appropriate.
3. Enable the GitLab Container Registry.
4. Configure an isolated compatible GitLab runner.
5. Protect the default branch and release tags.
6. Validate the configuration using GitLab CI Lint.
7. Execute a pipeline and inspect all job results.

No repository synchronization or external GitLab project is
automatically created by this commit.

## Local validation

Run from the repository root:

    ./scripts/validate-ci.ps1

This validates YAML parsing, local includes, job definitions,
stage names, build contexts, job dependencies, publishing
rules and selected credential protection requirements.

It does not replace GitLab server-side CI Lint or a real
pipeline execution.

Additional local regression checks:

    ./scripts/validate-terraform.ps1
    ./scripts/validate-helm.ps1
    ./scripts/validate-kubernetes.ps1
    ./scripts/validate-compose.ps1

## Security boundaries

No Azure or AWS credentials are required by the pipeline.

No infrastructure provisioning or application deployment
is performed.

No runtime application secrets are embedded in images
or build artifacts.

Container vulnerability scanning, dependency vulnerability
scanning, secret scanning and enforced security quality gates
are integrated into the pipeline.

See DEVSECOPS.md for scanner configuration and requirements.

## Verification status

This commit introduces pipeline configuration and local
structural validation.

Actual GitLab execution, runner compatibility, registry
publishing, artifact upload limits and CI execution duration
require verification in a configured GitLab project.
