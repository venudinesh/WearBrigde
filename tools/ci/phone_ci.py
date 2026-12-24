#!/usr/bin/env python3
"""CI automation for the English WearBridge phone fork.

Runs on the ``automation`` branch (which holds tooling, glossaries, caches and
``.github/fork-state.json``), regenerates the English ``master`` branch from
upstream ``799953468/WearBrigde``, rebuilds/signs release APKs, mirrors upstream
releases as English releases, and records state only after everything succeeds.

Safety properties:
- Before anything is pushed/published, the translated tree is scanned for CJK
  in ``app/src/main``; unit tests and the release build must pass.
- Existing upstream Chinese tags on the fork are force-updated to the translated
  commits only after successful builds.
- Release notes/titles generated here are English-only.
- Source releases are never pushed to the upstream LSPosed repository.
"""
from __future__ import annotations

import argparse
import datetime as dt
import hashlib
import json
import os
import re
import shutil
import subprocess
import sys
import traceback
from pathlib import Path
from typing import Any

CJK_RX = re.compile(r"[\u3400-\u4dbf\u4e00-\u9fff\uf900-\ufaff]")
STATE_REL = ".github/fork-state.json"
AUTO_GLOSS_REL = "tools/english-migration/glossary_phone.auto.json"
OVERLAY_PATHS = ["README.md", ".github/workflows", "tools"]
SAFE_SKIP_DIRS = {"__pycache__", ".pytest_cache"}
SAFE_SKIP_SUFFIXES = {".pyc", ".pyo"}


def log(msg: str = "") -> None:
    print(msg, flush=True)


def run(
    cmd: list[str],
    cwd: Path | str | None = None,
    env: dict[str, str] | None = None,
    check: bool = True,
    capture: bool = True,
    input_text: str | None = None,
) -> subprocess.CompletedProcess[str]:
    merged_env = os.environ.copy()
    if env:
        merged_env.update(env)
    proc = subprocess.run(
        cmd,
        cwd=str(cwd) if cwd else None,
        env=merged_env,
        input=input_text,
        capture_output=capture,
        text=True,
        encoding="utf-8",
        errors="replace",
    )
    if check and proc.returncode != 0:
        out = ((proc.stdout or "") + "\n" + (proc.stderr or "")).strip()
        raise RuntimeError(f"Command failed ({proc.returncode}): {' '.join(cmd)}\n{out[-4000:]}")
    return proc


def git(repo: Path, *args: str, check: bool = True, input_text: str | None = None, env: dict[str, str] | None = None) -> str:
    proc = run(["git", *args], cwd=repo, check=check, input_text=input_text, env=env)
    return (proc.stdout or "").strip()


def git_ok(repo: Path, *args: str) -> bool:
    return run(["git", *args], cwd=repo, check=False, capture=True).returncode == 0


def git_commit_env() -> dict[str, str]:
    return {
        "GIT_AUTHOR_NAME": os.environ.get("GIT_AUTHOR_NAME", "WearBridge English Automation"),
        "GIT_AUTHOR_EMAIL": os.environ.get("GIT_AUTHOR_EMAIL", "actions@users.noreply.github.com"),
        "GIT_COMMITTER_NAME": os.environ.get("GIT_COMMITTER_NAME", "WearBridge English Automation"),
        "GIT_COMMITTER_EMAIL": os.environ.get("GIT_COMMITTER_EMAIL", "actions@users.noreply.github.com"),
    }


# ---------------------------------------------------------------------------
# GitHub CLI / API helpers
# ---------------------------------------------------------------------------
def gh_env() -> dict[str, str]:
    env = {}
    token = os.environ.get("GH_TOKEN") or os.environ.get("GITHUB_TOKEN") or ""
    if token:
        env["GH_TOKEN"] = token
    return env


def gh_json(endpoint: str) -> Any:
    proc = run(["gh", "api", endpoint], env=gh_env())
    return json.loads(proc.stdout)


def fetch_upstream_releases(upstream_repo: str) -> list[dict[str, Any]]:
    raw = gh_json(f"repos/{upstream_repo}/releases?per_page=100")
    releases = [r for r in raw if not r.get("draft")]
    releases.sort(key=lambda r: (r.get("published_at") or r.get("created_at") or "", r.get("tag_name") or ""), reverse=True)
    return releases


# ---------------------------------------------------------------------------
# Overlay + tooling hash
# ---------------------------------------------------------------------------
def load_json(path: Path) -> Any:
    return json.loads(path.read_text(encoding="utf-8-sig"))


def collect_overlay(repo: Path) -> dict[str, bytes]:
    files: dict[str, bytes] = {}
    for rel in OVERLAY_PATHS:
        p = repo / rel
        if p.is_file():
            files[rel] = p.read_bytes()
        elif p.is_dir():
            for f in sorted(p.rglob("*")):
                if not f.is_file():
                    continue
                if any(part in SAFE_SKIP_DIRS for part in f.relative_to(repo).parts):
                    continue
                if f.suffix in SAFE_SKIP_SUFFIXES:
                    continue
                files[f.relative_to(repo).as_posix()] = f.read_bytes()
    return files


