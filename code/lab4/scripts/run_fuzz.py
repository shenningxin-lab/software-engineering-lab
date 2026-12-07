"""Run Jazzer on the original code and an explicitly labelled isolated mutant.

Usage: python lab4/scripts/run_fuzz.py
No production file is modified. Expected mutant failures are recorded, not hidden.
"""
from pathlib import Path
import datetime
import difflib
import hashlib
import json
import os
import shutil
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[2]
BACKEND = ROOT / "backend"
OUTPUT = ROOT / "lab4/test/fuzz"
OUTPUT.mkdir(parents=True, exist_ok=True)
MVN = shutil.which("mvn.cmd" if os.name == "nt" else "mvn")
if not MVN:
    raise SystemExit("Maven is required on PATH")
COMMAND = [MVN, "-B", "-ntp", "-s", "settings.xml",
           "-Dtest=CartInputFuzzTest", "-Djacoco.skip=true",
           "-Djazzer.instrumentation_includes=com.snx.takeaway.**", "test"]
RESOURCE = Path("com/snx/takeaway/lab4/CartInputFuzzTestInputs/cartJson")
STEPS = []


def run(name, directory, fuzz, expect_failure=False):
    env = os.environ.copy()
    env.pop("JAZZER_FUZZ", None)
    if fuzz:
        env["JAZZER_FUZZ"] = "1"
    logfile = OUTPUT / (name + ".log")
    print(name, "running", flush=True)
    with logfile.open("w", encoding="utf-8") as log:
        result = subprocess.run(COMMAND, cwd=directory, env=env, stdout=log,
                                stderr=subprocess.STDOUT, timeout=300)
    content = logfile.read_text(encoding="utf-8", errors="replace")
    STEPS.append({"step": name, "exit_code": result.returncode,
                  "expected_failure": expect_failure, "fuzzing": fuzz,
                  "command": COMMAND, "cwd": str(directory)})
    (OUTPUT / "execution.json").write_text(json.dumps(STEPS, indent=2), encoding="utf-8")
    print(name, "exit", result.returncode, flush=True)
    if expect_failure:
        if result.returncode == 0 or "ClassCastException" not in content:
            raise RuntimeError(f"{name}: expected real ClassCastException; inspect {logfile}")
    elif result.returncode:
        raise RuntimeError(f"{name} failed; inspect {logfile}")


run("01-original-regression", BACKEND, False)
run("02-original-fuzz", BACKEND, True)

# A fresh copy avoids touching the developer's working source, database, or running JAR.
mutant = Path(tempfile.mkdtemp(prefix="lab4-cart-mutant-"))
for name in ("pom.xml", "settings.xml"):
    shutil.copy2(BACKEND / name, mutant / name)
shutil.copytree(BACKEND / "src/main/java", mutant / "src/main/java")
fuzz_class = Path("src/test/java/com/snx/takeaway/lab4/CartInputFuzzTest.java")
(mutant / fuzz_class).parent.mkdir(parents=True, exist_ok=True)
shutil.copy2(BACKEND / fuzz_class, mutant / fuzz_class)
shutil.copytree(BACKEND / "src/test/resources", mutant / "src/test/resources", ignore=shutil.ignore_patterns("crash-*"))
source = mutant / "src/main/java/com/snx/takeaway/common/Inputs.java"
original = source.read_text(encoding="utf-8")
old = 'if (!(b.get("items") instanceof List<?> l) || l.stream().anyMatch(x -> !(x instanceof Map)))'
new = 'if (!(b.get("items") instanceof List<?> l))'
if original.count(old) != 1:
    raise RuntimeError("Mutation anchor changed; update deliberately instead of silently proceeding")
changed = original.replace(old, new)
source.write_text(changed, encoding="utf-8")
(OUTPUT / "injected-defect.patch").write_text("".join(difflib.unified_diff(
    original.splitlines(True), changed.splitlines(True),
    fromfile="a/backend/src/main/java/com/snx/takeaway/common/Inputs.java",
    tofile="b/backend/src/main/java/com/snx/takeaway/common/Inputs.java")), encoding="utf-8")
run("03-injected-fuzz", mutant, True, True)
crashes = list(mutant.rglob("crash-*"))
if not crashes:
    raise RuntimeError("Jazzer did not save a crash input; inspect injected-fuzz log")
crash_dir = OUTPUT / "crashes"
crash_dir.mkdir(exist_ok=True)
metadata = []
for crash in crashes:
    if not crash.is_file():
        continue
    data = crash.read_bytes()
    dest = crash_dir / crash.name
    dest.write_bytes(data)
    # The exact Jazzer artifact is replayed against both copies using JUnit regression mode.
    for base in (mutant, BACKEND):
        directory = base / "src/test/resources" / RESOURCE
        directory.mkdir(parents=True, exist_ok=True)
        (directory / crash.name).write_bytes(data)
    metadata.append({"file": crash.name, "sha256": hashlib.sha256(data).hexdigest(),
                     "bytes": len(data), "origin": "Jazzer on intentionally injected copy"})
run("04-injected-replay", mutant, False, True)
run("05-original-replay", BACKEND, False)
(OUTPUT / "summary.json").write_text(json.dumps({
    "time_utc": datetime.datetime.now(datetime.timezone.utc).isoformat(),
    "jazzer_version": "0.30.0", "mutant_directory": str(mutant),
    "production_source_modified": False,
    "defect": "Removed items array element type validation in isolated copy",
    "failure": "ClassCastException in real CartService.replace",
    "seeds_include_invalid_elements": True,
    "scope": "CartService input validation; persistence and transaction doubles; not an HTTP fuzz campaign",
    "crashes": metadata, "steps": STEPS}, ensure_ascii=False, indent=2), encoding="utf-8")
print("Saved reproducible crash and original-code replay evidence to", OUTPUT, flush=True)
