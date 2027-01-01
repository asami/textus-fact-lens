package org.simplemodeling.textus.factlens

import org.goldenport.cncf.context.ExecutionContext
import org.goldenport.cncf.rule.*
import org.goldenport.cncf.spi.{SpiContract, SpiSelection}
import org.goldenport.cncf.spi.rule.engine.{BuiltinInferenceEngineProvider, InferenceEngine, RuleInferenceRequest}

object PublicationSurvey {
  final case class SourceFact(fact: Fact, recordId: String, revision: Long, passage: String)
  final case class Edition(id: String, chapter: SourceFact, year: Option[SourceFact])
  final case class Selection(
    editionId: String,
    factId: FactId,
    ruleId: RuleId,
    ruleVersion: RuleSetVersion,
    supports: Vector[Vector[SourceFact]]
  ) {
    def premises: Vector[SourceFact] = supports.flatten.distinct
  }

  private val _rule_id = RuleId("edition-before-1945")
  private def _rules(version: String): RuleSet = RuleSet.createC(
    RuleSetIdentity(RuleSetId("nict-publication-survey"), RuleSetVersion(version)),
    Vector(Rule(_rule_id, RuleFamily.Derivation))
  ).TAKE
  private val _rule_set = _rules("1")
  private val _independent_rule_set = _rules("2")

  def builtIn(using ExecutionContext): InferenceEngine =
    BuiltinInferenceEngineProvider().provide(
      SpiContract(InferenceEngine.contractname, classOf[InferenceEngine]), SpiSelection()
    ).TAKE

  def infer(engine: InferenceEngine, edition: Edition)(using ExecutionContext): Option[Selection] =
    _infer(engine, edition, _rule_set, _year_before_cutoff(FactId(s"${edition.id}:year")), None)

  def inferWithIndependentYear(engine: InferenceEngine, edition: Edition, independent: Option[SourceFact],
      separateDerivations: Boolean)(using ExecutionContext): Option[Selection] = {
    if (separateDerivations) {
      // The built-in evaluator requires every referenced fact and returns one proof per derivation.
      val selections = (edition.year.toVector ++ independent).flatMap { source =>
        _infer(engine, edition.copy(year = Some(source)), _independent_rule_set, _year_before_cutoff(source.fact.id), None)
      }
      selections.headOption.map(_.copy(supports = selections.flatMap(_.supports)))
    } else {
      val predicate = RuleExpression.Or(
        _year_before_cutoff(FactId(s"${edition.id}:year")),
        _year_before_cutoff(FactId(s"${edition.id}:year:independent"))
      )
      _infer(engine, edition, _independent_rule_set, predicate, independent)
    }
  }

  private def _infer(engine: InferenceEngine, edition: Edition, rules: RuleSet,
      yearCondition: RuleExpression, independent: Option[SourceFact])(using ExecutionContext): Option[Selection] = {
    val inputs = Vector(edition.chapter) ++ edition.year ++ independent
    val sources = inputs.map(source => source.fact.id -> source).toMap
    val rule = RuleDerivation(
      _rule_id,
      FactId(s"${edition.id}:selected"),
      FactName("selected-edition"),
      RuleExpression.And(
        RuleExpression.Equal(RuleExpression.FactValue(edition.chapter.fact.id), _literal("潮汐")),
        yearCondition
      ),
      _literal(edition.id)
    )
    val program = RuleProgram.createC(rules, derivations = Vector(rule)).TAKE
    val memory = WorkingMemory.fromFactsC(inputs.map(_.fact)).TAKE
    val result = engine.infer(RuleInferenceRequest(rules, program, memory)).TAKE
    val proofs = result.explanations
    val conclusions = result.derivedFacts
    require(
      result.ruleSet == rules.identity && conclusions.map(_.id).forall(_ == rule.factId) &&
        conclusions.size <= 1 && conclusions.nonEmpty == proofs.nonEmpty &&
        proofs.forall(proof => proof.ruleId == _rule_id && proof.resultFactIds == Vector(rule.factId)),
      s"Expected current explanations for the publication survey selection of ${edition.id}"
    )
    conclusions.headOption.map { derived =>
      val supports = proofs.map(_.sourceFactIds.map(sources))
      Selection(edition.id, derived.id, _rule_id, result.ruleSet.version, supports)
    }
  }

  private def _year_before_cutoff(id: FactId): RuleExpression =
    RuleExpression.LessThan(RuleExpression.FactValue(id), _literal(1945))

  private def _literal(value: String | Int): RuleExpression =
    RuleExpression.Literal(RuleFactValue.scalar(value))
}