def overlay_hash(files: dict[str, bytes]) -> str:
    h = hashlib.sha256()
    for rel in sorted(files):
        h.update(rel.encode("utf-8"))
        h.update(b"\0")
        h.update(hashlib.sha256(files[rel]).digest())
    return h.hexdigest()


def is_prerelease_tag(tag: str) -> bool:
    return "-" in tag.lstrip("v").split("+", 1)[0]


def parse_semver(tag: str) -> tuple[int, int, int] | None:
    m = re.match(r"^v?(\d+)\.(\d+)\.(\d+)", tag.strip())
    if not m:
        return None
    return int(m.group(1)), int(m.group(2)), int(m.group(3))


def version_code_for(version_name: str) -> int:
    parsed = parse_semver(version_name)
    if not parsed:
        return 1
    major, minor, patch = parsed
    return max(1, major * 1_000_000 + minor * 1_000 + patch)


def _prerelease_key(pre: str) -> tuple[tuple[int, int, str], ...]:
    tokens: list[tuple[int, int, str]] = []
    for ident in re.split(r"[._-]", pre):
        for m in re.findall(r"[A-Za-z]+|[0-9]+", ident):
            tokens.append((0, int(m), "") if m.isdigit() else (1, 0, m.lower()))
    return tuple(tokens)


def snapshot_tag_for(releases: list[dict[str, Any]], upstream_sha: str) -> str:
    """Derive a snapshot tag that sorts just above the newest upstream release.

    The tag must compare greater than the release it follows (so beta/stable users
    on that release are offered the snapshot) while staying below the next
    plausible upstream release, otherwise a stale snapshot would shadow real
    upstream releases in the app's beta channel (which picks the highest SemVer).
    The commit hash lives in build metadata so all snapshots of the same base
    compare equal and the newest publication wins.
    """
    sha7 = upstream_sha[:7]
    best: tuple[tuple[int, int, int], int, tuple[tuple[int, int, str], ...], str] | None = None
    for r in releases:
        raw = str(r.get("tag_name") or "").strip().lstrip("vV").split("+", 1)[0]
        core = parse_semver(raw)
        if not core:
            continue
        has_pre = "-" in raw
        pre = raw.split("-", 1)[1] if has_pre else ""
        key = (core, 0 if has_pre else 1, _prerelease_key(pre) if has_pre else (), raw)
        if best is None or key > best:
            best = key
    if best is None:
        return f"v0.0.1-alpha+{sha7}"
    core, stable_flag, _pre_key, version = best
    if stable_flag == 0 and "-" in version:
        base_core, pre = version.split("-", 1)
        return f"v{base_core}-{pre}-en+{sha7}"
    major, minor, patch = core
    return f"v{major}.{minor}.{patch + 1}-alpha+{sha7}"


# ---------------------------------------------------------------------------
# State
# ---------------------------------------------------------------------------
def default_state() -> dict[str, Any]:
    return {
        "version": 1,
        "initialized": False,
        "upstreamRepo": "799953468/WearBrigde",
        "upstreamMasterSha": "",
        "masterCommit": "",
        "toolingHash": "",
        "seenReleases": [],
        "mirroredReleases": {},
        "snapshots": {},
        "updatedAt": "",
    }


def read_state(repo: Path) -> dict[str, Any]:
    path = repo / STATE_REL
    state = default_state()
    if path.exists():
        try:
            loaded = load_json(path)
            if isinstance(loaded, dict):
                state.update(loaded)
        except Exception as exc:  # noqa: BLE001
            log(f"WARNING: cannot parse {STATE_REL}: {exc}")
    return state


def write_state(repo: Path, state: dict[str, Any]) -> None:
    path = repo / STATE_REL
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(state, ensure_ascii=False, indent=2, sort_keys=True) + "\n", encoding="utf-8", newline="\n")


# ---------------------------------------------------------------------------
# Worktree generation
# ---------------------------------------------------------------------------
def remove_worktree(repo: Path, wt_dir: Path) -> None:
    if wt_dir.exists():
        run(["git", "worktree", "remove", "--force", str(wt_dir)], cwd=repo, check=False)
        if wt_dir.exists():
            shutil.rmtree(wt_dir, ignore_errors=True)
    git(repo, "worktree", "prune", check=False)


def add_worktree(repo: Path, base_sha: str, wt_dir: Path) -> Path:
    remove_worktree(repo, wt_dir)
    wt_dir.parent.mkdir(parents=True, exist_ok=True)
    git(repo, "worktree", "add", "--detach", "--force", str(wt_dir), base_sha)
    return wt_dir


def copy_overlay_into_worktree(overlay_files: dict[str, bytes], wt: Path) -> None:
    # Upstream .github holds release/LSPosed workflows that must never run on the fork.
    shutil.rmtree(wt / ".github", ignore_errors=True)
    shutil.rmtree(wt / "tools", ignore_errors=True)
    for rel, data in overlay_files.items():
        target = wt / rel
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_bytes(data)


def scan_cjk_source(root: Path) -> list[str]:
    hits: list[str] = []
    for p in sorted(root.rglob("*")):
        if not p.is_file() or p.suffix.lower() not in {".kt", ".xml", ".json"}:
            continue
        try:
            text = p.read_text(encoding="utf-8-sig")
        except Exception:  # noqa: BLE001
            continue
        if CJK_RX.search(text):
            first = next((ln.strip() for ln in text.splitlines() if CJK_RX.search(ln)), "")
            hits.append(f"{p.relative_to(root).as_posix()} :: {first[:160]}")
    return hits


