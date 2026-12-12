# Remote GitLab CI/CD Verification

## Verification outcome

**Status: PASSED**

| Metric | Result |
|---|---|
| Pipeline ID | 3190732985 |
| Verified commit | bf3ce620261d1a0ad6241c52808af79c7bc70e85 |
| Pipeline status | success |
| Total jobs | 26 |
| Successful jobs | 26 |
| Failed jobs | 0 |
| Skipped jobs | 0 |
| Success rate | 100% |
| Created at | 2026-12-12T22:22:39.754Z |
| Finished at | 2026-12-12T22:40:30.759Z |
| Duration (seconds) | 1059 |

Pipeline evidence: https://gitlab.com/armsah/EuroFlow-Logistics-Platform/-/pipelines/3190732985

## Individual job results

| Job | Job ID | Status | Duration (seconds) |
|---|---:|---|---:|
| backend:test | 18917145784 | success | 235.312225 |
| containers:build: [dashboard, frontend/euroflow-dashboard, frontend/euroflow-dashboard/Dockerfile] | 18917145790 | success | 77.745952 |
| containers:build: [inventory-service, backend, backend/inventory-service/Dockerfile] | 18917145788 | success | 133.115046 |
| containers:build: [order-service, backend, backend/order-service/Dockerfile] | 18917145787 | success | 141.350438 |
| containers:build: [shipment-service, backend, backend/shipment-service/Dockerfile] | 18917145789 | success | 138.361755 |
| containers:publish: [dashboard, frontend/euroflow-dashboard, frontend/euroflow-dashboard/Dockerfile] | 18917145801 | success | 78.008572 |
| containers:publish: [inventory-service, backend, backend/inventory-service/Dockerfile] | 18917145799 | success | 89.490655 |
| containers:publish: [order-service, backend, backend/order-service/Dockerfile] | 18917145798 | success | 82.679453 |
| containers:publish: [shipment-service, backend, backend/shipment-service/Dockerfile] | 18917145800 | success | 78.407102 |
| dependency-check:scan | 18917145782 | success | 85.63745 |
| e2e:system | 18917145796 | success | 192.91875 |
| frontend:build | 18917145786 | success | 43.025136 |
| frontend:quality | 18917145785 | success | 53.179436 |
| gitleaks:scan | 18917145780 | success | 13.834963 |
| helm:validate | 18917145778 | success | 9.127907 |
| kubernetes:validate | 18917145779 | success | 21.087677 |
| npm:audit | 18917145781 | success | 35.591321 |
| performance:load | 18917145797 | success | 152.637791 |
| sonarqube:quality | 18917145795 | success | 132.644814 |
| terraform:validate: [aws] | 18917145777 | success | 27.692845 |
| terraform:validate: [azure] | 18917145776 | success | 15.999705 |
| trivy:configuration | 18917145783 | success | 16.877475 |
| trivy:image: [dashboard, frontend/euroflow-dashboard, frontend/euroflow-dashboard/Dockerfile] | 18917145794 | success | 120.191473 |
| trivy:image: [inventory-service, backend, backend/inventory-service/Dockerfile] | 18917145792 | success | 126.02352 |
| trivy:image: [order-service, backend, backend/order-service/Dockerfile] | 18917145791 | success | 139.750308 |
| trivy:image: [shipment-service, backend, backend/shipment-service/Dockerfile] | 18917145793 | success | 128.855828 |

## Verified capabilities

- Remote GitLab pipeline execution.
- Protected project-specific Docker runner.
- Backend and frontend automated testing.
- AWS and Azure Terraform validation.
- Kubernetes and Helm validation.
- Source, dependency and container vulnerability scanning.
- SonarQube quality gate enforcement.
- Public Chromium end-to-end regression testing.
- Authenticated API performance testing.
- Successful publication of all four application images.

## Verification scope

Milestone 2 remote CI/CD execution and publication verification is complete.

The system and performance jobs targeted the existing local verification runtime through the protected runner.

The separate authenticated browser project and unattended identity provisioning were not verified by this pipeline.

Runtime testing against the exact newly built image digests remains a separate integration improvement.

Live AWS deployment is outside this verification scope.

## Credential handling

No access tokens, passwords or private keys are included in this evidence.
The temporary delegated performance token is removed after verification.
