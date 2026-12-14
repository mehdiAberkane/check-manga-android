"""Turns the CycloneDX SBOM of the release APK into a GitHub dependency graph snapshot.

usage: sbom_snapshot.py BOM SHA REF RUN_ID > snapshot.json
The SBOM may come from a pull request build: it is only read as data.
"""

import json
import sys
from datetime import datetime, timezone


def snapshot(bom, sha, ref, run_id, now):
    root = bom.get("metadata", {}).get("component", {}).get("bom-ref")
    direct = set()
    for entry in bom.get("dependencies", []):
        if entry.get("ref") == root:
            direct.update(entry.get("dependsOn", []))
    resolved = {}
    for component in bom.get("components", []):
        purl = component.get("purl")
        if not isinstance(purl, str) or not purl.startswith("pkg:maven/"):
            continue
        # The "?type=aar" qualifier is not part of the package's identity.
        purl = purl.split("?")[0]
        relationship = "direct" if component.get("bom-ref") in direct else "indirect"
        resolved[purl] = {"package_url": purl, "relationship": relationship, "scope": "runtime"}
    if not resolved:
        raise SystemExit("No Maven component found in the SBOM")
    return {
        "version": 0,
        "sha": sha,
        "ref": ref,
        # Same correlator everywhere: it is what lets GitHub compare a pull request with main.
        "job": {"id": run_id, "correlator": "sbom-release-runtime"},
        "detector": {
            "name": "manga-reminder-sbom",
            "version": "1",
            "url": "https://github.com/CycloneDX/cyclonedx-gradle-plugin",
        },
        "scanned": now,
        "manifests": {
            "app": {
                "name": "app",
                "file": {"source_location": "gradle/libs.versions.toml"},
                "resolved": resolved,
            }
        },
    }


if __name__ == "__main__":
    path, sha, ref, run_id = sys.argv[1:5]
    with open(path, encoding="utf-8") as file:
        bom = json.load(file)
    now = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    json.dump(snapshot(bom, sha, ref, run_id, now), sys.stdout)