def translate_worktree(wt: Path, report_path: Path, machine_translate: bool = True) -> None:
    tool_dir = wt / "tools" / "english-migration"
    cmd = [
        sys.executable,
        str(tool_dir / "apply_english.py"),
        "--repo-root",
        str(wt),
        "--tool-dir",
        str(tool_dir),
        "--report",
        str(report_path),
    ]
    if machine_translate:
        cmd.append("--machine-translate")
    env = {"PYTHONIOENCODING": "utf-8"}
    proc = run(cmd, cwd=wt, env=env, check=False, capture=True)
    out = (proc.stdout or "") + ("\n" + proc.stderr if proc.stderr else "")
    tail = "\n".join(out.strip().splitlines()[-40:])
    log(tail)
    if proc.returncode != 0:
        raise RuntimeError(f"Translation failed in {wt} (report: {report_path})")
    hits = scan_cjk_source(wt / "app" / "src" / "main")
    if hits:
        raise RuntimeError("CJK remains in app/src/main after translation:\n" + "\n".join(hits[:40]))


def merge_auto_glossaries(worktrees: list[Path]) -> str:
    merged: dict[str, Any] = {
        "version": 1,
        "derivedFrom": "Machine translations cached by the English automation workflow. "
                       "Reviewed entries should be moved into glossary_phone.json.",
        "lineMap": {},
        "literalMap": {},
    }
    found = False
    for wt in worktrees:
        path = wt / AUTO_GLOSS_REL
        if not path.exists():
            continue
        try:
            data = load_json(path)
        except Exception as exc:  # noqa: BLE001
            log(f"WARNING: unreadable auto glossary in {wt}: {exc}")
            continue
        found = True
        for key in ("lineMap", "literalMap"):
            src = data.get(key) or {}
            if isinstance(src, dict):
                merged[key].update({str(k): str(v) for k, v in src.items()})
    if not found:
        merged = {"version": 1, "lineMap": {}, "literalMap": {}}
    text = json.dumps(merged, ensure_ascii=False, indent=2) + "\n"
    for wt in worktrees:
        path = wt / AUTO_GLOSS_REL
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(text, encoding="utf-8", newline="\n")
    return text


def write_tree_for_worktree(wt: Path) -> str:
    git(wt, "add", "-A")
    return git(wt, "write-tree")


def create_commit(repo: Path, tree: str, parent: str | None, message: str) -> str:
    args = ["commit-tree", tree]
    if parent:
        args += ["-p", parent]
    commit = git(repo, *args, input_text=message + "\n", env=git_commit_env())
    return commit


def tree_of(repo: Path, commit: str) -> str:
    return git(repo, "rev-parse", f"{commit}^{{tree}}")


# ---------------------------------------------------------------------------
# Gradle build / signing
# ---------------------------------------------------------------------------
def resolve_signing_requirement(allow_debug: bool) -> dict[str, str]:
    env = {k: os.environ.get(k, "") for k in ("SIGNING_STORE_FILE", "SIGNING_STORE_PASSWORD", "SIGNING_KEY_ALIAS", "SIGNING_KEY_PASSWORD")}
    ok = bool(env["SIGNING_STORE_FILE"] and Path(env["SIGNING_STORE_FILE"]).exists() and env["SIGNING_STORE_PASSWORD"] and env["SIGNING_KEY_ALIAS"])
    if not ok and not allow_debug:
        raise RuntimeError(
            "Signing secrets are required for real releases: set SIGNING_STORE_FILE, SIGNING_STORE_PASSWORD, "
            "SIGNING_KEY_ALIAS and SIGNING_KEY_PASSWORD (use --allow-debug-signing for local dry runs)."
        )
    if not ok:
        log("WARNING: no signing keystore configured; Gradle will fall back to the runner debug key.")
    return env


def gradle_cmd(wt: Path, args: list[str]) -> list[str]:
    if os.name == "nt":
        return ["cmd", "/c", str(wt / "gradlew.bat"), *args]
    return [str(wt / "gradlew"), *args]


def run_gradle(wt: Path, args: list[str], env: dict[str, str]) -> str:
    proc = run(gradle_cmd(wt, args), cwd=wt, env=env, check=False)
    out = ((proc.stdout or "") + "\n" + (proc.stderr or "")).strip()
    if proc.returncode != 0:
        raise RuntimeError(f"Gradle failed in {wt}: {' '.join(args)}\n{out[-6000:]}")
    return out


def find_apksigner() -> str | None:
    for base in [os.environ.get("ANDROID_HOME", ""), os.environ.get("ANDROID_SDK_ROOT", ""), str(Path.home() / "Android" / "Sdk"), str(Path(os.environ.get("LOCALAPPDATA", "")) / "Android" / "Sdk")]:
        if not base:
            continue
        bt = Path(base) / "build-tools"
        if not bt.is_dir():
            continue
        candidates = sorted([d for d in bt.iterdir() if d.is_dir()], key=lambda p: [int(x) if x.isdigit() else 0 for x in re.split(r"[.\-]", p.name)], reverse=True)
        for d in candidates:
            for name in ("apksigner.bat", "apksigner"):
                exe = d / name
                if exe.exists():
                    return str(exe)
    found = shutil.which("apksigner")
    return found


