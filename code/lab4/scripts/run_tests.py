"""Reproduce unit-only coverage, then all backend tests and frontend checks.

Usage: python lab4/scripts/run_tests.py
Does not push Git changes, stop services, or access the application's data directory.
"""
from pathlib import Path
import datetime
import json
import os
import shutil
import subprocess
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[2]
BACKEND = ROOT / "backend"
OUTPUT = ROOT / "lab4/test"
MVN = shutil.which("mvn.cmd" if os.name == "nt" else "mvn")
NPM = shutil.which("npm.cmd" if os.name == "nt" else "npm")
STEPS = []


def run(name, command, directory, logfile):
    logfile.parent.mkdir(parents=True, exist_ok=True)
    print(name, "running", flush=True)
    with logfile.open("w", encoding="utf-8") as log:
        result = subprocess.run(command, cwd=directory, stdout=log, stderr=subprocess.STDOUT, timeout=600)
    STEPS.append({"name": name, "command": command, "exit_code": result.returncode})
    if result.returncode:
        raise RuntimeError(f"{name} failed; inspect {logfile}")
    print(name, "passed", flush=True)


def coverage(xml):
    for cls in ET.parse(xml).iter("class"):
        if cls.attrib["name"] == "com/snx/takeaway/order/OrderRules":
            return {c.attrib["type"]: {
                "covered": int(c.attrib["covered"]), "missed": int(c.attrib["missed"]),
                "percent": round(100 * int(c.attrib["covered"]) /
                                 (int(c.attrib["covered"]) + int(c.attrib["missed"])), 2)}
                for c in cls.findall("counter")}
    raise RuntimeError("OrderRules coverage missing")


# Remove only the known coverage file so previous integration runs cannot inflate unit coverage.
execution = BACKEND / "target/jacoco.exec"
execution.unlink(missing_ok=True)
base = [MVN, "-B", "-ntp", "-s", "settings.xml"]
# Run verification goals directly: no jar/package step can overwrite an application in use.
goals = ["test", "jacoco:report", "jacoco:check@coverage-report"]
run("unit-only", base + ["-Dtest=OrderCancellationUnitTest"] + goals, BACKEND, OUTPUT / "unit/run.log")
unit = OUTPUT / "unit"
shutil.copytree(BACKEND / "target/site/jacoco", unit / "coverage", dirs_exist_ok=True)
shutil.copy2(BACKEND / "target/surefire-reports/TEST-com.snx.takeaway.lab4.OrderCancellationUnitTest.xml", unit / "junit.xml")
unit_coverage = coverage(unit / "coverage/jacoco.xml")
execution.unlink(missing_ok=True)
run("all-backend-tests", base + goals, BACKEND, OUTPUT / "integration/all-backend.log")
reports = BACKEND / "target/surefire-reports"
# An optional fuzz run leaves its own report; it is deliberately not counted as a standard test.
suites = []
for path in reports.glob("TEST-*.xml"):
    if "FuzzTest" in path.name:
        continue
    suite = ET.parse(path).getroot()
    suites.append({k: suite.attrib[k] for k in ("name", "tests", "failures", "errors", "skipped")})
    dest = OUTPUT / "integration/junit" / path.name
    dest.parent.mkdir(parents=True, exist_ok=True)
    shutil.copy2(path, dest)
shutil.copytree(BACKEND / "target/site/jacoco", OUTPUT / "integration/coverage", dirs_exist_ok=True)
shutil.copy2(BACKEND / "target/lab4/integration-http-trace.json", OUTPUT / "integration/http-trace.json")
run("frontend-types", [NPM, "run", "generate:types"], ROOT / "frontend", OUTPUT / "ci/frontend-types.log")
run("frontend-build", [NPM, "run", "build"], ROOT / "frontend", OUTPUT / "ci/frontend-build.log")
summary = {"time_utc": datetime.datetime.now(datetime.timezone.utc).isoformat(),
           "unit_coverage": unit_coverage, "backend_suites": suites,
           "total_tests": sum(int(x["tests"]) for x in suites),
           "total_failures": sum(int(x["failures"]) for x in suites),
           "total_errors": sum(int(x["errors"]) for x in suites),
           "steps": STEPS,
           "github_actions": "Configured locally; not pushed or executed at user's request; success screenshot pending"}
(OUTPUT / "summary.json").write_text(json.dumps(summary, ensure_ascii=False, indent=2), encoding="utf-8")
print(json.dumps(summary, ensure_ascii=False, indent=2), flush=True)
