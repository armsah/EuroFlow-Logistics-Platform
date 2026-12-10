# EuroFlow Multi-Cloud Infrastructure

## Overview

EuroFlow provides independent Terraform root configurations
for Azure and AWS.

    infra/terraform/
      azure/
      aws/

Both configurations support the Helm application packaging
introduced in Commit 056.

## Azure architecture

- Resource group and virtual network.
- Dedicated AKS and PostgreSQL subnets.
- Azure Kubernetes Service.
- Managed identity and subnet permissions.
- Azure Container Registry with disabled admin credentials.
- Kubelet AcrPull role assignment.
- PostgreSQL Flexible Server version 17.
- Three application databases.
- Private PostgreSQL DNS and networking.
- Restricted Kubernetes API access.
- Entra-integrated Kubernetes authorization.
- OIDC issuer and workload identity support.

## AWS architecture

- VPC spanning two availability zones.
- Public, private application and isolated database subnets.
- Internet gateway and shared NAT gateway.
- EKS managed Kubernetes cluster.
- Managed EC2 worker node group.
- IAM cluster and worker roles.
- Four immutable ECR repositories.
- Image scanning and untagged image lifecycle policies.
- Private encrypted RDS PostgreSQL version 17.
- AWS Secrets Manager-managed database password.
- Restricted Kubernetes API access.
- Kubernetes control plane audit logging.

## Validation

Run from the repository root:

    ./scripts/validate-terraform.ps1

The script checks:

- Terraform formatting.
- Provider initialization without backend configuration.
- Provider schema and configuration validation.
- Provider lock file availability.
- State and credential file exclusion.

Provider downloads require internet access.

No cloud authentication, infrastructure creation or cloud
resource modification is performed by this validation script.

## Azure deployment preparation

Actual deployment requires:

- An active Azure subscription.
- Azure CLI authentication.
- Required resource provider registrations.
- Regional VM and AKS quotas.
- Permissions to create resources and role assignments.
- A trusted public CIDR for Kubernetes API access.
- A unique resource naming suffix.
- An appropriately configured Terraform state backend.

Copy terraform.example.tfvars to terraform.tfvars and replace
the placeholders.

Supply the PostgreSQL password securely through the
TF_VAR_postgres_admin_password environment variable.

Do not store the password in source-controlled files.

The Azure PostgreSQL password can be present in Terraform state
even though the input variable is marked sensitive.

After deployment, the operator requires an appropriate Azure
Kubernetes Service RBAC role to administer the cluster.

## AWS deployment preparation

Actual deployment requires:

- An AWS account.
- Authenticated AWS CLI credentials.
- Required IAM permissions.
- Regional EKS, EC2 and RDS quotas.
- Trusted Kubernetes API access CIDRs.
- A configured Terraform state backend.

Copy terraform.example.tfvars to terraform.tfvars and replace
the placeholders.

RDS generates and manages its master password using
AWS Secrets Manager.

Only euroflow_orders is created during RDS provisioning.
Create euroflow_inventory and euroflow_shipments through an
authorized PostgreSQL connection before installing EuroFlow.

## Terraform state

Local state is suitable only for controlled development.

Production deployments require encrypted remote state,
restricted access, state locking and backup procedures.

Azure Storage and Amazon S3 are appropriate backend options.

Backend infrastructure must be bootstrapped separately.
No remote backend is automatically created by this commit.

Never commit Terraform state, plan files or real tfvars files.

Provider lock files are intentionally committed.

## Helm integration

Both Terraform configurations expose a helm_values output.

After successful infrastructure provisioning, export the
output as a JSON values file:

    terraform output -json helm_values

Use the generated configuration together with the appropriate
Azure or AWS Helm environment values.

Additional deployment prerequisites include:

- Publishing all four application container images.
- Creating the backend runtime Secret.
- Creating the dashboard runtime ConfigMap.
- Configuring PostgreSQL application credentials.
- Provisioning Kafka and all required topics.
- Configuring Kafka TLS and authentication where required.
- Installing Metrics Server for Horizontal Pod Autoscalers.

Kafka infrastructure is external to these Terraform roots.

The database administrator account is intended for bootstrap.
Create appropriately scoped application database roles before
production use.

## Security considerations

Database endpoints are private in both cloud configurations.

PostgreSQL TLS is enforced by server configuration.
Applications must also configure trusted certificates and
hostname verification.

Cloud API access is restricted to operator-supplied CIDRs.

AWS worker nodes use private subnets. Azure nodes use a
dedicated AKS subnet.

AWS node IAM permissions include the CNI policy for initial
cluster compatibility. Production deployments should move CNI
permissions to a dedicated workload identity.

AWS cluster creator administration is enabled for bootstrap.
Review and restrict administrator access after provisioning.

Azure ACR uses authenticated access but its public endpoint
is not disabled by this development configuration.

## Cost management

These configurations are development-oriented foundations.

Azure billable resources include AKS worker nodes, ACR,
PostgreSQL, disks, load balancing and network traffic.

AWS billable resources include EKS control plane, EC2 workers,
NAT gateway, public IPv4, RDS, ECR and CloudWatch.

The AKS Free control plane tier does not make the entire
deployment free.

The shared AWS NAT gateway reduces the number of NAT gateways
but introduces a single point of failure.

Database high availability and multi-region disaster recovery
are not enabled.

Node counts and database instance sizes require workload
validation before production deployment.

Do not provision resources without reviewing pricing,
subscription quotas and an approved cost budget.

## Cleanup

Review a destruction plan before removing infrastructure.

AWS RDS deletion protection must be deliberately disabled
before database destruction. Final snapshots can continue
to incur storage charges.

Database backups and required application data must be
preserved before infrastructure cleanup.

## Verification status

This commit provides Terraform configuration and offline
provider-schema validation.

Terraform validation does not establish that a cloud deployment
will succeed.

Cloud-specific plans, regional resource availability,
live connectivity, runtime security and workload performance
require additional verification.

No Azure or AWS deployment is claimed by this commit.

## AWS EKS security hardening

The EKS control plane uses a private API endpoint.
Public Kubernetes API access is disabled.

Kubernetes secrets are encrypted using a customer-managed
AWS KMS key with automatic key rotation enabled.

Cluster administration requires connectivity to the VPC
through an authorized private network or management host.

The KMS key introduces additional AWS costs if provisioned.

The AWS infrastructure remains validated locally.
No AWS resources have been provisioned.
