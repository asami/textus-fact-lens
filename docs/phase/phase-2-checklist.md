# Phase 2 acceptance checklist

[Plan](phase-2.md) · [Roadmap](../../README.md#development-roadmap)

**Drools availability (December 29, 2026).** SimpleModeling reported that
delivery by January 8, 2027 is unconfirmed and the earliest delivery date
is unknown. Start demo preparation with the built-in provider.

- [ ] P02-01 — Exact and alias reads converge on the same confirmed sense. A homonym stays ambiguous. A truncated search yields no negative assertion.

- [ ] P02-02 — Retrieve a recorded definition without rules. Derive a topic selection with the CNCF provider and trace two independent proofs for one claim. Missing support yields no selection.
  - [ ] Start the packaged configuration with the built-in provider alone on
    Java 17. Use it to prepare and rehearse the four-component demo. Record
    the actual provider and results as the baseline for Drools comparison.
  - [ ] Obtain the [CNCF provider handoff](phase-2.md#cncf-provider-handoff).
    Record the CNCF owner, the development branch used by SimpleModeling and
    its source commit, artifact coordinates or location, compatible versions,
    provider component and instance, and the exact Fact Lens assembly binding.
    Record the delivery date when confirmed.
  - [ ] When the artifact arrives, cold-start the packaged configuration on
    Java 17 with the real Drools provider explicitly bound. Check its actual
    identity and class origin. Verify `serviceUnavailable` when the required
    socket cannot resolve it, and check the diagnostic for a package load failure.
  - [ ] Run the topic rule and publication cutoff with identical typed inputs
    and approved rule revisions through both providers. Compare scoped claims
    and each derivation's complete set of premise IDs, regardless of firing
    order. Include 1944, 1945, a missing year and a year from a different edition.
  - [ ] Verify that two independent grounds have distinct output IDs and
    resolve to the correct source revisions and passages. Verify structured
    inference failures for an unsupported expression and a rule-version mismatch.

- [ ] P02-03 — Replace a BoK generation, withdraw a mapping and rebuild twice. Obsolete proofs disappear, independent support survives and repeated builds agree.
  - [ ] In one real Drools session, start with public and restricted support
    for the same claim. Withdraw the public support and verify that only the
    authorized auditor still sees the claim and its remaining proof. Correct
    the final premise and verify retraction for both readers. Compare every
    state with fresh built-in inference.
  - [ ] Dispose of the Drools session. Restart and rebuild from current source
    revisions. Verify that obsolete conclusions and proofs stay absent and
    that a failed refresh with a known source change withholds affected claims.

- [ ] Record focused checks, integrated results, actual dependency versions and the closure decision. Identify fixture-only results explicitly.
- [ ] Link the [January 15 engine decision](nict-demo-2027-01-22.md#january-15-engine-decision)
  and the evidence used for it. Use the prepared built-in configuration
  if any required Drools evidence is missing or any check fails. Keep
  outstanding Drools qualification items open in Phase 2.
