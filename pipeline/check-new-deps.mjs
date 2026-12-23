#!/usr/bin/env node
// Flags npm and Maven dependencies added in a pull request that may be hallucinated or
// typo-squatted ("slopsquatting"): AI models sometimes invent package names, and
// attackers register those names with malware inside.
//
// A new npm dependency fails the check when it:
//   - does not exist on the npm registry, or
//   - was first published less than MIN_AGE_DAYS ago, or
//   - has fewer than MIN_WEEKLY_DOWNLOADS downloads last week, or
//   - comes from git/URL/tarball instead of the registry.
// A new Maven dependency or plugin (groupId:artifactId in a pom.xml, a Gradle build file or a
// Gradle version catalog) fails when it:
//   - does not exist on Maven Central, or
//   - was first published there less than MIN_AGE_DAYS ago.
// Maven Central publishes no download counts, so there is no popularity check for Maven. Gradle
// files are read as text: the "group:artifact[:version]" and "group: …, name: …" notations are
// found, plugins from the plugins { } block are not.
// A human can approve an exception by adding the package name (npm) or groupId:artifactId (Maven)
// to pipeline/dependency-allowlist.txt (a protected path AI agents may not edit).
//
// Usage (normally via pipeline/check-deps.sh): node pipeline/check-new-deps.mjs <base-commit>
// Checks every package.json, pom.xml, build.gradle(.kts) and *.versions.toml tracked by git,
// whatever the repository layout.

import { execFileSync } from "node:child_process";
import { appendFileSync, existsSync, readFileSync } from "node:fs";

const MIN_AGE_DAYS = Number(process.env.MIN_AGE_DAYS ?? 90);
const MIN_WEEKLY_DOWNLOADS = Number(process.env.MIN_WEEKLY_DOWNLOADS ?? 1000);
const ALLOWLIST_FILE = "pipeline/dependency-allowlist.txt";
const REGISTRY = "https://registry.npmjs.org";
const DOWNLOADS_API = "https://api.npmjs.org/downloads/point/last-week";
const MAVEN_CENTRAL = "https://repo1.maven.org/maven2";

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

// ---- Maven ----

function textAtBase(file) {
  try {
    return execFileSync("git", ["show", `${base}:${file}`], { encoding: "utf8", stdio: ["ignore", "pipe", "ignore"] });
  } catch {
    return ""; // the file is new in this PR
  }
}

// What a pom.xml uses (dependencies, plugins, parent, build extensions, annotation processor
// paths) and what it is itself: { uses: Set<"g:a">, own: "g:a" | "" }.
function pomCoordinates(xml) {
  const text = xml.replace(/<!--[\s\S]*?-->/g, "").replace(/<exclusions>[\s\S]*?<\/exclusions>/g, "");
  const props = {};
  for (const block of text.matchAll(/<properties>([\s\S]*?)<\/properties>/g)) {
    for (const m of block[1].matchAll(/<([\w.-]+)>([^<]*)<\/\1>/g)) props[m[1]] = m[2].trim();
  }
  // The first <groupId> or <artifactId> of a block, with ${properties} filled in.
  const value = (m) => (m ? m[1].replace(/\$\{([^}]+)\}/g, (all, key) => props[key] ?? all) : "");
  const groupOf = (block) => value(block.match(/<groupId>\s*([^<]*?)\s*<\/groupId>/));
  const artifactOf = (block) => value(block.match(/<artifactId>\s*([^<]*?)\s*<\/artifactId>/));
  const parent = text.match(/<parent>([\s\S]*?)<\/parent>/)?.[1] ?? "";
  const top = text.replace(
    /<(parent|dependencies|dependencyManagement|build|profiles|reporting|modules|properties)>[\s\S]*?<\/\1>/g,
    "",
  );
  const ownGroup = groupOf(top) || groupOf(parent);
  const ownArtifact = artifactOf(top);

  const uses = new Set();
  const add = (block, defaultGroup) => {
    let group = groupOf(block) || defaultGroup;
    const artifact = artifactOf(block);
    if (/^\$\{(project|pom)\.(parent\.)?groupId\}$/.test(group)) group = ownGroup;
    if (!group || !artifact || group.includes("${") || artifact.includes("${")) return;
    uses.add(`${group}:${artifact}`);
  };
  for (const m of text.matchAll(/<(dependency|path|extension|parent)>([\s\S]*?)<\/\1>/g)) add(m[2], "");
  // A plugin's own coordinates come before its nested blocks; its groupId may be left out.
  const plugins = text.replace(/<(dependencies|configuration|executions)>[\s\S]*?<\/\1>/g, "");
  for (const m of plugins.matchAll(/<plugin>([\s\S]*?)<\/plugin>/g)) add(m[1], "org.apache.maven.plugins");
  return { uses, own: ownGroup && ownArtifact ? `${ownGroup}:${ownArtifact}` : "" };
}

