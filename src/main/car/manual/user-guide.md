# Read a publication selection

Use a CNCF assembly that loads Fact Lens, Textus BoK, Semantic Integration
Engine (SIE) and Knowledge Workbench. The assembly needs a BoK definition
for tides, indexed chapter evidence in SIE, and at least one readable source
for the edition's publication year. Workbench colophon references must be
configured for the current SIE generation. The host must give the reader
`fact-lens.nict.colophon.read` only when Workbench also permits the reader
to read the bound Information records. For a reader with that capability,
a missing, stale or denied Workbench binding fails the request. When the host enables
`textus.fact-lens.nict.public-year-evidence`, readers can also use the public
bibliography indexed in the SIE dataset.

The ingress must dispatch component operations with the authenticated reader's
execution context. The default HTTP `/mcp` in CNCF 0.5.12 does not forward
that context to tool calls. The NICT rehearsal supplies a local authenticated
HTTP ingress for these checks. Hosts can also invoke the component operations
directly using an authenticated execution context.

1. As an authenticated reader, call `FactScene.searchFacts` with
   `{"concept":"潮汐"}`.
2. Take the returned `id` and `revision` from one item. Pass both to
   `FactScene.getFact` to read the selection and to `FactScene.explainFact`
   to see what supports it.
3. If a source changes or a lookup returns `not-found`, run the search
   again to get the current set of visible editions.

For details about the fields and the conditions for selection, see the
[reference manual](index.md).
