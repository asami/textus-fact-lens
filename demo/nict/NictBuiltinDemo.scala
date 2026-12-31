import org.goldenport.cncf.context.ExecutionContext
import org.goldenport.cncf.rule.*
import org.goldenport.cncf.spi.rule.engine.BuiltinInferenceEngineProvider
import org.simplemodeling.textus.factlens.PublicationSurvey
import org.simplemodeling.textus.factlens.PublicationSurvey.{Edition, SourceFact}

object NictBuiltinDemo {
  def main(args: Array[String]): Unit = {
    given ExecutionContext = ExecutionContext.create()
    val engine = PublicationSurvey.builtIn
    val originalyear = _year_evidence("B", 1920, 1)
    val correctedyear = _year_evidence("B", 1950, 2)
    val original = Edition("B", _chapter_evidence("B", "潮汐"), Some(originalyear))
    val corrected = original.copy(year = Some(correctedyear))
    val reprint = Edition(
      "B-reprint",
      _chapter_evidence("B-reprint", "潮汐"),
      Some(_year_evidence("B-reprint", 1950, 1))
    )

    val before = Vector(original, reprint).flatMap(PublicationSurvey.infer(engine, _))
    val after = Vector(corrected, reprint).flatMap(PublicationSurvey.infer(engine, _))
    require(before.map(_.editionId) == Vector("B"), "Only edition B should qualify before correction")
    val selected = before.head
    require(selected.premises.toSet == Set(original.chapter, originalyear), "Edition B should cite its chapter and original colophon")
    require(after.isEmpty, "The correction should remove edition B and its derivation")
    require(PublicationSurvey.infer(engine, original.copy(year = Some(_year_evidence("B", 1944, 1)))).nonEmpty,
      "1944 should qualify")
    require(PublicationSurvey.infer(engine, original.copy(year = Some(_year_evidence("B", 1945, 1)))).isEmpty,
      "1945 should fall outside the cutoff")
    val unrelated = reprint.copy(
      chapter = _chapter_evidence("B-reprint", "気象"),
      year = Some(_year_evidence("B-reprint", 1920, 1))
    )
    require(Vector(original.copy(year = None), unrelated).flatMap(PublicationSurvey.infer(engine, _)).isEmpty,
      "A missing year and a qualifying year from a different edition should yield no selection")

    println("海辺の記録 — NICT rehearsal (fictional sample data)")
    println(s"Provider: ${classOf[BuiltinInferenceEngineProvider].getSimpleName}")
    println(s"Before correction — selected edition: ${selected.editionId} (${selected.factId.value})")
    println(s"  Rule: ${selected.ruleId.value} @ ${selected.ruleVersion.value} (topic 潮汐, year < 1945)")
    selected.premises.foreach(_print_evidence)
    println("After correction — revised input:")
    _print_evidence(correctedyear)
    println(s"  Current selections: ${after.size} · current proofs: ${after.size}")
  }

  private def _chapter_evidence(editionid: String, topic: String): SourceFact =
    SourceFact(
      Fact(FactId(s"$editionid:topic"), FactName("chapter-topic"), RuleFactValue.scalar(topic)),
      s"sample-chapter-$editionid",
      1,
      s"章題「$topic」"
    )

  private def _year_evidence(editionid: String, year: Int, revision: Int): SourceFact =
    SourceFact(
      Fact(FactId(s"$editionid:year"), FactName("publication-year"), RuleFactValue.scalar(year)),
      s"sample-colophon-$editionid",
      revision,
      s"奥付「刊年：${year}年」"
    )

  private def _print_evidence(source: SourceFact): Unit =
    println(s"  ${source.fact.id.value} · ${source.recordId} rev ${source.revision} · ${source.passage}")
}