// The "group:artifact[:version]" strings and "group: 'g', name: 'a'" pairs of a Gradle build file
// or version catalog. A two-part string counts only as the argument of a dependency declaration
// (implementation("g:a"), api 'g:a', module = "g:a"), not of dependsOn("app:build") and the like.
function gradleCoordinates(source) {
  const uses = new Set();
  const notDeclarations = /^(dependsOn|finalizedBy|mustRunAfter|shouldRunAfter|task|tasks|include|includeBuild|project|apply|id)$/;
  const text = source.replace(/\/\*[\s\S]*?\*\//g, "");
  for (const raw of text.split(/\r?\n/)) {
    const line = raw.replace(/^\s*(\/\/|#).*/, "");
    if (/\bproject\s*\(/.test(line)) continue;
    for (const m of line.matchAll(/["']([A-Za-z][\w.-]*):([A-Za-z][\w.-]*)(:[\w.+\-\[\](),${}]*)?["']/g)) {
      const before = line.slice(0, m.index);
      const callee = before.match(/([A-Za-z][\w.]*)\s*[(=\s]\s*(?:(?:platform|enforcedPlatform)\s*\(\s*)?$/)?.[1] ?? "";
      if (m[3] || (callee && !notDeclarations.test(callee))) uses.add(`${m[1]}:${m[2]}`);
    }
    for (const m of line.matchAll(/\bgroup\s*[:=]\s*["']([\w.-]+)["']\s*,\s*name\s*[:=]\s*["']([\w.-]+)["']/g)) {
      uses.add(`${m[1]}:${m[2]}`);
    }
  }
  return uses;
}

async function inspectMaven(coordinate) {
  const [group, artifact] = coordinate.split(":");
  const dir = `${MAVEN_CENTRAL}/${group.replace(/\./g, "/")}/${artifact}`;
  try {
    const meta = await fetch(`${dir}/maven-metadata.xml`);
    if (meta.status === 404) {
      return { problems: ["does not exist on Maven Central (a hallucinated name, or an artifact of another repository)"], info: "" };
    }
    if (!meta.ok) return { problems: [`Maven Central returned HTTP ${meta.status}; could not verify`], info: "" };
    // Versions are listed oldest first: the first one's pom shows when the artifact appeared.
    const first = (await meta.text()).match(/<version>([^<]+)<\/version>/)?.[1];
    const pom = first ? await fetch(`${dir}/${first}/${artifact}-${first}.pom`, { method: "HEAD" }) : null;
    const ageDays = Math.floor((Date.now() - Date.parse(pom?.headers.get("last-modified") ?? "")) / 86_400_000);
    if (!Number.isFinite(ageDays)) return { problems: ["no publish date on Maven Central; could not verify age"], info: "" };
    if (ageDays < MIN_AGE_DAYS) {
      return { problems: [`first published ${ageDays} days ago (minimum ${MIN_AGE_DAYS})`], info: `age ${ageDays}d` };
    }
    return { problems: [], info: `age ${ageDays}d` };
  } catch (err) {
    return { problems: [`Maven Central could not be reached (${err.message}); could not verify`], info: "" };
  }
}

// ---- main ----
const tracked = (...patterns) =>
  execFileSync("git", ["ls-files", "--", ...patterns], { encoding: "utf8" })
    .split("\n")
    .filter((f) => f && !f.includes("node_modules/") && existsSync(f));

const pkgFiles = tracked("package.json", "**/package.json");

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

// Maven: what each build file uses now and not at the base. The repository's own modules don't count.
const pomFiles = tracked("pom.xml", "**/pom.xml");
const gradleFiles = tracked("build.gradle", "**/build.gradle", "build.gradle.kts", "**/build.gradle.kts", "*.versions.toml", "**/*.versions.toml");
const ownModules = new Set(pomFiles.map((f) => pomCoordinates(readFileSync(f, "utf8")).own).filter(Boolean));
const mavenAdded = new Map(); // "group:artifact" -> Set of files
const usesOf = (file, text) => (file.endsWith("pom.xml") ? pomCoordinates(text).uses : gradleCoordinates(text));
for (const file of [...pomFiles, ...gradleFiles]) {
  const before = usesOf(file, textAtBase(file));
  for (const coordinate of usesOf(file, readFileSync(file, "utf8"))) {
    if (before.has(coordinate) || ownModules.has(coordinate)) continue;
    if (!mavenAdded.has(coordinate)) mavenAdded.set(coordinate, new Set());
    mavenAdded.get(coordinate).add(file);
  }
}

const mavenRows = [];
for (const [coordinate, files] of mavenAdded) {
  const where = [...files].join(", ");
  if (allowlist.has(coordinate)) {
    mavenRows.push(`| \`${coordinate}\` | ${where} | ✅ allowlisted by a human | |`);
    continue;
  }
  const { problems, info } = await inspectMaven(coordinate);
  if (problems.length) failed = true;
  mavenRows.push(`| \`${coordinate}\` | ${where} | ${problems.length ? `❌ ${problems.join("; ")}` : "✅ ok"} | ${info} |`);
}

const report = [
  "## New npm dependencies",
  "",
  added.size === 0
    ? "No new npm dependencies in this change."
    : ["| Package | Added in | Result | Details |", "|---|---|---|---|", ...rows].join("\n"),
  "",
  "## New Maven dependencies",
  "",
  mavenAdded.size === 0
    ? "No new Maven dependencies in this change."
    : ["| Artifact | Added in | Result | Details |", "|---|---|---|---|", ...mavenRows].join("\n"),
  "",
  failed
    ? `To approve an exception, a human adds the package name (npm) or groupId:artifactId (Maven) to \`${ALLOWLIST_FILE}\` after checking it is the intended one.`
    : "",
].join("\n");

console.log(report);
if (process.env.GITHUB_STEP_SUMMARY) appendFileSync(process.env.GITHUB_STEP_SUMMARY, report + "\n");
if (failed) {
  console.error("::error::One or more new dependencies need a human check (see table above).");
  process.exit(1);
}
