# Security policy

## Supported versions

Only the latest `main` is supported with fixes.

## Reporting a vulnerability

Please report security issues privately via GitHub Security Advisories
(the repository's **Security** tab → "Report a vulnerability") rather
than opening a public issue.

EdgeMind runs model inference fully on-device; the main attack surface
worth noting is untrusted model files: only load GGUF models from
sources you trust.
