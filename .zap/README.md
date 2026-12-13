# ZAP rule overrides (optional)

`pipeline/scan-dast.sh` uses `.zap/rules.tsv` if it exists. Each line is a ZAP rule id, a tab, and
`FAIL`, `WARN` or `IGNORE`, for example:

    10021	FAIL	(X-Content-Type-Options Header Missing)
    10038	FAIL	(Content Security Policy Header Not Set)

Rules set to FAIL break the staging pipeline; everything else is a warning in `zap/zap-report.html`.
Take rule ids from that report. This folder is protected: changes need a human-approved PR/MR.
