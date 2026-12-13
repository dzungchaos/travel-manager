// Merges a pipeline file the project may have added to. Used by pipeline/update.sh.
//   node update-merge.mjs blocks|json <old|-> <project> <new> <out>
// <old> is the file in the project's current release ("-" if that release didn't have it).
// Exit 0: merged into <out>. Exit 3: can't merge safely (update.sh writes <file>.pipeline-new).
import { readFileSync, writeFileSync } from "node:fs";

const [mode, oldPath, projectPath, newPath, outPath] = process.argv.slice(2);
const read = (path) => readFileSync(path, "utf8");
const conflict = () => process.exit(3);

// blocks: replace the text between the ai-pipeline markers, keep everything around them.
// Only if the project's blocks are still the ones its release shipped.
const BEGIN = "ai-pipeline:begin";
const END = "ai-pipeline:end";

function splitBlocks(text) {
  const outside = []; // lines outside the blocks; null marks where a block was
  const blocks = [];
  let block = null;
  for (const line of text.split("\n")) {
    if (block) {
      block.push(line);
      if (line.includes(END)) {
        blocks.push(block.join("\n"));
        block = null;
      }
    } else if (line.includes(BEGIN)) {
      block = [line];
      outside.push(null);
    } else {
      outside.push(line);
    }
  }
  return block ? null : { outside, blocks };
}

function mergeBlocks() {
  if (oldPath === "-") conflict();
  const [old, project, next] = [oldPath, projectPath, newPath].map((p) => splitBlocks(read(p)));
  if (!old || !project || !next) conflict();
  const count = project.blocks.length;
  if (count === 0 || old.blocks.length !== count || next.blocks.length !== count) conflict();
  if (project.blocks.some((block, i) => block !== old.blocks[i])) conflict();
  let i = 0;
  return project.outside.map((line) => (line === null ? next.blocks[i++] : line)).join("\n");
}

// json: the new release's entries are the base; the project's additions are kept. Lists get the
// project's extra items; a value the project changed stays; entries the release dropped go.
const isObject = (v) => v !== null && typeof v === "object" && !Array.isArray(v);
const same = (a, b) => JSON.stringify(a) === JSON.stringify(b);

function mergeJson(old, project, next) {
  if (isObject(project) && isObject(next)) {
    const base = isObject(old) ? old : {};
    const out = {};
    for (const key of Object.keys(next)) {
      out[key] = key in project ? mergeJson(base[key], project[key], next[key]) : next[key];
    }
    for (const key of Object.keys(project)) {
      if (key in next) continue;
      if (!(key in base) || !same(project[key], base[key])) out[key] = project[key];
    }
    return out;
  }
  if (Array.isArray(project) && Array.isArray(next)) {
    const known = [...(Array.isArray(old) ? old : []), ...next];
    const added = project.filter((item) => !known.some((k) => same(k, item)));
    return [...next, ...added];
  }
  return old !== undefined && !same(project, old) ? project : next;
}

let merged;
if (mode === "blocks") {
  merged = mergeBlocks();
} else if (mode === "json") {
  let old, project, next;
  try {
    old = oldPath === "-" ? undefined : JSON.parse(read(oldPath));
    project = JSON.parse(read(projectPath));
    next = JSON.parse(read(newPath));
  } catch {
    conflict();
  }
  merged = `${JSON.stringify(mergeJson(old, project, next), null, 2)}\n`;
} else {
  console.error(`update-merge.mjs: unknown mode "${mode}"`);
  process.exit(2);
}
writeFileSync(outPath, merged);
