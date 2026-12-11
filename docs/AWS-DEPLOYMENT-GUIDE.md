# AWS Deployment Guide

## Verification Status

AWS deployment is designed but has not been executed against a live
AWS account. Azure AKS is the cloud environment used for live platform
verification.

## Architecture

- Amazon VPC spanning two availability zones.
- Private application and database subnets.
- Amazon EKS with managed worker nodes.
- Amazon ECR with immutable application image tags.
- Amazon RDS PostgreSQL 17 with encrypted storage and required TLS.
- AWS Secrets Manager for the RDS master credential.
- Helm application deployment.
- Apache Kafka verification broker or an externally managed Kafka service.

## Prerequisites

- AWS account and configured AWS CLI authentication.
- Terraform, Docker, kubectl and Helm.
- IAM permissions for the infrastructure being provisioned.
- Microsoft Entra application registrations.
- Access to the private EKS Kubernetes API endpoint.
- EBS CSI driver and associated IAM permissions for persistent volumes.

Do not expose the EKS endpoint publicly without an explicitly reviewed
network-access design.

## 1. Validate Infrastructure

    terraform -chdir=infra/terraform/aws fmt -check -recursive
    terraform -chdir=infra/terraform/aws init -backend=false -lockfile=readonly
    terraform -chdir=infra/terraform/aws validate

These commands do not provision resources.

## 2. Configure Deployment

Create a private terraform.tfvars file from the existing example.

Review region, environment, instance sizes and network configuration.

Keep Terraform state, plans and private variable files outside version
control.

## 3. Plan Infrastructure

    .\scripts\deploy-aws.ps1 -VariablesFile infra/terraform/aws/terraform.tfvars

Review every planned resource and the estimated cost before proceeding.

## 4. Provision Infrastructure

    .\scripts\deploy-aws.ps1 -VariablesFile infra/terraform/aws/terraform.tfvars -Apply

The script requires explicit deployment confirmation.

## 5. Configure Kubernetes Access

Obtain the generated Kubernetes credentials command:

    terraform -chdir=infra/terraform/aws output -raw kubernetes_credentials_command

Execute it from a network that can reach the private EKS endpoint.

Verify the intended AWS account, region and Kubernetes context.

    kubectl get nodes

## 6. Publish Application Images

Use a unique immutable image tag.

    .\scripts\publish-aws-images.ps1 -Region eu-central-1 -ImageTag verification-001

Scan the published application images before deploying them.

## 7. Initialize PostgreSQL

Retrieve the RDS master secret through authorized AWS Secrets Manager
access without printing it or storing it in Git.

The Terraform configuration creates euroflow_orders.

Create the following additional databases using an authorized PostgreSQL
client running within the permitted network:

    CREATE DATABASE euroflow_inventory;
    CREATE DATABASE euroflow_shipments;

Use TLS for database connections.

For production, provision separate least-privilege application database
roles rather than using the master credential.

## 8. Configure Kafka

Install the EBS CSI driver with appropriate IAM permissions.

For a disposable verification environment, use the provided single-broker
Kafka configuration.

    kubectl create namespace euroflow
    kubectl apply -k infra/kubernetes/verification/aws
    kubectl -n euroflow rollout status statefulset/kafka --timeout=300s

Initialize all application topics, including dead-letter topics, using
the same topic definitions as the local deployment.

The verification broker uses internal plaintext communication and is
not a production HA or managed MSK deployment.

For production, use an appropriately secured and supported Kafka service.

## 9. Initialize Application Configuration

Configure the private local environment with the correct RDS
credentials and Microsoft Entra identifiers.

Run scripts/initialize-kubernetes-config.ps1 with the intended context.

Do not commit Kubernetes Secrets or generated credential files.

## 10. Deploy Application

Generate deployment-specific Helm values using the Terraform outputs.

Set the following values:

- global.environment: aws
- global.imageRegistry: Terraform container_registry output
- global.imageRepository: configured project_name
- global.imageTag: published immutable image tag
- backend.config.POSTGRES_HOST: Terraform postgres_host output
- backend.config.POSTGRES_PORT: "5432"
- backend.config.KAFKA_BOOTSTRAP_SERVERS: actual Kafka endpoint

For a single-replica verification deployment, disable autoscaling and
pod disruption budgets explicitly.

    helm upgrade --install euroflow infra/helm/euroflow --namespace euroflow -f infra/helm/euroflow/values-aws.yaml -f deployment-values.yaml --wait --timeout 10m

## 11. Verify Deployment

    kubectl -n euroflow get pods
    kubectl -n euroflow get pvc
    helm test euroflow --namespace euroflow --timeout 5m
    kubectl -n euroflow port-forward service/dashboard 4200:8080

Execute public and authenticated Playwright verification.

Record actual deployment evidence before claiming AWS runtime support.

## 12. Destroy Verification Infrastructure

First remove Kubernetes workloads and disposable persistent volumes.

Review ECR image retention, database deletion protection, snapshots
and any externally created AWS resources.

Generate a destruction plan:

    .\scripts\destroy-aws.ps1 -VariablesFile infra/terraform/aws/terraform.tfvars

For an explicitly disposable database:

    .\scripts\destroy-aws.ps1 -VariablesFile infra/terraform/aws/terraform.tfvars -Destroy -DisposableDatabase

This can permanently delete database data.

Nonempty ECR repositories may require separate authorized cleanup.
Retained snapshots, logs and other unmanaged resources may continue
to incur charges.

Verify AWS billing and resource inventories after destruction.

## Limitations

This guide and automation require live AWS verification.

The provisioning script does not automatically configure private
network access, install EBS CSI, create database roles, initialize
Kafka topics or deploy Helm workloads.

The infrastructure is a verification baseline, not a certified
production landing zone.
