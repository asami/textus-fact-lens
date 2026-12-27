# Phase 1 Checklist: FactSpace and FactScene Baseline

status=planned
phase=[Phase 1](phase-1.md)

## Stage Status

- Current status: PLANNED
- Owner: Textus Fact Lens maintainers
- Update rule: Check an item only from the stated accepted specification,
  executable evidence or review evidence.

## P1-A: Specification

- [ ] Every open question in the note is answered, or assigned to a later Phase
  with a reason.
- [ ] Common criteria, version, rebuild, failure and lag behind the IdeaSpace
  specified.
- [ ] Use of Ideas before approval of their meaning specified, with the default and the
  way to select a FactSpace.
- [ ] FactScene parameters, form, limits and term names specified.
- [ ] Disclosure specified for data, derived Facts, unknown results and dynamic
  inference.
- [ ] Shared contracts agree with the accepted CNCF P114-11.
- [ ] The owner accepts the specification before implementation.

## P1-B: CAR Baseline

- [ ] The CML defines only read operations for users, and an internal rebuild
  operation.
- [ ] The project builds, tests and packages with the standard Cozy route.

## P1-C: FactSpace

- [ ] The same snapshot, rules and definitions produce the same Facts.
- [ ] A rule derives a Fact, and its grounds are the rule, its version and the Facts
  used, taken from the Conclusion of the Determination.
- [ ] A derived result is a triple unless the rule declares a Value Object.
- [ ] Data and derived Facts are distinguishable for each attribute.
- [ ] The default FactSpace contains nothing from an Idea whose meaning is not approved. If
  another is configured, its Facts carry the state, and a derived Fact with such a premise
  is not approved.
- [ ] An Idea that fails the common criteria yields neither a Fact nor a
  derivation.
- [ ] A failed build leaves the previous version in use and is reported.
- [ ] No conclusion of generative AI can enter.
- [ ] A missing attribute gives unknown, not a false result.

## P1-D: FactScene

- [ ] Two users receive different FactScenes from one FactSpace version.
- [ ] A user who cannot read a premise receives the same answer as when the Fact
  does not exist.
- [ ] A changed permission takes effect on the next request.
- [ ] The details of a reason reach only a user who can read every Fact used. Another
  user gets no sign of a hidden premise, and logs hold no confidential value.
- [ ] Without an answer about read permission, the Fact is withheld.
- [ ] Inference with a declared condition returns the condition and does not
  change the FactSpace.
- [ ] A RuleSet or condition that is not permitted is refused.
- [ ] MCP publishes only the read operations, and none returns content before
  narrowing.

## P1-E: Joined Route

- [ ] The scenarios pass with the IdeaSpace of SIE, including content derived
  from RDF information.
- [ ] A changed term, Entity, Information record or rule leads to a new
  FactSpace version through a CNCF Job.
- [ ] A FactScene shows when its FactSpace waits for a rebuild.

## P1-F: Closure

- [ ] Executable specifications and CAR validation pass.
- [ ] Notes promoted to design and specification where accepted, and the strategy
  updated.
- [ ] Independent review finds no remaining blocker.
