# Textus Fact Lens reference

`org.simplemodeling.textus.FactLens` provides read-only, authenticated
`FactScene` operations. This release supports the tides publication survey.
An edition qualifies when it contains a chapter about tides and visible
evidence places its publication before 1945.

For MCP, the host must forward the authenticated reader's execution context.
See [ingress requirements](user-guide.md#read-a-publication-selection).

| Operation | Input | Successful result |
| --- | --- | --- |
| `searchFacts` | `concept` (string, `潮汐`) | `items`, an array of visible edition selections |
| `getFact` | `id`, `revision` (strings) | A selection with `id`, `revision`, `edition_id` and numeric `publication_year` |
| `explainFact` | `id`, `revision` (strings) | Selection identity, `concept_id`, `rule`, `rule_version` and `premises` |

Each premise identifies the source through `fact_id`, `record_id`, numeric
`revision` and `passage`. Rule version `2` also returns `supports`, an array
of independent premise groups. These groups can share a chapter premise.

An unsupported concept or a search without visible results returns
`{"items":[]}`. The same lookup result `{"status":"not-found"}` covers an
unknown, obsolete or inaccessible selection. A Fact revision identifies the
current SIE generation. Its individual premise revisions identify their own
source records. Access changes can change the premises visible at the same
Fact revision.

The lookup miss applies when the selection is absent from the reader's
computed scene. A failure to load a configured source is an operation error.

See the [user guide](user-guide.md) for the read sequence and requirements.