def verify_apk_signing(apk: Path, keystore: Path, store_pass: str, alias: str, key_pass: str) -> None:
    apksigner = find_apksigner()
    if not apksigner:
        log("WARNING: apksigner not found; skipping signature verification")
        return
    proc = run([apksigner, "verify", "--print-certs", str(apk)], check=False, capture=True)
    if proc.returncode != 0:
        raise RuntimeError(f"apksigner verify failed for {apk}:\n{(proc.stdout or '') + (proc.stderr or '')}")
    m = re.search(r"Signer #1 certificate SHA-256 digest:\s*([0-9a-fA-F]{64})", proc.stdout or "")
    if not m:
        log("WARNING: could not parse signer digest from apksigner output; skipping comparison")
        return
    signer = m.group(1).lower()
    # Derive expected certificate digest with keytool (JDK is available on runners).
    kt = shutil.which("keytool") or "keytool"
    kp = run(
        [kt, "-list", "-v", "-keystore", str(keystore), "-storepass", store_pass, "-alias", alias],
        check=False,
        capture=True,
    )
    dm = re.search(r"SHA256:\s*([0-9A-Fa-f:]{95})", kp.stdout or "")
    if dm:
        expected = dm.group(1).replace(":", "").lower()
        if expected != signer:
            raise RuntimeError(f"APK signer certificate mismatch: apk={signer} keystore={expected}")
        log(f"APK signature verified: cert SHA-256 {signer}")


def build_release(wt: Path, version_name: str, tag: str, out_dir: Path, env: dict[str, str], verify_signing: bool = True) -> Path:
    version_code = version_code_for(version_name)
    log(f"Building {tag}: versionName={version_name} versionCode={version_code}")
    out = run_gradle(
        wt,
        ["--no-daemon", f"-PappVersionName={version_name}", f"-PappVersionCode={version_code}", "assembleRelease", "--console=plain"],
        env,
    )
    # Keep logs compact but useful on failure.
    log("\n".join(out.splitlines()[-5:]))
    meta_file = wt / "app" / "build" / "outputs" / "apk" / "release" / "output-metadata.json"
    if meta_file.exists():
        meta = load_json(meta_file)
        built_name = None
        for el in meta.get("elements", []):
            if el.get("outputFile"):
                built_name = el.get("versionName")
                break
        if built_name and built_name != version_name:
            raise RuntimeError(f"Built APK versionName mismatch: {built_name!r} != {version_name!r}")
    apk_src = wt / "app" / "build" / "outputs" / "apk" / "release" / "app-release.apk"
    if not apk_src.exists():
        raise RuntimeError(f"Release APK missing: {apk_src}")
    out_dir.mkdir(parents=True, exist_ok=True)
    asset = out_dir / f"WearBridge-{tag}.apk"
    shutil.copy2(apk_src, asset)
    digest = hashlib.sha256(asset.read_bytes()).hexdigest()
    log(f"Built {asset.name}: {asset.stat().st_size} bytes sha256={digest}")
    if verify_signing and env.get("SIGNING_STORE_FILE") and Path(env["SIGNING_STORE_FILE"]).exists():
        verify_apk_signing(
            asset,
            Path(env["SIGNING_STORE_FILE"]),
            env.get("SIGNING_STORE_PASSWORD", ""),
            env.get("SIGNING_KEY_ALIAS", ""),
            env.get("SIGNING_KEY_PASSWORD") or env.get("SIGNING_STORE_PASSWORD", ""),
        )
    return asset


def run_unit_tests(wt: Path, env: dict[str, str]) -> None:
    log(f"Running unit tests in {wt.name} ...")
    out = run_gradle(wt, ["--no-daemon", ":app:testDebugUnitTest", "--console=plain"], env)
    tail = [ln for ln in out.splitlines() if "tests completed" in ln or "BUILD SUCCESSFUL" in ln or "FAILED" in ln]
    log("\n".join(tail[-6:]))


# ---------------------------------------------------------------------------
# Release notes / GitHub releases
# ---------------------------------------------------------------------------
def release_title(tag: str, kind: str, prerelease: bool) -> str:
    if kind == "snapshot":
        return f"WearBridge {tag} (English snapshot, Pre-release)"
    if prerelease:
        suffix = tag.split("-", 1)[1] if "-" in tag else "pre"
        label = "Beta Pre-release" if suffix.startswith("beta") else ("RC Pre-release" if suffix.startswith("rc") else ("Alpha Pre-release" if suffix.startswith("alpha") else "Pre-release"))
        return f"WearBridge {tag} ({label}, English rebuild)"
    return f"WearBridge {tag} (English rebuild)"


