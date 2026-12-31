# Phase 5 acceptance checklist

[Plan](phase-5.md) · [Roadmap](../../README.md#development-roadmap)

Track the [January demo subset](nict-demo-2027-01-22.md) separately.
Passing the demo leaves wider regression and closure checks open.

- [ ] P05-01 — Read an approved Information revision via SIE and reconcile its source. A draft is excluded. A Workbench outage leaves BoK reads usable and makes dependent results explicitly incomplete or unavailable.
- [ ] P05-02 — Verify 1920 and 1944 qualify, 1945 and 1950 do not, a missing year stays unknown and malformed input produces a diagnostic. Reject a homonym or a year borrowed from the reprint. Retain two paths to one original record without double counting.
  - [ ] Repeat with Drools and the built-in engine. Verify equivalent visible proofs and withdrawal after the 1920 to 1950 correction through MCP.
- [ ] P05-03 — Run the authenticated three-read scenario. Correct 1920 to 1950, remove the type entailment and revoke access in separate runs. Verify obsolete conclusions disappear and private support stays hidden after restart. Repeat the BoK-only regression.
  - [ ] Verify concept → Information → edition links and distinguish stored relations, RDF entailments and rule decisions. Show direct SIE search and entity context cannot disclose restricted passages or metadata. Record and retest owner-specific gaps.
- [ ] Record actual versions, query results, source references, coverage gaps, integration checks and the architecture review decision.
