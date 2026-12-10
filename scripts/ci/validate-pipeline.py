from pathlib import Path
import re
import yaml

root = Path.cwd()

pipeline_path = root / ".gitlab-ci.yml"
pipeline = yaml.safe_load(pipeline_path.read_text(encoding="utf-8"))

expected_stages = ["validate", "security", "test", "build", "scan", "publish"]

assert pipeline["stages"] == expected_stages, "Unexpected pipeline stages"
assert pipeline.get("workflow", {}).get("rules"), "Workflow rules missing"

expected_includes = {
    "/.gitlab/ci/backend.yml",
    "/.gitlab/ci/frontend.yml",
    "/.gitlab/ci/infrastructure.yml",
    "/.gitlab/ci/containers.yml",
    "/.gitlab/ci/security.yml",
    "/.gitlab/ci/quality.yml",
    "/.gitlab/ci/e2e.yml",
    "/.gitlab/ci/performance.yml",
}

includes = {item["local"] for item in pipeline["include"]}
assert includes == expected_includes, "Unexpected pipeline includes"

jobs = {}

for include in sorted(includes):
    path = root / include.lstrip("/")
    assert path.is_file(), f"Missing include: {include}"

    content = yaml.safe_load(path.read_text(encoding="utf-8"))
    assert isinstance(content, dict), f"Invalid YAML: {include}"

    for name, config in content.items():
        assert name not in jobs, f"Duplicate job: {name}"
        jobs[name] = config

    print(f"YAML VALIDATED: {include}")

expected_jobs = {
    "backend:test",
    "frontend:quality",
    "frontend:build",
    "terraform:validate",
    "helm:validate",
    "kubernetes:validate",
    "containers:build",
    "containers:publish",
    "gitleaks:scan",
    "npm:audit",
    "dependency-check:scan",
    "trivy:configuration",
    "trivy:image",
    "sonarqube:quality",
    "e2e:system",
    "performance:load",
}

actual_jobs = {name for name in jobs if not name.startswith(".")}

assert actual_jobs == expected_jobs, "Unexpected pipeline job definitions"

for name in actual_jobs:
    config = jobs[name]

    assert config["stage"] in expected_stages, f"Invalid stage: {name}"
    assert config.get("script"), f"Missing script: {name}"

    extensions = config.get("extends", [])

    if isinstance(extensions, str):
        extensions = [extensions]

    for extension in extensions:
        assert extension in jobs, f"Missing template: {extension}"

    for dependency in config.get("needs", []):
        target = dependency["job"] if isinstance(dependency, dict) else dependency
        assert target in actual_jobs, f"Missing dependency: {target}"

    for dependency in config.get("dependencies", []):
        assert dependency in actual_jobs, f"Missing artifact dependency: {dependency}"

    print(f"JOB VALIDATED: {name}")

matrix = jobs[".application-matrix"]["parallel"]["matrix"]

assert len(matrix) == 4, "Expected four application components"

expected_components = {
    "order-service",
    "inventory-service",
    "shipment-service",
    "dashboard",
}

assert {entry["COMPONENT"] for entry in matrix} == expected_components

for entry in matrix:
    assert (root / entry["DOCKERFILE"]).is_file(), entry["DOCKERFILE"]
    assert (root / entry["BUILD_CONTEXT"]).is_dir(), entry["BUILD_CONTEXT"]
    print(f"BUILD CONTEXT VERIFIED: {entry['COMPONENT']}")

clouds = jobs["terraform:validate"]["parallel"]["matrix"][0]["CLOUD"]

assert set(clouds) == {"azure", "aws"}

for cloud in clouds:
    assert (root / f"infra/terraform/{cloud}/.terraform.lock.hcl").is_file()

publish = jobs["containers:publish"]

assert publish["stage"] == "publish"
assert publish["interruptible"] is False
assert len(publish["rules"]) == 2

all_yaml = "\n".join(
    (root / path.lstrip("/")).read_text(encoding="utf-8")
    for path in includes
)

assert "terraform apply" not in all_yaml
assert "kubectl apply" not in all_yaml
assert "helm install" not in all_yaml

assert not re.search(
    r"(?im)^\s*(CI_REGISTRY_PASSWORD|POSTGRES_PASSWORD|CLIENT_SECRET)\s*:",
    all_yaml,
), "Hardcoded credential variable detected"

assert "reports" in jobs["backend:test"]["artifacts"]
assert "reports" in jobs["frontend:quality"]["artifacts"]

expanded_jobs = 0

for name in actual_jobs:
    if name == "terraform:validate":
        expanded_jobs += len(clouds)
    elif name.startswith("containers:") or name == "trivy:image":
        expanded_jobs += len(matrix)
    else:
        expanded_jobs += 1

security_jobs = {
    "gitleaks:scan",
    "npm:audit",
    "dependency-check:scan",
    "trivy:configuration",
    "trivy:image",
    "sonarqube:quality",
    "e2e:system",
    "performance:load",
}

assert security_jobs.issubset(actual_jobs)

for name in security_jobs:
    config = jobs[name]

    assert config.get("allow_failure", False) is False
    assert config["stage"] in {"security", "scan"}
    assert config.get("artifacts", {}).get("when") == "always"

assert expected_stages.index("scan") < expected_stages.index("publish")
assert expected_stages.index("security") < expected_stages.index("build")

for path in [
    ".trivy.yaml",
    ".trivyignore",
    ".gitleaks.toml",
    "security/dependency-check.properties",
    "security/dependency-check-suppressions.xml",
]:
    assert (root / path).is_file(), f"Missing security policy: {path}"

print(f"SECURITY JOB DEFINITIONS: {len(security_jobs)}")
print("SECURITY GATE ORDER VERIFIED")
print(f"PIPELINE STAGES: {len(expected_stages)}")
print(f"JOB DEFINITIONS: {len(actual_jobs)}")
print(f"EXPANDED JOBS ON DEFAULT BRANCH: {expanded_jobs}")
print(f"APPLICATION BUILD TARGETS: {len(matrix)}")
print(f"TERRAFORM TARGETS: {len(clouds)}")
print("EUROFLOW GITLAB PIPELINE VALIDATION PASSED")