def release_notes(tag: str, kind: str, prerelease: bool, upstream: dict[str, Any] | None, sha: str) -> str:
    lines: list[str] = []
    if prerelease:
        lines += [
            "> [!WARNING]",
            f"> **Pre-release build ({tag})**",
            "> This is a pre-release build for early testing and may contain unfinished features or bugs. For daily use, install the latest stable release.",
            "",
        ]
    if kind == "snapshot":
        lines += [
            f"Automatic **English** snapshot built from upstream `master` commit `{sha}`.",
            "",
            "This is an unreleased development build. For stable use, install the latest tagged release.",
            "",
            f"- Upstream commit: https://github.com/799953468/WearBrigde/commit/{sha}",
            "- English fork source: https://github.com/venudinesh/WearBrigde",
            f"- APK asset: `WearBridge-{tag}.apk`",
        ]
    else:
        up_url = (upstream or {}).get("html_url") or f"https://github.com/799953468/WearBrigde/releases/tag/{tag}"
        lines += [
            f"English rebuild of upstream WearBridge release **{tag}** (upstream commit `{sha[:7]}`).",
            "",
            "- Fork source: https://github.com/venudinesh/WearBrigde",
            f"- Upstream release: {up_url}",
            f"- APK asset: `WearBridge-{tag}.apk`",
            "",
            "Built from the English-translated source, signed with the WearBridge English fork signing key, and verified by unit tests before publishing.",
        ]
    return "\n".join(lines) + "\n"


def publish_release(fork_repo: str, tag: str, title: str, notes: str, asset: Path, prerelease: bool, notes_dir: Path) -> None:
    notes_file = notes_dir / f"notes-{re.sub(r'[^A-Za-z0-9._+-]', '_', tag)}.md"
    notes_file.write_text(notes, encoding="utf-8", newline="\n")
    view = run(["gh", "release", "view", tag, "--repo", fork_repo, "--json", "tagName", "--jq", ".tagName"], env=gh_env(), check=False)
    if view.returncode == 0 and view.stdout.strip() == tag:
        log(f"Release {tag} already exists; updating metadata and uploading asset")
        edit = ["gh", "release", "edit", tag, "--repo", fork_repo, "--title", title, "--notes-file", str(notes_file)]
        if prerelease:
            edit.append("--prerelease")
        res = run(edit, env=gh_env(), check=False)
        if res.returncode != 0:
            log("WARNING: gh release edit failed; keeping existing release metadata:\n" + ((res.stdout or "") + (res.stderr or ""))[-1000:])
    else:
        args = [
            "gh", "release", "create", tag, "--repo", fork_repo, "--verify-tag",
            "--title", title, "--notes-file", str(notes_file),
        ]
        if prerelease:
            args += ["--prerelease", "--latest=false"]
        else:
            args += ["--latest"]
        run(args, env=gh_env())
    up = run(["gh", "release", "upload", tag, str(asset), "--repo", fork_repo, "--clobber"], env=gh_env())
    if up.stdout.strip():
        log(up.stdout.strip()[-1000:])
    log(f"Published release {tag} with asset {asset.name} (prerelease={prerelease})")


# ---------------------------------------------------------------------------
# Main orchestration
# ---------------------------------------------------------------------------
def resolve_tag_commit(repo: Path, tag: str) -> str:
    ref = f"refs/upstream-tags/{tag}"
    proc = run(["git", "rev-parse", "--verify", f"{ref}^{{commit}}"], cwd=repo, check=False)
    if proc.returncode != 0:
        raise RuntimeError(f"Upstream tag {tag} not found in {ref}; ensure tags were fetched")
    return proc.stdout.strip()


def ensure_upstream_refs(repo: Path, upstream_url: str) -> None:
    remotes = git(repo, "remote").splitlines()
    if "upstream" not in remotes:
        git(repo, "remote", "add", "upstream", upstream_url)
    else:
        git(repo, "remote", "set-url", "upstream", upstream_url)
    log(f"Fetching upstream {upstream_url} ...")
    git(
        repo,
        "fetch", "--force", "--no-tags", "upstream",
        "+refs/heads/master:refs/remotes/upstream/master",
        "+refs/tags/*:refs/upstream-tags/*",
    )
    git(repo, "worktree", "prune", check=False)


def commit_msg_for_master(upstream_sha: str, tag_bits: list[str]) -> str:
    extra = f" ({', '.join(tag_bits)})" if tag_bits else ""
    return (
        f"English: sync upstream {upstream_sha[:7]}{extra}\n\n"
        "Regenerated from upstream source with English translation, fork URL overrides,\n"
        "localized unit-test expectations and English automation overlay."
    )


