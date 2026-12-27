// Gate statistics for merged pull/merge requests: lane, CI runs, and the checks that failed.
// Called by pipeline/gate-stats.sh:
//   node gate-stats.mjs <github|gitlab> <since YYYY-MM-DD> <table|markdown> <fast label> <middle label>
// Reads through the gh or glab command line, so it uses the login the human already has.
import { execFileSync } from 'node:child_process';

const [platform, since, format, fastLabel, middleLabel] = process.argv.slice(2);
const MAX_REQUESTS = 200;
const SUMMARY_CHECK = 'All checks passed'; // GitHub's summary job fails whenever another one does

// Through bash, so that the command is found the way the shell finds it (also on Windows). The
// arguments travel in the environment: Git Bash rewrites braces and wildcards in the arguments of a
// bash that a Windows program starts.
const run = (...args) => {
  const env = { ...process.env };
  args.forEach((arg, i) => { env[`GATE_STATS_ARG_${i}`] = arg; });
  try {
    return execFileSync('bash', ['-c', `exec ${args.map((_, i) => `"$GATE_STATS_ARG_${i}"`).join(' ')}`], {
      env,
      encoding: 'utf8',
      maxBuffer: 64 * 1024 * 1024,
      stdio: ['ignore', 'pipe', 'pipe'],
    });
  } catch (error) {
    const reason = String(error.stderr ?? error.message).trim().split('\n').pop();
    console.error(`ERROR: '${args.slice(0, 3).join(' ')} ...' failed: ${reason}`);
    console.error(`Is ${args[0]} logged in ('${args[0]} auth status'), and does this folder's origin point at the project?`);
    process.exit(1);
  }
};
const json = (...args) => JSON.parse(run(...args) || 'null');
let truncated = false; // the platform returned as many requests as one call gives: there may be more

