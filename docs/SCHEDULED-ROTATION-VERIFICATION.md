# Scheduled Managed Secret Rotation Verification

Result: PASS

Verified at: 2026-12-13T03:28:39.9974449Z

## Verified controls

- Direct PowerShell execution.
- Windows Task Scheduler execution.
- Cryptographically generated replacement credential.
- Azure Key Vault secret version creation.
- Replacement credential retrieval verification.
- Previous secret version disabling.
- Weekly rotation scheduling.
- Explicit execution-result verification.

Next scheduled execution: 2026-12-20T03:00:00.0000000+02:00

Evidence SHA256: 71BA0D83F240D77589D1DFCE76FC5E30B8FC09DF236C20BD2FD241B73D5C38D7

## Verification boundaries

The disposable managed verification secret was rotated.

Live PostgreSQL and Kafka application credentials were
not rotated by this test.

The scheduled task uses the existing Windows user and
Azure CLI authentication context.

Independent unattended authentication requires successful
GitLab workload identity federation verification.