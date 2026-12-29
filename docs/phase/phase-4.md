# Phase 4: Read-only MCP and pilot acceptance

## Stage Status

- Status: `PLANNED`
- Entry: Complete [Phase 3](phase-3.md) and carry forward its examples and open dependencies.
- Acceptance: [Phase 4 checklist](phase-4-checklist.md)

## Objective

Demonstrate the packaged CAR with an actual SIE connection, CNCF inference and an authenticated MCP client.

## Steps

### P04-01 — Publish the read contract

Expose typed CNCF operations through /mcp. searchFacts takes purpose, concept, filters, limit and optional cursor and returns visible Fact IDs, revisions and summaries. getFact takes purpose, ID and revision and returns the scoped claim, origin and verification details. explainFact accepts the same selector and a bounded depth and returns permitted inputs, rule or definition versions and source passages. Mark depth truncation only within the visible proof.

### P04-02 — Run the research scenario

Run packaged BoK, SIE and Fact Lens together without Workbench. Use an
authenticated MCP client to find a real term, retrieve the selected sense
and trace its definition to a source. Compare with direct BoK results for
the same generation. Explain a topic selection through CNCF separately.
Repeat after a BoK update and a permission change. Run the restricted
contract cases through all three reads. Record the reusable query, evidence
and authorization contracts and the boundary responsible for each mismatch.

### P04-03 — Qualify the candidate

Repeat the correction and revocation cases across a restart. Simulate unavailable SIE and failed inference. Return an explicit unavailable or incomplete result when warranted. Record snapshot size, build duration, query latency and explanation size. Run the full test suite on the integrated candidate and independently review disclosure and provenance.

## Closure

Run focused checks for each step and the integrated suite at phase close.
Record the candidate, observed results and unresolved issues against the
checklist. Publication requires a separate release decision.