def run_automation(args: argparse.Namespace) -> int:
    repo = Path(args.repo_root).resolve()
    work_dir = Path(args.work_dir).resolve()
    work_dir.mkdir(parents=True, exist_ok=True)
    artifact_dir = work_dir / "artifacts"
    report_dir = work_dir / "reports"
    report_dir.mkdir(parents=True, exist_ok=True)
    fork_repo = args.fork_repo or os.environ.get("GITHUB_REPOSITORY") or "venudinesh/WearBrigde"
    upstream_repo = args.upstream_repo
    upstream_url = args.upstream_url or f"https://github.com/{upstream_repo}.git"
    dry_run = bool(args.dry_run)

    env_signing = resolve_signing_requirement(args.allow_debug_signing or dry_run)

    current_branch = run(["git", "rev-parse", "--abbrev-ref", "HEAD"], cwd=repo, check=False).stdout.strip()
    log(f"Automation repo: {repo} (HEAD={current_branch}, fork={fork_repo}, upstream={upstream_repo}, dry_run={dry_run})")

    if args.fetch:
        ensure_upstream_refs(repo, upstream_url)
    else:
        if not git_ok(repo, "rev-parse", "--verify", "refs/remotes/upstream/master"):
            raise RuntimeError("upstream refs missing; run without --no-fetch or fetch refs/remotes/upstream/master + refs/upstream-tags/*")

    upstream_master = git(repo, "rev-parse", "refs/remotes/upstream/master")
    origin_master = git(repo, "rev-parse", "--verify", "refs/remotes/origin/master^{commit}", check=False)
    if not origin_master:
        run(["git", "fetch", "origin", "+refs/heads/master:refs/remotes/origin/master"], cwd=repo, check=False)
        origin_master = git(repo, "rev-parse", "--verify", "refs/remotes/origin/master^{commit}", check=False)
    if not origin_master:
        origin_master = git(repo, "rev-parse", "--verify", "refs/heads/master^{commit}", check=False)
    log(f"upstream/master={upstream_master[:12]} origin/master={origin_master[:12] if origin_master else '(none)'}")

    state = read_state(repo)
    initialized = bool(state.get("initialized"))
    overlay_before = collect_overlay(repo)
    hash_before = overlay_hash(overlay_before)

    releases = fetch_upstream_releases(upstream_repo)
    if not releases:
        raise RuntimeError("No published upstream releases found")
    for r in releases:
        r["upstream_sha"] = resolve_tag_commit(repo, r["tag_name"])
    log(f"Upstream published releases: {len(releases)}; latest={releases[0]['tag_name']} ({releases[0]['upstream_sha'][:7]})")

    mirrored: dict[str, Any] = dict(state.get("mirroredReleases") or {})
    snapshots: dict[str, Any] = dict(state.get("snapshots") or {})
    seen = set(state.get("seenReleases") or [])
    tooling_changed = (not initialized) or (hash_before != state.get("toolingHash")) or bool(args.force)
    upstream_changed = (not initialized) or (upstream_master != state.get("upstreamMasterSha"))

    # ---- choose release targets ----
    new_targets: list[dict[str, Any]] = []
    if not initialized:
        # Bootstrap: mirror the newest upstream release published at the time the fork starts.
        new_targets.append(releases[0])
        if args.bootstrap_latest_stable:
            stable = next((r for r in releases if not r["prerelease"] and not is_prerelease_tag(r["tag_name"])), None)
            if stable and stable["tag_name"] != releases[0]["tag_name"]:
                new_targets.append(stable)
    else:
        for r in releases:
            if r["tag_name"] not in seen:
                new_targets.append(r)

    rebuild_targets: list[dict[str, Any]] = []
    if initialized and tooling_changed:
        # Propagate glossary/tooling fixes to the latest mirrored release (if it exists upstream).
        target_tags = {r["tag_name"] for r in new_targets}
        for r in releases:
            if r["tag_name"] in mirrored and r["tag_name"] not in target_tags:
                rebuild_targets.append(r)
                break

    all_targets: list[dict[str, Any]] = []
    seen_target_tags: set[str] = set()
    for r in [*new_targets, *rebuild_targets]:
        if r["tag_name"] in seen_target_tags:
            continue
        seen_target_tags.add(r["tag_name"])
        all_targets.append(r)
    new_target_tags = {r["tag_name"] for r in new_targets}

    # ---- snapshot decision ----
    covers_master = any(r["upstream_sha"] == upstream_master for r in all_targets)
    snapshot_sha = upstream_master
    existing_snapshot = snapshots.get(upstream_master) or {}
    snapshot_needed = False
    snapshot_tag = ""
    if not covers_master:
        if upstream_changed or bool(args.force):
            snapshot_needed = True
        elif tooling_changed and existing_snapshot:
            snapshot_needed = True
    if snapshot_needed:
        if existing_snapshot.get("tag"):
            snapshot_tag = str(existing_snapshot["tag"])
        else:
            snapshot_tag = snapshot_tag_for(releases, upstream_master)

    # Rebuild existing snapshot when tooling changed and it's still for current master.
    rebuild_snapshot = bool(existing_snapshot and not snapshot_needed and tooling_changed and not covers_master and existing_snapshot.get("upstreamSha") == upstream_master)
    if rebuild_snapshot:
        snapshot_tag = str(existing_snapshot["tag"])

    any_work = (not initialized) or upstream_changed or tooling_changed or bool(all_targets) or snapshot_needed or rebuild_snapshot
    if not any_work:
        log("Everything is up to date; nothing to do.")
        return 0

    log(
        f"Work plan: initialized={initialized} upstream_changed={upstream_changed} tooling_changed={tooling_changed} "
        f"targets={[r['tag_name'] for r in all_targets]} snapshot={snapshot_tag or '-'}"
    )

    master_commit = ""
    worktree_by_sha: dict[str, Path] = {}
    base_shas: list[str] = []
    for sha in [upstream_master, *[r["upstream_sha"] for r in all_targets]]:
        if sha not in base_shas:
            base_shas.append(sha)
    if not base_shas:
        base_shas = [upstream_master]

    # ---- generate translated worktrees ----
    try:
        for sha in base_shas:
            label = "master" if sha == upstream_master else f"rel-{sha[:7]}"
            wt = add_worktree(repo, sha, work_dir / f"wt-{label}")
            copy_overlay_into_worktree(overlay_before, wt)
            translate_worktree(wt, report_dir / f"translation-{label}.txt", machine_translate=not args.no_machine_translate)
            worktree_by_sha[sha] = wt
            log(f"Translated worktree {label} from {sha[:12]}")

        # Merge machine-translation caches from all translations and propagate to every worktree.
        merged_auto_text = merge_auto_glossaries([worktree_by_sha[s] for s in base_shas])
        overlay_final = dict(overlay_before)
        overlay_final[AUTO_GLOSS_REL] = merged_auto_text.encode("utf-8")
        hash_final = overlay_hash(overlay_final)

        # ---- create commits ----
        master_wt = worktree_by_sha[upstream_master]
        master_tree = write_tree_for_worktree(master_wt)
        tag_bits = [r["tag_name"] for r in all_targets if r["upstream_sha"] == upstream_master]
        if origin_master and tree_of(repo, origin_master) == master_tree:
            master_commit = origin_master
            log(f"master tree unchanged; reusing {master_commit[:12]}")
        else:
            master_commit = create_commit(repo, master_tree, origin_master or None, commit_msg_for_master(upstream_master, tag_bits))
            log(f"Created master commit {master_commit[:12]}")

        tag_commits: dict[str, str] = {}
        for r in all_targets:
            tag = r["tag_name"]
            if r["upstream_sha"] == upstream_master:
                tag_commits[tag] = master_commit
                continue
            wt = worktree_by_sha[r["upstream_sha"]]
            tree = write_tree_for_worktree(wt)
            msg = (
                f"English: translate upstream {tag} ({r['upstream_sha'][:7]})\n\n"
                f"Source snapshot for English rebuild of upstream release {tag}."
            )
            # Reuse master commit if the tree matches (e.g. upstream branch same content).
            if tree == master_tree:
                tag_commits[tag] = master_commit
            else:
                commit = create_commit(repo, tree, master_commit, msg)
                tag_commits[tag] = commit
                log(f"Created release commit for {tag}: {commit[:12]}")

        # ---- tests + builds ----
        build_specs: list[dict[str, Any]] = []
        for r in all_targets:
            tag = r["tag_name"]
            is_pre = bool(r["prerelease"]) or is_prerelease_tag(tag)
            build_specs.append({
                "kind": "release",
                "tag": tag,
                "version_name": tag[1:] if tag.startswith("v") else tag,
                "upstream_sha": r["upstream_sha"],
                "commit": tag_commits[tag],
                "prerelease": is_pre,
                "upstream": r,
            })
        if snapshot_needed or rebuild_snapshot:
            is_pre = True
            build_specs.append({
                "kind": "snapshot",
                "tag": snapshot_tag,
                "version_name": snapshot_tag[1:] if snapshot_tag.startswith("v") else snapshot_tag,
                "upstream_sha": upstream_master,
                "commit": master_commit,
                "prerelease": is_pre,
                "upstream": None,
            })

        tested_shas: set[str] = set()
        if not args.skip_tests:
            for spec in build_specs:
                sha = spec["upstream_sha"]
                if sha in tested_shas:
                    continue
                run_unit_tests(worktree_by_sha[sha], env_signing)
                tested_shas.add(sha)
        else:
            log("WARNING: skipping unit tests (--skip-tests)")

        for spec in build_specs:
            wt = worktree_by_sha[spec["upstream_sha"]]
            asset = build_release(
                wt,
                spec["version_name"],
                spec["tag"],
                artifact_dir,
                env_signing,
                verify_signing=not args.skip_signature_check,
            )
            spec["asset"] = asset
            spec["sha256"] = hashlib.sha256(asset.read_bytes()).hexdigest()
            spec["size"] = asset.stat().st_size

        if dry_run:
            log("DRY RUN: skipping git pushes, GitHub releases and state update.")
            for spec in build_specs:
                log(f"  - would publish {spec['kind']} {spec['tag']} ({spec['asset']})")
            if master_commit != origin_master:
                log(f"  - would push master commit {master_commit[:12]}")
            if snapshot_tag:
                log(f"  - snapshot tag {snapshot_tag} -> {master_commit[:12]}")
            return 0

        # ---- push master + tags ----
        if master_commit != origin_master:
            git(repo, "push", "origin", f"{master_commit}:refs/heads/master")
            log(f"Pushed master -> {master_commit[:12]}")
        else:
            log("master already at generated commit; no branch push needed")

        for r in all_targets:
            tag = r["tag_name"]
            commit = tag_commits[tag]
            git(repo, "push", "--force", "origin", f"{commit}:refs/tags/{tag}")
            log(f"Pushed tag {tag} -> {commit[:12]}")

        if snapshot_needed or rebuild_snapshot:
            git(repo, "push", "--force", "origin", f"{master_commit}:refs/tags/{snapshot_tag}")
            log(f"Pushed snapshot tag {snapshot_tag} -> {master_commit[:12]}")

        # ---- publish GitHub releases ----
        for spec in build_specs:
            tag = spec["tag"]
            title = release_title(tag, spec["kind"], spec["prerelease"])
            notes = release_notes(tag, spec["kind"], spec["prerelease"], spec["upstream"], spec["upstream_sha"])
            publish_release(fork_repo, tag, title, notes, spec["asset"], spec["prerelease"], report_dir)

        # ---- update state on the automation branch ----
        new_state = dict(state)
        new_state["version"] = 1
        new_state["initialized"] = True
        new_state["upstreamRepo"] = upstream_repo
        new_state["upstreamMasterSha"] = upstream_master
        new_state["masterCommit"] = master_commit
        new_state["toolingHash"] = hash_final
        new_state["updatedAt"] = dt.datetime.now(dt.timezone.utc).replace(microsecond=0).isoformat()

        mirrored_new = dict(mirrored)
        for spec in build_specs:
            tag = spec["tag"]
            if spec["kind"] == "release":
                mirrored_new[tag] = {
                    "upstreamSha": spec["upstream_sha"],
                    "commit": spec["commit"],
                    "asset": spec["asset"].name,
                    "sha256": spec["sha256"],
                    "size": spec["size"],
                    "prerelease": spec["prerelease"],
                    "mirroredAt": new_state["updatedAt"],
                }
            else:
                snap_new = dict(snapshots)
                snap_new[spec["upstream_sha"]] = {
                    "tag": tag,
                    "upstreamSha": spec["upstream_sha"],
                    "commit": spec["commit"],
                    "asset": spec["asset"].name,
                    "sha256": spec["sha256"],
                    "size": spec["size"],
                    "updatedAt": new_state["updatedAt"],
                }
                new_state["snapshots"] = snap_new
        new_state["mirroredReleases"] = mirrored_new
        if "snapshots" not in new_state:
            new_state["snapshots"] = snapshots
        new_state["seenReleases"] = sorted(seen | {r["tag_name"] for r in releases})

        # Persist merged auto glossary + state on automation branch.
        auto_repo_path = repo / AUTO_GLOSS_REL
        auto_repo_path.parent.mkdir(parents=True, exist_ok=True)
        auto_repo_path.write_text(merged_auto_text, encoding="utf-8", newline="\n")
        write_state(repo, new_state)

        git(repo, "add", STATE_REL, AUTO_GLOSS_REL)
        status = git(repo, "status", "--porcelain", "--", STATE_REL, AUTO_GLOSS_REL)
        if status:
            summary = ", ".join(
                [f"mirror {r['tag_name']}" for r in new_targets]
                + ([f"rebuild {r['tag_name']}" for r in rebuild_targets])
                + ([f"snapshot {snapshot_tag}"] if snapshot_needed or rebuild_snapshot else [])
            ) or "state update"
            git(
                repo,
                "-c", "user.name=WearBridge English Automation",
                "-c", "user.email=actions@users.noreply.github.com",
                "commit", "-m", f"chore: update English sync state ({summary})",
                "--", STATE_REL, AUTO_GLOSS_REL,
            )
            git(repo, "push", "origin", "HEAD:refs/heads/automation")
            log("Pushed state update to automation branch")
        else:
            log("State unchanged; nothing to push to automation branch")
        return 0
    finally:
        if not args.keep_worktrees:
            for wt in list(worktree_by_sha.values()) + []:
                # Leave failed runs' worktrees in place to help debugging when requested; normal cleanup.
                pass


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--repo-root", default=".")
    ap.add_argument("--work-dir", default="")
    ap.add_argument("--fork-repo", default="")
    ap.add_argument("--upstream-repo", default="799953468/WearBrigde")
    ap.add_argument("--upstream-url", default="")
    ap.add_argument("--dry-run", action="store_true", help="Translate/test/build but do not push, publish or update state")
    ap.add_argument("--allow-debug-signing", action="store_true", help="Allow running without signing secrets (debug key)")
    ap.add_argument("--force", action="store_true", help="Force regeneration/rebuild even when state is current")
    ap.add_argument("--no-fetch", action="store_true", help="Do not fetch upstream refs (must already exist)")
    ap.add_argument("--fetch", dest="fetch", action="store_true", default=True)
    ap.add_argument("--no-machine-translate", action="store_true", help="Disable MT fallback for unknown strings")
    ap.add_argument("--skip-tests", action="store_true")
    ap.add_argument("--skip-signature-check", action="store_true")
    ap.add_argument("--bootstrap-latest-stable", dest="bootstrap_latest_stable", action="store_true", default=True)
    ap.add_argument("--no-bootstrap-latest-stable", dest="bootstrap_latest_stable", action="store_false")
    ap.add_argument("--keep-worktrees", action="store_true")
    args = ap.parse_args(argv)
    args.fetch = not args.no_fetch
    if not args.work_dir:
        args.work_dir = os.path.join(os.environ.get("RUNNER_TEMP", os.environ.get("TEMP", "/tmp")), "wearbridge-ci-work")
    try:
        return run_automation(args)
    except Exception:  # noqa: BLE001
        traceback.print_exc()
        return 1


if __name__ == "__main__":
    sys.exit(main())
