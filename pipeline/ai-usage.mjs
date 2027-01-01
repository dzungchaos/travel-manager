// Summarizes `ccusage claude session --json` for one repository: per session and per model.
// Called by pipeline/ai-usage.sh:  node ai-usage.mjs <ccusage.json> <repo-root> <since> <table|markdown>
import { readFileSync } from 'node:fs';

const [jsonFile, root, since, format] = process.argv.slice(2);
const data = JSON.parse(readFileSync(jsonFile, 'utf8'));

// Claude Code names each project's log folder after its path, with separators replaced by "-".
// Compare both sides in that form: the repo folder itself, or any folder inside it (.worktrees/).
const norm = (s) => s.replace(/[^A-Za-z0-9]/g, '-').toLowerCase();
const rootKey = norm(root);
const sessions = (data.sessions ?? []).filter((s) => {
  const key = norm(s.projectPath ?? '');
  return key === rootKey || key.startsWith(rootKey + '-');
});

const shortModel = (m) => (m.match(/opus|sonnet|haiku/i)?.[0] ?? m).toLowerCase();
const folder = (s) => {
  const rest = norm(s.projectPath).slice(rootKey.length).replace(/^-+/, '');
  return rest === '' ? '(repo)' : rest.replace(/^worktrees-/, 'worktree: ');
};
const tokens = (n) => (n >= 1e6 ? `${(n / 1e6).toFixed(1)}M` : n >= 1e3 ? `${Math.round(n / 1e3)}k` : String(n));
const usd = (n) => `$${n.toFixed(2)}`;

const byModel = new Map();
for (const s of sessions) {
  for (const b of s.modelBreakdowns ?? []) {
    const m = byModel.get(shortModel(b.modelName)) ?? { input: 0, output: 0, cacheWrite: 0, cacheRead: 0, cost: 0 };
    m.input += b.inputTokens ?? 0;
    m.output += b.outputTokens ?? 0;
    m.cacheWrite += b.cacheCreationTokens ?? 0;
    m.cacheRead += b.cacheReadTokens ?? 0;
    m.cost += b.cost ?? 0;
    byModel.set(shortModel(b.modelName), m);
  }
}
const total = [...byModel.values()].reduce((a, m) => a + m.cost, 0);

const sessionRows = sessions
  .sort((a, b) => String(a.firstActivity).localeCompare(String(b.firstActivity)))
  .map((s) => [
    String(s.firstActivity ?? '').slice(0, 16).replace('T', ' '),
    folder(s),
    [...new Set((s.modelsUsed ?? []).map(shortModel))].join(', '),
    tokens(s.totalTokens ?? 0),
    usd(s.totalCost ?? 0),
  ]);
const modelRows = [...byModel.entries()]
  .sort((a, b) => b[1].cost - a[1].cost)
  .map(([name, m]) => [
    name,
    tokens(m.input + m.cacheWrite + m.cacheRead),
    tokens(m.output),
    usd(m.cost),
    total > 0 ? `${Math.round((m.cost / total) * 100)}%` : '-',
  ]);

function print(title, head, rows) {
  if (format === 'markdown') {
    console.log(`**${title}**\n`);
    console.log(`| ${head.join(' | ')} |\n|${head.map(() => '---').join('|')}|`);
    for (const r of rows) console.log(`| ${r.join(' | ')} |`);
    console.log('');
    return;
  }
  const widths = head.map((h, i) => Math.max(h.length, ...rows.map((r) => r[i].length)));
  const line = (r) => '  ' + r.map((c, i) => c.padEnd(widths[i])).join('  ');
  console.log(`\n${title}`);
  console.log(line(head));
  for (const r of rows) console.log(line(r));
}

if (sessions.length === 0) {
  console.log(`No Claude Code sessions for ${root} since ${since}.`);
  console.log('Claude Code files a session under the folder it was started in. For work on this repository');
  console.log('from another folder, name that folder: bash pipeline/ai-usage.sh --folder <folder>');
  process.exit(0);
}
print(`AI usage since ${since}: ${sessions.length} session(s), ${usd(total)} estimated`, ['Started (UTC)', 'Folder', 'Models', 'Tokens', 'Cost'], sessionRows);
print('By model', ['Model', 'Tokens in', 'Tokens out', 'Cost', 'Share'], modelRows);
console.log(
  format === 'markdown'
    ? '_Estimated at API list prices (ccusage). Tokens in include cache reads and writes._'
    : '\n  Estimated at API list prices (ccusage). Tokens in include cache reads and writes.',
);
