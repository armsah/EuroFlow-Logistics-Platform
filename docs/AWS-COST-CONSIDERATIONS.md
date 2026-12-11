# AWS Cost Considerations

No AWS resources were provisioned during this project's verification.

Potential cost drivers include:

| Resource | Cost driver |
|---|---|
| EKS | Cluster control plane |
| EC2 | Worker-node instance hours |
| RDS | Database instance, storage and backups |
| NAT Gateway | Hourly usage and processed data |
| EBS | Persistent volumes and snapshots |
| ECR | Container image storage |
| CloudWatch | Log ingestion and retention |
| Secrets Manager | Stored secrets and API usage |
| Networking | Public IPv4 addresses and data transfer |

Review the AWS Pricing Calculator before provisioning.

Use temporary verification environments only when necessary.

Terraform validation and local Helm rendering do not create AWS
resources.

A successful Terraform destruction does not guarantee that all
associated charges have stopped. Independently inspect retained
snapshots, container repositories, persistent volumes, logs and
billing records.
