// Light load test, run against staging after every deploy (pipeline/test-performance.sh).
// Targets come from the design doc's non-functional requirements and live in perf/thresholds.json,
// a protected file: humans change targets, the AI must not loosen them.
// Keep the load small: staging is shared. Real load tests run separately, on purpose.
import http from 'k6/http';
import { check, sleep } from 'k6';

const limits = JSON.parse(open('./thresholds.json'));

export const options = {
  vus: limits.vus,
  duration: limits.duration,
  thresholds: {
    http_req_failed: [`rate<${limits.maxErrorRate}`],
    http_req_duration: [`p(95)<${limits.p95Ms}`, `p(99)<${limits.p99Ms}`],
  },
};

const BASE_URL = __ENV.BASE_URL;

// TODO: list your most important read paths (the ones the cache design protects).
const PATHS = ['/'];

export default function () {
  for (const path of PATHS) {
    const res = http.get(`${BASE_URL}${path}`);
    check(res, { 'status < 400': (r) => r.status < 400 });
  }
  sleep(1);
}
