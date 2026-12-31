# Fact Lens Drools Provider prototype

This Java 17 experiment uses CNCF 0.5.11 and Drools 10.1.0. The provider CAR
contains the Drools libraries and the trusted rule for
`nict-publication-survey@1`. Fact Lens requests the CNCF
`InferenceEngine` service. Its regular assembly resolves the built-in
implementation. The prototype launcher adds this provider CAR and the
following binding to a fresh, separate assembly.

```yaml
spi:
  bindings:
    - socket: {component: org.simplemodeling.textus.FactLens, contract: inference-engine, required: true}
      provider: {component: org.simplemodeling.textus.FactLensDroolsPrototype, instance: default}
      selection: {engine: drools}
```

The adapter accepts the specific typed derivation for the publication
survey. Drools evaluates its chapter and year premises. The adapter uses
the fact IDs emitted in the match to construct the CNCF derivation and
explanation. Fact Lens resolves those IDs to the chapter and the permitted
Workbench record, revision and passage. Each call evaluates the current
snapshot in a fresh session and disposes the session before returning.
The provider uses its CAR classloader during KIE compilation and session
execution, then restores the calling thread's classloader.

The [prototype launcher](run-http-demo.sh) takes the same arguments as the
[built-in rehearsal launcher](../nict/run-http-demo.sh), with the prototype
CAR as its final argument. Compile the launcher class
`DroolsProviderDemo.scala` alongside the three Scala rehearsal files.
The harness checks the actual SPI binding on startup, the 1920 edition
and proof via MCP, and withdrawal after the correction and after restart.

## Same-session support withdrawal

Pass `--support-changes` after the prototype CAR to start an independent
rehearsal assembly with `selection: {engine: drools, mode: support-rehearsal}`.
It permits the fixture auditor and edition B in the stateful provider. The
ordinary binding continues to evaluate each snapshot in a fresh session.

Fact Lens submits publication survey rule version 2 and the current chapter
and year facts through the same `InferenceEngine.infer` request type.
Workbench supplies separate colophon and library-entry records. The provider
reconciles each snapshot with the existing Drools fact handles. The second
source is withdrawn from the active inputs while its Workbench record remains
available to the owner. The corrected record replaces the year on the same
remaining fact handle.

The DRL logically inserts one B selection with a support for each matching
year source, and a distinct proof for each source. The rehearsal checks
`searchFacts`, `getFact` and `explainFact` with two supports, then with one,
then with the final 1950 correction. The provider logs its session identity,
fact changes and active counts, and the launcher disposes the session before
closing the CNCF subsystem.

## Public and restricted support

Use `--reader-visibility` to bind `visibility-rehearsal` in its own
fixture. The initial SIE generation includes a public library record for B.
Workbench holds the auditor's separate colophon and its later correction.
Fact Lens builds the inference inputs from the current public generation and
reads the Workbench colophon only for a reader with the relevant capability.
The provider holds one Drools session per fixture reader.

Before withdrawal the auditor sees both supports and the public reader sees
only the library record. Removing the public SIE record leaves just the
auditor's selection. A correction of the Workbench colophon to 1950 removes
that selection and proof. The HTTP checks include known-ID reads and scan
the public reader's complete responses for restricted evidence.

## Revoke colophon access while running

Pass `--revoke-colophon-access` to use the same visibility fixture. After the
public bibliography is withdrawn, the auditor first reads B and its 1920
colophon. The fixture removes the auditor's `fact-lens.nict.colophon.read`
capability in the live authentication provider. The same client and token
then replay the known Fact ID through HTTP. The existing Drools session
receives the newly visible snapshot and retracts the private premise.
The test checks both previous Fact revisions, the empty search, and the
unchanged SIE generation and Workbench colophon.

Use `--restore-colophon-access` to continue through restoration within the
same listener, token and Drools session. The auditor again receives B
and exactly one active support from Workbench. The old public-support
revision still returns `not-found`. The public reader continues to see
empty search and `not-found` detail and explanation, including for the
current Fact revision. The fixture verifies the same persisted colophon and
chapter-only SIE generation before and after restoration.

