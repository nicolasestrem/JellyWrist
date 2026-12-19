## Summary

<!-- Briefly describe what changed and why. -->

Closes #<!-- issue number, or reference relevant spec / DEC-xxx entry in specs/DECISION_LOG.md -->

## Checklist

- [ ] Linked to an approved issue, specification requirement (`REQ-xxx`), or decision (`DEC-xxx`).
- [ ] `./scripts/check-public-hygiene.sh` passed locally on both staged index and working tree.
- [ ] Diff and commit messages contain **no** real server URLs/domains, LAN/VPN IPs, access tokens, real account names, signing files, or local assistant/agent session artifacts (use `jellyfin.example.com` / RFC 5737 documentation IPs and synthetic identities only).
- [ ] All dependency and plugin versions live exclusively in `gradle/libs.versions.toml` (no hardcoded versions in `build.gradle.kts`).
- [ ] EN (`values/strings.xml`) and FR (`values-fr/strings.xml`) string resources remain in full parity (if UI strings changed).
- [ ] `CHANGELOG.md` updated under `## [Unreleased]` (for substantive user- or developer-facing changes).
- [ ] `./gradlew lintDebug testDebugUnitTest assembleRelease` passed cleanly.
