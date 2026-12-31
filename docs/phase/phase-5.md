# Phase 5: Add Workbench Information

## Stage Status

- Status: `PLANNED`
- Entry: Start P05-01 alongside P01-02 for the [NICT demo](nict-demo-2027-01-22.md).
  Integrate the two source paths as soon as each works. Require the
  [three-component regression](phase-4.md) for full Phase 5 closure.
- Acceptance: [Phase 5 checklist](phase-5-checklist.md)

## Objective

Extend the proven retrieval path with approved, versioned Information
from Textus Knowledge Workbench. Keep the three existing MCP operations.

## Steps

### P05-01 — Connect the second source

Have Workbench publish a bounded selection of approved Information to SIE.
Verify the supported handoff and source readback first. Identify the owner
of any missing operation. Capture the Information revision, source passage,
edition, access policy and BoK concept reference. Exclude draft Candidates.
Keep the BoK-only query available when Workbench is offline.

### P05-02 — Join by concept and edition

Use the fictional 海辺の記録. Resolve 潮汐 to the selected BoK sense, find
the matching chapter through SIE and follow its link to edition B. Require
the year from that edition's colophon. Keep the reprint distinct. Compare
direct assertions with RDF evidence sharing the same source. Use a
versioned Book to Publication entailment from SIE and apply the survey
rule for publication before 1945 through CNCF.

Run the same survey with the Phase 2 Drools provider and the built-in
reference. Compare the selected editions and the grounds visible to
each reader before and after correction.

### P05-03 — Qualify the extended architecture

Trace searchFacts → getFact → explainFact to the approved record, exact
passage, term and applicable rule. Repeat after a correction, withdrawal,
permission change and restart. Replay Phase 4 with both sources installed.
Document common retrieval requirements and source-specific differences.
Trace one BoK concept through a chapter assertion to its edition Entity.
Compare generic SIE discovery, scoped dataset reads and Workbench readback.
Record where each identity, link, permission and revision was established.
Run direct SIE and Fact Lens reads under both user contexts. Send gaps to
the owners in the [architecture journal](../journal/fact-lens-pilot.md#target-ideaspace-and-owner-handoffs)
and repeat the failing query after integration.

## Closure

Run focused checks for changed integrations and the full integrated suite.
Require actual CAR-to-CAR evidence for both source paths and review the
cross-source permission boundary before recommending wider adoption.
