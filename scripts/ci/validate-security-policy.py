from pathlib import Path
import tomllib
import xml.etree.ElementTree as ET
import yaml

root = Path.cwd()

trivy = yaml.safe_load(
    (root / ".trivy.yaml").read_text(encoding="utf-8")
)

assert set(trivy["severity"]) == {"HIGH", "CRITICAL"}
assert trivy["exit-code"] == 1
assert trivy["ignore-unfixed"] is False

print("TRIVY VULNERABILITY POLICY PASSED")

with (root / ".gitleaks.toml").open("rb") as file:
    gitleaks = tomllib.load(file)

assert gitleaks["extend"]["useDefault"] is True
assert len(gitleaks["rules"]) == 2

print("GITLEAKS CONFIGURATION PASSED")

properties = {}

for line in (
    root / "security/dependency-check.properties"
).read_text(encoding="utf-8").splitlines():
    if line and not line.startswith("#"):
        key, value = line.split("=", 1)
        properties[key] = value

assert float(properties["failBuildOnCVSS"]) == 7.0
assert properties["failOnError"] == "true"

print("OWASP CVSS THRESHOLD PASSED")

suppression = ET.parse(
    root / "security/dependency-check-suppressions.xml"
)

assert len(list(suppression.getroot())) == 0

print("OWASP SUPPRESSION POLICY PASSED")

exceptions = [
    line
    for line in (root / ".trivyignore").read_text(
        encoding="utf-8"
    ).splitlines()
    if line.strip() and not line.lstrip().startswith("#")
]

assert not exceptions, "Unapproved Trivy exceptions detected"

print("TRIVY EXCEPTION POLICY PASSED")

pipeline = yaml.safe_load(
    (root / ".gitlab-ci.yml").read_text(encoding="utf-8")
)

assert pipeline["stages"] == [
    "validate",
    "security",
    "test",
    "build",
    "scan",
    "publish",
]

security = yaml.safe_load(
    (root / ".gitlab/ci/security.yml").read_text(encoding="utf-8")
)

assert len(security) == 5

for name, config in security.items():
    assert not config.get("allow_failure", False), name
    assert config["artifacts"]["when"] == "always", name

print("SECURITY PIPELINE ENFORCEMENT PASSED")
print("EUROFLOW SECURITY POLICY VALIDATION PASSED")
