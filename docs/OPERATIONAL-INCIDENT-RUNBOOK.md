# EuroFlow Operational Incident Runbook

## Severity and escalation

| Severity | Condition | Proposed response target |
|---|---|---|
| SEV-1 | Outage, data loss or security breach | 15 minutes |
| SEV-2 | Degradation or loss of redundancy | 30 minutes |
| SEV-3 | Non-critical operational issue | Next business day |

Assign an incident owner and record the incident start time.

## Incident response

1. Determine affected services and business impact.
2. Preserve relevant logs, metrics and deployment evidence.
3. Identify recent application or configuration changes.
4. Contain the incident without deleting persistent storage.
5. Execute the approved recovery or rollback procedure.
6. Verify security, data integrity and business functionality.
7. Record recovery duration and corrective actions.

## Monitoring

Inspect Prometheus targets, alert states and Grafana dashboards.

Investigate service availability, HTTP errors, latency,
JVM memory pressure and database connection saturation.

Distinguish monitoring collection failure from service failure.

## Application rollback

Inspect deployment history:

    kubectl --context CONTEXT -n euroflow rollout history deployment/SERVICE

Restore an approved compatible revision:

    kubectl --context CONTEXT -n euroflow rollout undo deployment/SERVICE --to-revision=REVISION

Verify rollout completion:

    kubectl --context CONTEXT -n euroflow rollout status deployment/SERVICE --timeout=300s

Confirm database schema compatibility before rollback.
Database migrations are not automatically reversed.

## Kafka recovery

Use:

- scripts/Backup-KafkaKubernetes.ps1
- scripts/Restore-VerifyKafkaBackup.ps1
- scripts/Restore-KafkaOperational.ps1

Verify quorum, replica synchronization, authenticated access,
topic availability and historical message recovery.

Never reformat existing Kafka persistent storage.

## PostgreSQL recovery

Use scripts/Backup-RestorePostgresKubernetes.ps1.

Restore into an isolated environment first.

Verify table contents, schema compatibility, runtime privileges,
TLS connections and authenticated application workflows.

## Backup security

Use scripts/Protect-DisasterRecoveryBackups.ps1.

Store encrypted archives outside Git.

Maintain an independent backup location and separately
protected recovery credentials.

## Credential compromise

Identify affected identities and workloads.
Generate replacement credentials through the approved secret store.
Update dependent workloads and verify authentication.
Revoke compromised credentials and investigate their usage.

## Infrastructure rollback

Use encrypted remote Terraform state with locking.
Review infrastructure plans before applying changes.
Reconcile actual resources before any state recovery operation.

## Billing reconciliation

Approve infrastructure cost estimates before deployment.
Configure budget notifications.
Compare actual expenditure against the approved estimate.
After teardown, inspect retained resources and delayed charges.

## Incident closure

Record root cause, incident duration, recovery evidence,
data integrity findings and preventive actions.

## Verification boundaries

Response targets are proposed operational objectives.

Production escalation delivery, managed credential rotation,
offsite recovery, rollback exercises and billing reconciliation
require independent execution evidence.