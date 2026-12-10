# EuroFlow Kubernetes Deployment

## Overview

EuroFlow provides cloud-portable Kubernetes application manifests
using stable Kubernetes APIs and Kustomize.

The application layer contains four Deployments:

- Order Service
- Inventory Service
- Shipment Service
- Angular Dashboard

Each Deployment is exposed through an internal ClusterIP Service.

## Directory structure

    infra/kubernetes/
      base/
      overlays/
        scalable/

The base uses one replica per application.

The scalable overlay uses two initial replicas per application,
CPU-based autoscaling between two and four replicas, and Pod
Disruption Budgets allowing one voluntary disruption.

## Prerequisites

- Kubernetes cluster and kubectl.
- Accessible container images.
- PostgreSQL with the three application databases.
- Kafka with the required application and dead-letter topics.
- Microsoft Entra ID application registrations.
- Metrics Server for the scalable overlay.

The PostgreSQL and Kafka endpoints in the base ConfigMap are
placeholders for reachable infrastructure services.

The existing Docker Compose infrastructure is not automatically
accessible from Kubernetes.

Configure external endpoints, credentials and registry image
references for the selected environment before deployment.

## Validation

    ./scripts/validate-kubernetes.ps1

Validation renders both Kustomize configurations, checks resource
counts and selected security controls, and validates resource
schemas against Kubernetes 1.34 using Kubeconform.

This validation does not require a running Kubernetes cluster.
Schema retrieval requires internet access unless cached.

## Deployment

Select and verify the intended Kubernetes context:

    kubectl config get-contexts

Initialize runtime configuration:

    ./scripts/initialize-kubernetes-config.ps1 -Context YOUR_CONTEXT

Deploy the base:

    kubectl --context YOUR_CONTEXT apply -k infra/kubernetes/base

Alternatively, deploy the scalable overlay:

    kubectl --context YOUR_CONTEXT apply -k infra/kubernetes/overlays/scalable

Inspect deployment:

    kubectl --context YOUR_CONTEXT -n euroflow get deployments,pods,services
    kubectl --context YOUR_CONTEXT -n euroflow get hpa,pdb

Wait for rollout:

    kubectl --context YOUR_CONTEXT -n euroflow rollout status deployment/order-service
    kubectl --context YOUR_CONTEXT -n euroflow rollout status deployment/inventory-service
    kubectl --context YOUR_CONTEXT -n euroflow rollout status deployment/shipment-service
    kubectl --context YOUR_CONTEXT -n euroflow rollout status deployment/dashboard

Local dashboard access:

    kubectl --context YOUR_CONTEXT -n euroflow port-forward service/dashboard 4200:8080

The Entra SPA redirect URI must match the browser origin.

## Resource management

| Component | CPU request | CPU limit | Memory request | Memory limit |
|---|---:|---:|---:|---:|
| Each backend | 250m | 1000m | 384Mi | 1024Mi |
| Dashboard | 100m | 500m | 64Mi | 128Mi |

The base application requests 850m CPU and 1216Mi memory.

The base application limits total 3500m CPU and 3200Mi memory.

Resource requests and limits are initial engineering defaults
and require workload-specific performance testing.

Namespace ResourceQuota and LimitRange constrain resource usage.

## Health management

Backend startup, readiness and liveness probes use Spring Boot
Actuator health groups.

The dashboard uses its NGINX health endpoint.

Readiness does not independently establish complete PostgreSQL,
Kafka or business workflow availability.

Rolling updates preserve available replicas when sufficient
cluster capacity and healthy replacement pods exist.

## Security

- Restricted Pod Security admission.
- Non-root application containers.
- RuntimeDefault seccomp profile.
- Read-only root filesystems.
- All Linux capabilities dropped.
- Privilege escalation disabled.
- Service account token mounting disabled.
- Internal ClusterIP Services.
- Bounded writable temporary storage.
- No committed credential-containing Secret manifests.

Runtime Secrets are initialized from the ignored local .env file.

Kubernetes Secrets require appropriate RBAC and encryption at rest.
Base64 encoding is not encryption.

Production environments should use managed secret stores and
workload identity where supported.

## Service discovery

The Kubernetes dashboard configuration uses Kubernetes Service
names instead of Docker's embedded DNS resolver.

NGINX resolves upstream ClusterIP addresses at startup.
Recreating a Service with a different ClusterIP may require
restarting dashboard pods.

## Scope and limitations

This commit provides the application deployment foundation.

PostgreSQL, Kafka, Prometheus, Tempo, Loki and Grafana are not
deployed by these application manifests.

Cloud registry configuration, managed infrastructure, ingress,
TLS, network policies, production secret management and Helm
packaging are subsequent deployment work.

Horizontal scaling is configured but requires live validation
of Kafka consumer behavior, database connection capacity,
outbox processing and workload performance.

Offline schema validation does not establish successful
deployment to AKS, EKS or any other live Kubernetes cluster.