const lane = (labels, branch) => {
  if (labels.includes(fastLabel)) return 'fast';
  if (labels.includes(middleLabel)) return 'middle';
  // Opened by a bot, not built in a lane: dependency updates and pipeline updates.
  if (/^(dependabot|renovate|pipeline-update)\//.test(branch)) return 'update';
  return 'full';
};

// Each request: { id, title, lane, runs, failedRuns, cancelledRuns, failed: Map<check, runs> }
function github() {
  const prs = json('gh', 'pr', 'list', '--state', 'merged', '--search', `merged:>=${since}`, '--limit', String(MAX_REQUESTS),
    '--json', 'number,title,labels,headRefName,createdAt,mergedAt');
  if (prs.length === 0) return [];
  truncated = prs.length >= MAX_REQUESTS;
  const repo = json('gh', 'repo', 'view', '--json', 'nameWithOwner').nameWithOwner;
  const oldest = prs.map((p) => p.createdAt).sort()[0];

  // The CI runs of pull requests, newest first, back to when the oldest of these requests was opened.
  const runs = [];
  for (let page = 1; page <= 20; page++) {
    const data = json('gh', 'api', `repos/${repo}/actions/workflows/ci.yml/runs?event=pull_request&per_page=100&page=${page}`);
    const batch = data?.workflow_runs ?? [];
    runs.push(...batch);
    if (batch.length < 100 || batch[batch.length - 1].created_at < oldest) break;
  }

  return prs.map((pr) => {
    const mine = runs.filter((r) => {
      const numbers = (r.pull_requests ?? []).map((p) => p.number);
      if (numbers.length > 0) return numbers.includes(pr.number);
      // A request from a fork carries no number: match its branch while the request was open.
      return r.head_branch === pr.headRefName && r.created_at >= pr.createdAt && r.created_at <= pr.mergedAt;
    });
    const failed = new Map();
    for (const r of mine.filter((r) => r.conclusion === 'failure')) {
      const jobs = json('gh', 'api', `repos/${repo}/actions/runs/${r.id}/jobs?per_page=100`)?.jobs ?? [];
      for (const job of jobs) {
        if (job.conclusion === 'failure' && job.name !== SUMMARY_CHECK) failed.set(job.name, (failed.get(job.name) ?? 0) + 1);
      }
    }
    return {
      id: `#${pr.number}`,
      title: pr.title,
      lane: lane(pr.labels.map((l) => l.name), pr.headRefName),
      runs: mine.length,
      failedRuns: mine.filter((r) => r.conclusion === 'failure').length,
      cancelledRuns: mine.filter((r) => r.conclusion === 'cancelled').length,
      failed,
    };
  });
}

function gitlab() {
  const all = json('glab', 'api',
    `projects/:id/merge_requests?state=merged&updated_after=${since}T00:00:00Z&order_by=updated_at&per_page=100`) ?? [];
  const mrs = all.filter((m) => (m.merged_at ?? '') >= since);
  truncated = all.length >= 100;
  return mrs.map((mr) => {
    const pipelines = json('glab', 'api', `projects/:id/merge_requests/${mr.iid}/pipelines?per_page=100`) ?? [];
    // With merge request pipelines there is one per commit; a branch pipeline would count it twice.
    const ofRequest = pipelines.filter((p) => p.source === 'merge_request_event');
    const mine = ofRequest.length > 0 ? ofRequest : pipelines;
    const failed = new Map();
    for (const p of mine.filter((p) => p.status === 'failed')) {
      const jobs = json('glab', 'api', `projects/:id/pipelines/${p.id}/jobs?scope%5B%5D=failed&per_page=100`) ?? [];
      for (const job of jobs) {
        if (!job.allow_failure) failed.set(job.name, (failed.get(job.name) ?? 0) + 1);
      }
    }
    return {
      id: `!${mr.iid}`,
      title: mr.title,
      lane: lane(mr.labels ?? [], mr.source_branch ?? ''),
      runs: mine.length,
      failedRuns: mine.filter((p) => p.status === 'failed').length,
      cancelledRuns: mine.filter((p) => p.status === 'canceled').length,
      failed,
    };
  });
}

const requests = platform === 'github' ? github() : gitlab();
const host = platform === 'github' ? 'GitHub' : 'GitLab';
const what = platform === 'github' ? 'pull requests' : 'merge requests';
if (requests.length === 0) {
  console.log(`No ${what} merged since ${since}.`);
  process.exit(0);
}

// ---------------------------------------------------------------------------- tables
const short = (s, n) => ([...s].length > n ? [...s].slice(0, n - 1).join('') + '…' : s);
const table = (header, rows) => {
  if (format === 'markdown') {
    const line = (cells) => `| ${cells.map((c) => String(c).replace(/\|/g, '\\|')).join(' | ')} |`;
    return [line(header), line(header.map(() => '---')), ...rows.map(line)].join('\n');
  }
  const width = header.map((h, i) => Math.max([...h].length, ...rows.map((r) => [...String(r[i])].length)));
  const line = (cells) => cells.map((c, i) => String(c) + ' '.repeat(width[i] - [...String(c)].length)).join('  ').trimEnd();
  return [line(header), line(width.map((w) => '-'.repeat(w))), ...rows.map(line)].join('\n');
};
const heading = (text) => (format === 'markdown' ? `\n### ${text}\n` : `\n${text}\n`);

console.log(format === 'markdown'
  ? `## Gate statistics: ${what} merged since ${since} (${host})`
  : `Gate statistics: ${what} merged since ${since} (${host})`);

console.log(heading('Each request'));
console.log(table(
  ['Request', 'Lane', 'CI runs', 'Failed', 'Cancelled', 'Checks that failed'],
  requests.map((r) => [
    `${r.id} ${short(r.title, 48)}`,
    r.lane,
    r.runs,
    r.failedRuns,
    r.cancelledRuns,
    [...r.failed].map(([name, n]) => (n > 1 ? `${name} (${n})` : name)).join(', ') || '-',
  ]),
));

console.log(heading('Per lane'));
const lanes = ['fast', 'middle', 'full', 'update'].filter((l) => requests.some((r) => r.lane === l));
console.log(table(
  ['Lane', 'Requests', 'CI runs per request', 'Requests with a failed run'],
  lanes.map((l) => {
    const rs = requests.filter((r) => r.lane === l);
    const runs = rs.reduce((a, r) => a + r.runs, 0);
    return [l, rs.length, (runs / rs.length).toFixed(1), rs.filter((r) => r.failedRuns > 0).length];
  }),
));

const checks = new Map(); // name -> { runs, requests }
for (const r of requests) {
  for (const [name, n] of r.failed) {
    const c = checks.get(name) ?? { runs: 0, requests: 0 };
    c.runs += n;
    c.requests += 1;
    checks.set(name, c);
  }
}
console.log(heading('Checks that failed most'));
if (checks.size === 0) {
  console.log('No check failed in these requests.');
} else {
  console.log(table(
    ['Check', 'Failed runs', 'Requests'],
    [...checks].sort((a, b) => b[1].runs - a[1].runs || a[0].localeCompare(b[0])).map(([name, c]) => [name, c.runs, c.requests]),
  ));
}

console.log(`
A failed run is a round that had to be fixed and pushed again. For a check that fails often: run
pipeline/check-all.sh --quiet before pushing, or make its rule clearer in AGENTS.md or ai/rules/.
The protected-paths check also fails while a request waits for a human's label: that is the gate
working, not a wasted round. A cancelled run was replaced by a newer commit${platform === 'github' ? ' or a label change' : ''}.`);
if (truncated) console.log(`\nOnly ${requests.length} requests are listed, and there may be more: use --since for a shorter period.`);
