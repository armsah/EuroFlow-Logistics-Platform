# EuroFlow Helm Deployment

## Overview

EuroFlow provides a reusable Helm v2 application chart compatible
with Kubernetes 1.30 and later.

Chart location:

    infra/helm/euroflow

Chart version: 0.1.0
Application version: 0.1.0

## Environment configuration

| Values file | Environment | Autoscaling |
|---|---|---|
| values-local.yaml | Local Kubernetes | Disabled |
| values-azure.yaml | Azure AKS | Enabled |
| values-aws.yaml | AWS EKS | Enabled |

Cloud values contain placeholder registry and infrastructure
endpoints. Replace them using environment-specific overrides.

The chart does not provision AKS, EKS, PostgreSQL, Kafka,
container registries or observability infrastructure.

## Validation

    ./scripts/validate-helm.ps1

The validation script performs:

- Strict Helm linting for three environments.
- Helm template rendering.
- Kubernetes 1.34 schema validation.
- Resource count verification.
- Selected container security control checks.
- Five negative configuration tests.
- Chart packaging and packaged chart linting.

Kubeconform retrieves schemas from the internet unless cached.

## Runtime prerequisites

- Kubernetes cluster and Helm.
- Reachable container registry and application images.
- PostgreSQL with three EuroFlow databases.
- Kafka with application and dead-letter topics.
- Entra ID application registrations.
- Metrics Server for autoscaling.

Managed Kafka may require TLS, SASL or provider-specific
authentication configuration. The supplied cloud values do not
establish those connections automatically.

PostgreSQL TLS is requested in cloud values. Production database
connections require certificate and hostname verification using
the appropriate provider trust configuration.

## Runtime configuration

Select the intended Kubernetes context:

    kubectl config get-contexts

Initialize the namespace and existing runtime configuration:

    ./scripts/initialize-kubernetes-config.ps1 -Context YOUR_CONTEXT

The chart references an existing backend Secret and dashboard
ConfigMap. It does not generate credential-containing manifests.

The initialization script also applies restricted Pod Security
labels to the euroflow namespace.

## Local installation

    helm upgrade --install euroflow infra/helm/euroflow --kube-context YOUR_CONTEXT --namespace euroflow -f infra/helm/euroflow/values-local.yaml --wait --timeout 10m

## Azure installation

After provisioning infrastructure, publishing images and
configuring environment-specific overrides:

    helm upgrade --install euroflow infra/helm/euroflow --kube-context YOUR_AKS_CONTEXT --namespace euroflow -f infra/helm/euroflow/values-azure.yaml -f YOUR_AZURE_OVERRIDES.yaml --wait --timeout 10m

## AWS installation

After provisioning infrastructure, publishing images and
configuring environment-specific overrides:

    helm upgrade --install euroflow infra/helm/euroflow --kube-context YOUR_EKS_CONTEXT --namespace euroflow -f infra/helm/euroflow/values-aws.yaml -f YOUR_AWS_OVERRIDES.yaml --wait --timeout 10m

Do not deploy the placeholder cloud values unchanged.

## Smoke testing

    helm test euroflow --kube-context YOUR_CONTEXT --namespace euroflow --logs

The Helm test checks three backend readiness endpoints,
dashboard health and unauthenticated API rejection.

The test requires a running Kubernetes deployment.

## Upgrade and rollback

    helm history euroflow --kube-context YOUR_CONTEXT --namespace euroflow

    helm rollback euroflow REVISION --kube-context YOUR_CONTEXT --namespace euroflow --wait

Application rollback does not automatically reverse database
migrations or external configuration changes.

## Packaging

    helm package infra/helm/euroflow --destination YOUR_ARTIFACT_DIRECTORY

Generated chart archives are build artifacts and are not required
in the source repository.

## Security and resource management

The chart preserves the Kubernetes security controls introduced
in the application deployment foundation:

- Non-root containers.
- RuntimeDefault seccomp.
- Read-only root filesystems.
- Dropped Linux capabilities.
- Disabled privilege escalation.
- Disabled service account token mounting.
- CPU and memory requests and limits.
- Namespace resource quotas and container limit ranges.
- Internal ClusterIP Services.
- External Secret references.

Configuration checksums trigger Deployment rollouts when
Helm-managed ConfigMap contents change.

Changes to externally managed Secrets and ConfigMaps require
an explicit application rollout when environment variables
must be refreshed.

## Deployment ownership

The chart uses fixed application Service and Deployment names
to preserve internal service discovery.

Only one EuroFlow release is supported per namespace.

The Kustomize manifests and Helm chart are alternative deployment
mechanisms. Do not apply both to the same application resources.

Existing Kustomize deployments require a deliberate migration
before Helm can manage those resources.

## Limitations

Offline validation establishes chart rendering and Kubernetes
schema compatibility, not successful live deployment.

The Azure and AWS values are environment configuration examples.
They do not establish live AKS or EKS deployment.

Resource sizing and horizontal scaling require live workload
validation.

Observability integration, managed infrastructure, ingress,
TLS termination and production secret management remain
separate deployment concerns.
