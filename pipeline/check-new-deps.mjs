#!/usr/bin/env node
// Flags npm dependencies added in a pull request that may be hallucinated or
// typo-squatted ("slopsquatting"): AI models sometimes invent package names, and
// attackers register those names with malware inside.
//
// A new dependency fails the check when it:
//   - does not exist on the npm registry, or
//   - was first published less than MIN_AGE_DAYS ago, or
//   - has fewer than MIN_WEEKLY_DOWNLOADS downloads last week, or
//   - comes from git/URL/tarball instead of the registry.
// A human can approve an exception by adding the package name to
// pipeline/dependency-allowlist.txt (a protected path AI agents may not edit).
//
// Usage (normally via pipeline/check-deps.sh): node pipeline/check-new-deps.mjs <base-commit>
// Checks every package.json tracked by git, whatever the repository layout.

import { execFileSync } from "node:child_process";
import { appendFileSync, existsSync, readFileSync } from "node:fs";

const MIN_AGE_DAYS = Number(process.env.MIN_AGE_DAYS ?? 90);
const MIN_WEEKLY_DOWNLOADS = Number(process.env.MIN_WEEKLY_DOWNLOADS ?? 1000);
const ALLOWLIST_FILE = "pipeline/dependency-allowlist.txt";
const REGISTRY = "https://registry.npmjs.org";
const DOWNLOADS_API = "https://api.npmjs.org/downloads/point/last-week";

const base = process.argv[2];
if (!base) {
  console.error("Usage: check-new-deps.mjs <base-ref>");
  process.exit(2);
}

const allowlist = new Set(
  existsSync(ALLOWLIST_FILE)
    ? readFileSync(ALLOWLIST_FILE, "utf8")
        .split(/\r?\n/)
        .map((line) => line.replace(/#.*/, "").trim())
        .filter(Boolean)
    : [],
);

function allDeps(pkgJsonText) {
  const pkg = JSON.parse(pkgJsonText);
  return {
    ...pkg.peerDependencies,
    ...pkg.optionalDependencies,
    ...pkg.devDependencies,
    ...pkg.dependencies,
  };
}

function depsAtBase(file) {
  try {
    const text = execFileSync("git", ["show", `${base}:${file}`], {
      encoding: "utf8",
      stdio: ["ignore", "pipe", "ignore"],
    });
    return allDeps(text);
  } catch {
    return {}; // file is new in this PR, so every dependency in it is new
  }
}

// npm aliases look like "npm:real-name@^1.2.3": check the real package.
function registryName(name, spec) {
  if (typeof spec === "string" && spec.startsWith("npm:")) {
    const rest = spec.slice(4);
    const at = rest.lastIndexOf("@");
    return at > 0 ? rest.slice(0, at) : rest;
  }
  return name;
}

function isLocal(spec) {
  return /^(file:|link:|workspace:|portal:)/.test(spec);
}

function isNonRegistry(spec) {
  return /^(git\+|git:|github:|gitlab:|bitbucket:|https?:)/.test(spec) || /^[\w.-]+\/[\w.-]+(#.*)?$/.test(spec);
}

async function fetchJson(url) {
  const res = await fetch(url, { headers: { accept: "application/json" } });
  if (res.status === 404) return { status: 404 };
  if (!res.ok) return { status: res.status };
  return { status: 200, body: await res.json() };
}

async function inspect(name) {
  const problems = [];
  const warnings = [];
  const encoded = name.replace("/", "%2F");

  const meta = await fetchJson(`${REGISTRY}/${encoded}`);
  if (meta.status === 404) {
    return { problems: ["does not exist on npm (possible hallucinated name)"], warnings, info: "" };
  }
  if (meta.status !== 200) {
    return { problems: [`npm registry returned HTTP ${meta.status}; could not verify`], warnings, info: "" };
  }

  const created = new Date(meta.body.time?.created);
  const ageDays = Math.floor((Date.now() - created.getTime()) / 86_400_000);
  if (!Number.isFinite(ageDays)) {
    problems.push("no publish date on the registry; could not verify age");
  } else if (ageDays < MIN_AGE_DAYS) {
    problems.push(`first published ${ageDays} days ago (minimum ${MIN_AGE_DAYS})`);
  }

  const latest = meta.body["dist-tags"]?.latest;
  if (latest && meta.body.versions?.[latest]?.deprecated) {
    warnings.push(`latest version ${latest} is deprecated`);
  }

  let weekly = "unknown";
  try {
    const dl = await fetchJson(`${DOWNLOADS_API}/${name}`);
    if (dl.status === 200 && typeof dl.body.downloads === "number") {
      weekly = dl.body.downloads;
      if (weekly < MIN_WEEKLY_DOWNLOADS) {
        problems.push(`${weekly} downloads last week (minimum ${MIN_WEEKLY_DOWNLOADS})`);
      }
    } else {
      warnings.push(`download stats unavailable (HTTP ${dl.status})`);
    }
  } catch (err) {
    warnings.push(`download stats unavailable (${err.message})`);
  }

  return { problems, warnings, info: `age ${ageDays}d, ${weekly} weekly downloads` };
}

// ---- main ----
const pkgFiles = execFileSync("git", ["ls-files", "--", "package.json", "**/package.json"], { encoding: "utf8" })
  .split("\n")
  .filter((f) => f && !f.includes("node_modules/") && existsSync(f));

const added = new Map(); // registry name -> { files:Set, spec }
for (const file of pkgFiles) {
  const now = allDeps(readFileSync(file, "utf8"));
  const before = depsAtBase(file);
  for (const [name, spec] of Object.entries(now)) {
    if (name in before) continue;
    if (isLocal(spec)) continue;
    const real = registryName(name, spec);
    if (!added.has(real)) added.set(real, { files: new Set(), spec });
    added.get(real).files.add(file);
  }
}

const rows = [];
let failed = false;

for (const [name, { files, spec }] of added) {
  const where = [...files].join(", ");
  if (allowlist.has(name)) {
    rows.push(`| \`${name}\` | ${where} | ✅ allowlisted by a human | |`);
    continue;
  }
  if (isNonRegistry(spec)) {
    failed = true;
    rows.push(`| \`${name}\` | ${where} | ❌ installed from \`${spec}\`, not the npm registry | |`);
    continue;
  }
  const { problems, warnings, info } = await inspect(name);
  if (problems.length) failed = true;
  const status = problems.length ? `❌ ${problems.join("; ")}` : "✅ ok";
  rows.push(`| \`${name}\` | ${where} | ${status} | ${[info, ...warnings].filter(Boolean).join("; ")} |`);
}

const report = [
  "## New npm dependencies",
  "",
  added.size === 0
    ? "No new npm dependencies in this change."
    : ["| Package | Added in | Result | Details |", "|---|---|---|---|", ...rows].join("\n"),
  "",
  failed
    ? `To approve an exception, a human adds the package name to \`${ALLOWLIST_FILE}\` after checking it is the intended package.`
    : "",
].join("\n");

console.log(report);
if (process.env.GITHUB_STEP_SUMMARY) appendFileSync(process.env.GITHUB_STEP_SUMMARY, report + "\n");
if (failed) {
  console.error("::error::One or more new dependencies need a human check (see table above).");
  process.exit(1);
}
