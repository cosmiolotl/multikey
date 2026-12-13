#!/usr/bin/env python3
"""Release helper for the multi-branch MultiKey build.

Every supported Minecraft version lives on its own branch (main plus mc/*). The release workflow builds each
branch, then runs:

  release.py collect <checkout> <out_dir>   gather the built loader jars and a manifest describing them
  release.py publish <dist_dir>             upload every collected jar to Modrinth (skips versions already there)

Per-branch settings are read from that branch's gradle.properties:

  minecraft_version                 version the branch compiles against (used in jar and version names)
  release_game_versions             comma separated Minecraft versions to publish the jars for
  release_game_versions_<loader>    optional override for one loader (fabric, forge, neoforge)
  release_loaders_<loader>          optional override of the Modrinth loaders for one jar (e.g. forge,neoforge)
"""

import glob
import json
import os
import sys
import urllib.error
import urllib.request
import uuid

LOADERS = {
    # subproject: (default Modrinth loaders, required Modrinth dependencies)
    "fabric": (["fabric", "quilt"], ["P7dR8mSH"]),  # Fabric API
    "forge": (["forge"], []),
    "neoforge": (["neoforge"], []),
}
API = "https://api.modrinth.com/v2"
USER_AGENT = "multikey-release-workflow (+https://github.com/{})".format(os.environ.get("GITHUB_REPOSITORY", "unknown"))


def read_properties(path):
    props = {}
    with open(path, encoding="utf-8") as f:
        for line in f:
            line = line.strip()
            if not line or line.startswith(("#", "!")) or "=" not in line:
                continue
            key, value = line.split("=", 1)
            props[key.strip()] = value.strip()
    return props


def split_list(value):
    return [v.strip() for v in value.split(",") if v.strip()]


def collect(checkout, out_dir):
    props = read_properties(os.path.join(checkout, "gradle.properties"))
    mc = props["minecraft_version"]
    default_versions = split_list(props.get("release_game_versions", mc))
    os.makedirs(out_dir, exist_ok=True)
    files = []
    for loader, (default_loaders, deps) in LOADERS.items():
        jars = [
            j for j in glob.glob(os.path.join(checkout, loader, "build", "libs", "*.jar"))
            if not j.endswith(("-sources.jar", "-javadoc.jar"))
        ]
        if not jars:
            continue
        if len(jars) != 1:
            sys.exit("expected one {} jar, found {}".format(loader, jars))
        name = os.path.basename(jars[0])
        os.replace(jars[0], os.path.join(out_dir, name))
        files.append({
            "loader": loader,
            "file": name,
            "loaders": split_list(props.get("release_loaders_" + loader, ",".join(default_loaders))),
            "game_versions": split_list(props.get("release_game_versions_" + loader, ",".join(default_versions))),
            "dependencies": deps,
        })
    if not files:
        sys.exit("no loader jars found in " + checkout)
    manifest = {"minecraft_version": mc, "files": files}
    with open(os.path.join(out_dir, "release.json"), "w", encoding="utf-8") as f:
        json.dump(manifest, f, indent=2)
    print(json.dumps(manifest, indent=2))


def request(method, url, token, body=None, content_type=None):
    req = urllib.request.Request(url, data=body, method=method)
    req.add_header("User-Agent", USER_AGENT)
    if token:
        req.add_header("Authorization", token)
    if content_type:
        req.add_header("Content-Type", content_type)
    try:
        with urllib.request.urlopen(req, timeout=120) as resp:
            return json.load(resp)
    except urllib.error.HTTPError as e:
        sys.exit("{} {} failed: HTTP {} {}".format(method, url, e.code, e.read().decode("utf-8", "replace")))


def multipart(data, file_path):
    boundary = uuid.uuid4().hex
    with open(file_path, "rb") as f:
        payload = f.read()
    parts = [
        "--{}\r\nContent-Disposition: form-data; name=\"data\"\r\nContent-Type: application/json\r\n\r\n".format(boundary).encode(),
        json.dumps(data).encode(),
        "\r\n--{}\r\nContent-Disposition: form-data; name=\"file\"; filename=\"{}\"\r\nContent-Type: application/java-archive\r\n\r\n".format(
            boundary, os.path.basename(file_path)).encode(),
        payload,
        "\r\n--{}--\r\n".format(boundary).encode(),
    ]
    return b"".join(parts), "multipart/form-data; boundary=" + boundary


def version_type(version):
    v = version.lower()
    if "alpha" in v:
        return "alpha"
    if "beta" in v or "rc" in v or "pre" in v:
        return "beta"
    return "release"


def publish(dist_dir):
    version = os.environ["MOD_VERSION"]
    dry_run = os.environ.get("DRY_RUN", "false") == "true"
    token = os.environ.get("MODRINTH_TOKEN", "")
    project = os.environ.get("MODRINTH_PROJECT_ID", "")
    changelog = os.environ.get("CHANGELOG", "")
    if not dry_run and not (token and project):
        sys.exit("MODRINTH_TOKEN secret and MODRINTH_PROJECT_ID variable must be set to publish")

    existing = set()
    if project:
        existing = {v["version_number"] for v in request("GET", "{}/project/{}/version".format(API, project), token)}

    manifests = sorted(glob.glob(os.path.join(dist_dir, "**", "release.json"), recursive=True))
    if not manifests:
        sys.exit("no release manifests found in " + dist_dir)
    for manifest_path in manifests:
        with open(manifest_path, encoding="utf-8") as f:
            manifest = json.load(f)
        for entry in manifest["files"]:
            number = "{}+{}-{}".format(version, manifest["minecraft_version"], entry["loader"])
            pretty_loader = {"fabric": "Fabric", "forge": "Forge", "neoforge": "NeoForge"}[entry["loader"]]
            data = {
                "project_id": project,
                "name": "MultiKey {} ({} {})".format(version, pretty_loader, manifest["minecraft_version"]),
                "version_number": number,
                "changelog": changelog,
                "dependencies": [{"project_id": d, "dependency_type": "required"} for d in entry["dependencies"]],
                "game_versions": entry["game_versions"],
                "version_type": version_type(version),
                "loaders": entry["loaders"],
                "featured": False,
                "status": "listed",
                "file_parts": ["file"],
                "primary_file": "file",
            }
            jar = os.path.join(os.path.dirname(manifest_path), entry["file"])
            summary = "{} [{}] for {}".format(number, ", ".join(entry["loaders"]), ", ".join(entry["game_versions"]))
            if number in existing:
                print("skip (already on Modrinth): " + summary)
                continue
            if dry_run:
                print("would publish: " + summary)
                continue
            body, content_type = multipart(data, jar)
            created = request("POST", API + "/version", token, body, content_type)
            print("published: {} -> https://modrinth.com/mod/{}/version/{}".format(summary, project, created["id"]))


def main():
    if len(sys.argv) == 4 and sys.argv[1] == "collect":
        collect(sys.argv[2], sys.argv[3])
    elif len(sys.argv) == 3 and sys.argv[1] == "publish":
        publish(sys.argv[2])
    else:
        sys.exit(__doc__)


if __name__ == "__main__":
    main()