Use `--correct-colophon-while-revoked` to admit the 1950 correction and
advance the chapter-only SIE generation before returning the auditor's
capability. After restoration the same token has empty search and
`not-found` detail and explanation for both earlier Fact revisions and
the current revision. The existing Drools session reads the updated
premise and derives zero selections and zero supports.

## Restart with public support withdrawn

[run-visibility-restarts.sh](run-visibility-restarts.sh) takes the same
working directory, Java executable, classpath file, compiled harness and
CAR paths as the prototype launcher. Compile `DroolsVisibilityRestartDemo.scala`
with the rehearsal sources. The script runs three JVMs in order. It closes
HTTP, the reader-specific Drools sessions and CNCF before each restart.

The fixture records the active source generation and Information reference
on disk. Each restart opens the same Workbench SQLite database, verifies
that Information revision and rebuilds the in-memory SIE index from the
saved fixture generation. Fact Lens infers from those inputs on the new
HTTP endpoint. After public withdrawal the auditor still receives B and
its colophon. After the 1950 correction both readers see empty search and
`not-found` detail and explanation for old and current Fact revisions.

Pass `--correction-while-revoked` as the first launcher argument to run
the two-process correction and restoration check. The first JVM removes
public support, revokes the auditor's capability and admits the 1950
correction. The fixture saves that generation and the revoked capability
state. The second JVM restores both, then regrants the capability to the
same reader. It uses the restarted reader's token for checks before and
after regrant. Search stays empty and known-ID detail and explanation stay
`not-found`; the auditor's new Drools session sees the corrected year with
zero selections and zero supports.

Use `--recorrect-after-restoration` to continue in the second JVM. The
fixture admits a new 1920 colophon in Workbench with a new Information ID
and publishes SIE generation 4 with public bibliography still absent.
The auditor's restored session selects `B:selected` at Fact revision 4,
with the new colophon as its only year support. Both detail and explanation
return `not-found` for revisions 1 through 3, and the public reader still
has no selection or proof.

Use `--restore-recorrected` to start a fresh JVM from the saved generation
4 fixture. Prepare a working copy of `active-scene.json`, `workbench.db`
and `bok/` from the completed run. Copy its
`after-revoked-restart-process.json` to `before-recorrected-restart-process.json`
in the working copy as the previous process record. The launcher restores
the saved auditor capability, reopens the colophon and rebuilds the public
index. It issues fresh fixture tokens for the same two reader identities
and repeats the latest and stale-revision HTTP checks.

Use `--restore-public-bibliography` with a fresh working copy from the
completed generation 4 restart. Copy that run's `server-process.json` to
`before-recorrected-restart-process.json`. After verifying generation 4, the
launcher restores the public bibliography in SIE generation 5 using the same
HTTP listener and the same recorrected Workbench colophon. Both readers find
B at 1920 and Fact revision 5. The auditor's explanation includes both year
sources, and the public reader's explanation includes only the bibliography.
Both readers receive `not-found` from detail and explanation for revisions 1
through 4. The working copy records generation 5 on success.

Use `--restart-with-public-bibliography` with a fresh working copy of the
saved generation 5 fixture (`active-scene.json`, `workbench.db`, `bok/`).
Copy the generation 5 run's `server-process.json` to
`before-public-bibliography-restart-process.json` in the copy. The new JVM
rebuilds SIE directly at generation 5 with the public bibliography present,
reopens the same Workbench colophon and repeats the two-reader HTTP checks
for the current selection and revisions 1 through 4.

Use `--revoke-colophon-with-public-bibliography` with the same preparation
from a completed generation 5 run whose auditor can read the colophon.
After the baseline checks, the fixture revokes that capability on the
running listener and reuses the original clients and tokens. Both readers
still see `B:selected` at revision 5, with the public bibliography as the
only year support. Details and explanations for revisions 1–4 remain
`not-found` for both readers. The working copy saves the revoked capability.
