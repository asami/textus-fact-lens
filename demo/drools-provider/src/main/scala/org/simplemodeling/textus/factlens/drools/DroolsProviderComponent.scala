package org.simplemodeling.textus.factlens.drools

import java.util.UUID
import scala.jdk.CollectionConverters.*
import scala.util.control.NonFatal
import cats.syntax.all.*
import org.drools.model.codegen.ExecutableModelProject
import org.goldenport.Consequence
import org.goldenport.cncf.component.{Component, ComponentCreate, ComponentId, ComponentInstanceId}
import org.goldenport.cncf.context.ExecutionContext
import org.goldenport.cncf.rule.*
import org.goldenport.cncf.security.SecuritySubject
import org.goldenport.cncf.spi.{SpiContract, SpiProvider, SpiProviderComponent, SpiSelection}
import org.goldenport.cncf.spi.rule.engine.{InferenceEngine, RuleInferenceRequest}
import org.goldenport.protocol.Protocol
import org.kie.api.{KieBase, KieServices}
import org.kie.api.builder.Message
import org.kie.api.runtime.KieSession
import org.kie.api.runtime.rule.FactHandle

final class DroolsProviderComponent extends Component with SpiProviderComponent with AutoCloseable {
  private val _provider = new DroolsProvider
  def spiProviders: Vector[SpiProvider[?]] = Vector(_provider)
  def close(): Unit = _provider.close()
}

object DroolsProviderComponent extends Component.SinglePrimaryBundleFactory {
  val name = "org.simplemodeling.textus.FactLensDroolsPrototype"

  protected def create_Component(params: ComponentCreate): Component = new DroolsProviderComponent

  protected def create_Core(params: ComponentCreate, component: Component): Component.Core = {
    val id = ComponentId(name)
    Component.Core.create(name, id, ComponentInstanceId.default(id), Protocol.empty)
  }
}

private final class DroolsProvider extends SpiProvider[InferenceEngine] {
  private val _auditor = new SupportSession("auditor")
  private val _public = new SupportSession("public-reader")

  def supports(contract: SpiContract[InferenceEngine], selection: SpiSelection)(using ExecutionContext): Boolean =
    contract.name == InferenceEngine.contractname && contract.runtimeClass == classOf[InferenceEngine] &&
      selection.engine.contains("drools") && selection.mode.forall(Set("support-rehearsal", "visibility-rehearsal"))

  def provide(contract: SpiContract[InferenceEngine], selection: SpiSelection)
      (using ExecutionContext): Consequence[InferenceEngine] =
    if (supports(contract, selection)) Consequence {
      new DroolsInferenceEngine(DroolsInferenceEngine.compileRule(), selection.mode, _auditor, _public)
    }
    else Consequence.serviceUnavailable("The prototype requires the inference-engine contract and engine=drools")

  def close(): Unit = try _public.close() finally _auditor.close()
}

private final class DroolsInferenceEngine(base: KieBase, mode: Option[String], auditor: SupportSession,
    publicReader: SupportSession) extends InferenceEngine {
  import DroolsInferenceEngine.*

  def infer(request: RuleInferenceRequest)(using context: ExecutionContext): Consequence[RuleInferenceResult] =
    for {
      survey <- validateProgram(request)
      state <- _select_session(survey, SecuritySubject.from(context.security), request.workingMemory)
      chapter <- readPremise(request.workingMemory, survey.chapter, "chapter-topic") {
        case RuleFactValue.Scalar(topic: String) => new SurveyFacts.Chapter(survey.chapter.value, topic)
      }
      years <- survey.years.traverse { id =>
        readPremise(request.workingMemory, id, "publication-year") {
          case RuleFactValue.Scalar(year: Int) => new SurveyFacts.Year(id.value, year)
        }
      }
      active <- Consequence(withProviderLoader(evaluate(state, chapter.toVector ++ years.flatten)))
      result <- buildResult(request, survey, active)
    } yield result

  private def _select_session(survey: Survey, subject: SecuritySubject, memory: WorkingMemory)
      : Consequence[Option[SupportSession]] = {
    val b = survey.chapter == FactId("B:topic") && survey.years.size == 2
    val restricted = subject.hasCapability("fact-lens.nict.colophon.read")
    val admitted = subject.isAuthenticated && b
    val publicInputsOnly = memory.find(FactId("B:year")).isEmpty
    mode match {
      case None if survey.years.size == 1 => Consequence.success(None)
      case Some(_) if admitted && subject.subjectId == "nict_auditor" && restricted =>
        Consequence.success(Some(auditor))
      case Some("visibility-rehearsal") if admitted && !restricted && publicInputsOnly &&
          subject.subjectId == "nict_auditor" =>
        // The same reader's session must delete any premise the current request can no longer read.
        Consequence.success(Some(auditor))
      case Some("visibility-rehearsal") if admitted && !restricted && publicInputsOnly &&
          subject.subjectId == "nict_reader" =>
        Consequence.success(Some(publicReader))
      case _ => Consequence.securityPermissionDenied("The support sessions are reserved for the admitted demo readers of edition B")
    }
  }

  private def evaluate(state: Option[SupportSession], inputs: Vector[SurveyFacts.Input]): Active = state match {
    case Some(rehearsal) => rehearsal.evaluate(base, inputs)
    case None =>
      val session = base.newKieSession()
      try {
        inputs.foreach(session.insert(_))
        collectActive(session)
      } finally session.dispose()
  }
}

private final class SupportSession(reader: String) extends AutoCloseable {
  import DroolsInferenceEngine.*

  private final class Live(val session: KieSession) {
    val id = s"${session.getIdentifier}-${UUID.randomUUID()}"
    var inputs = Map.empty[String, (SurveyFacts.Input, FactHandle)]
  }
  private var _live: Option[Live] = None
  private var _closed = false

  def evaluate(base: KieBase, snapshot: Vector[SurveyFacts.Input]): Active = synchronized {
    require(!_closed, "The support rehearsal session has been closed")
    val live = _live.getOrElse {
      val started = new Live(base.newKieSession())
      _live = Some(started)
      started
    }
    try {
      val incoming = snapshot.map(input => input.id -> input).toMap
      val removed = (live.inputs.keySet -- incoming.keySet).toVector.sorted
      val inserted = (incoming.keySet -- live.inputs.keySet).toVector.sorted
      val updated = (live.inputs.keySet intersect incoming.keySet).toVector.sorted
        .filter(id => live.inputs(id)._1 != incoming(id))
      removed.foreach(id => live.session.delete(live.inputs(id)._2))
      updated.foreach(id => live.session.update(live.inputs(id)._2, incoming(id)))
      live.inputs = live.inputs -- removed
      updated.foreach(id => live.inputs += id -> (incoming(id) -> live.inputs(id)._2))
      inserted.foreach { id =>
        val input = incoming(id)
        live.inputs += id -> (input -> live.session.insert(input))
      }
      val active = collectActive(live.session)
      if (Seq(removed, inserted, updated).exists(_.nonEmpty))
        println(s"Drools support session ${live.id}: reader=$reader insert=${inserted.mkString(",")} delete=${removed.mkString(",")} " +
          s"update=${updated.mkString(",")} selections=${active.selections.size} supports=${active.proofs.size}")
      active
    } catch {
      case NonFatal(error) =>
        close()
        throw error
    }
  }

  def close(): Unit = synchronized {
    val live = _live
    _live = None
    _closed = true
    live.foreach { current =>
      withProviderLoader(current.session.dispose())
      println(s"Drools support session ${current.id}: reader=$reader disposed")
    }
  }
}

private object DroolsInferenceEngine {
  private val _identities = Set("1", "2").map(version => RuleSetIdentity(RuleSetId("nict-publication-survey"), RuleSetVersion(version)))
  private val _rule_id = RuleId("edition-before-1945")
  private val _loader = classOf[DroolsProviderComponent].getClassLoader
  final case class Survey(rule: RuleDerivation, chapter: FactId, years: Vector[FactId], resultValue: RuleFactValue)
  final case class Active(selections: Vector[SurveyFacts.Selection], proofs: Vector[SurveyFacts.Match])

  def collectActive(session: KieSession): Active = {
    session.fireAllRules()
    val facts = session.getObjects().asScala.toVector
    Active(facts.collect { case selected: SurveyFacts.Selection => selected },
      facts.collect { case proof: SurveyFacts.Match => proof }.sortBy(_.yearId))
  }

  def withProviderLoader[A](run: => A): A = {
    val thread = Thread.currentThread()
    val previous = thread.getContextClassLoader
    // KIE looks up both compile-time and session services through the calling thread.
    thread.setContextClassLoader(_loader)
    try run
    finally thread.setContextClassLoader(previous)
  }

  def compileRule(): KieBase = withProviderLoader {
    val services = KieServices.Factory.get()
    val module = services.newKieModuleModel()
    module.newKieBaseModel("survey").setDefault(true)
    val release = services.newReleaseId("org.simplemodeling.textus", "fact-lens-drools-rules", "1")
    val files = services.newKieFileSystem()
      .generateAndWritePomXML(release)
      .writeKModuleXML(module.toXML)
      .write("src/main/resources/publication-survey.drl",
        services.getResources.newClassPathResource("publication-survey.drl", _loader))
    val build = services.newKieBuilder(files, _loader).buildAll(classOf[ExecutableModelProject])
    if (build.getResults.hasMessages(Message.Level.ERROR))
      throw new IllegalStateException(build.getResults.toString)
    val container = services.newKieContainer(build.getKieModule.getReleaseId, _loader)
    try {
      val base = container.getKieBase("survey")
      println(s"Drools KieBase: ${base.getClass.getName} · ${base.getClass.getProtectionDomain.getCodeSource.getLocation}")
      base
    } finally container.dispose()
  }

  def validateProgram(request: RuleInferenceRequest): Consequence[Survey] = {
    val program = request.program
    if (!_identities(request.ruleSet.identity) || program.ruleSet != request.ruleSet.identity)
      Consequence.argumentInvalid("Drools prototype supports only nict-publication-survey@1 or @2")
    else if (request.ruleSet.rules.map(rule => (rule.id, rule.family)) != Vector(_rule_id -> RuleFamily.Derivation) ||
        program.calculations.nonEmpty || program.decisionTables.nonEmpty ||
        program.constraints.nonEmpty || program.productions.nonEmpty)
      Consequence.argumentInvalid("Drools prototype expects the publication survey derivation alone")
    else program.derivations match {
      case Vector(rule) =>
        import RuleExpression.*
        import RuleFactValue.Scalar
        (rule.when, rule.expression) match {
          case (And(Equal(FactValue(chapter), Literal(Scalar("潮汐"))), yearCondition), Literal(Scalar(edition: String)))
              if rule.ruleId == _rule_id && rule.factName == FactName("selected-edition") &&
                chapter == FactId(s"$edition:topic") &&
                rule.factId == FactId(s"$edition:selected") && request.workingMemory.find(rule.factId).isEmpty =>
            val primary = FactId(s"$edition:year")
            val independent = FactId(s"$edition:year:independent")
            def _before_(id: FactId): RuleExpression = LessThan(FactValue(id), Literal(Scalar(1945)))
            val years = if (program.ruleSet.version.value == "1") Vector(primary) else Vector(primary, independent)
            val expected = if (years.size == 1) _before_(primary) else Or(_before_(primary), _before_(independent))
            if (yearCondition == expected) Consequence.success(Survey(rule, chapter, years, Scalar(edition)))
            else Consequence.argumentInvalid("Unsupported Drools publication survey year condition")
          case _ => Consequence.argumentInvalid("Unsupported Drools publication survey expression or fact binding")
        }
      case _ => Consequence.argumentInvalid("Drools prototype expects exactly one publication survey derivation")
    }
  }

  def readPremise[A](memory: WorkingMemory, id: FactId, name: String)
      (decode: PartialFunction[RuleFactValue, A]): Consequence[Option[A]] =
    memory.find(id) match {
      case None => Consequence.success(None)
      case Some(fact) if fact.name == FactName(name) && decode.isDefinedAt(fact.value) =>
        Consequence.success(Some(decode(fact.value)))
      case Some(_) => Consequence.argumentInvalid(s"Invalid publication survey premise: $name")
    }

  def buildResult(request: RuleInferenceRequest, survey: Survey, active: Active)
      : Consequence[RuleInferenceResult] = {
    val rule = survey.rule
    val proofs = active.proofs.map { matched =>
      val sources = Vector(FactId(matched.chapterId), FactId(matched.yearId))
      RuleExplanation(rule.ruleId, RuleExplanationKind.Derived,
        Option(rule.explanation.summary).filter(_.nonEmpty).getOrElse(s"Derived ${rule.factName.value}"),
        sources, Vector(rule.factId))
    }
    if (active.selections.size > 1 || active.selections.exists(_.chapterId != survey.chapter.value) ||
        active.selections.nonEmpty != proofs.nonEmpty ||
        active.proofs.exists(p => p.chapterId != survey.chapter.value || !survey.years.contains(FactId(p.yearId)))) {
      Consequence.stateConflict("Drools selection and active supports disagree")
    } else {
      val facts = active.selections.map { _ =>
        Fact(rule.factId, rule.factName, survey.resultValue, rule.typeName, rule.attributes,
          RuleFactProvenance(RuleFactOrigin.Derived, Some(rule.ruleId), proofs.flatMap(_.sourceFactIds).distinct))
      }
      WorkingMemory.fromFactsC(request.workingMemory.facts ++ facts).map { memory =>
        RuleInferenceResult(request.ruleSet.identity, memory, facts, proofs).normalized
      }
    }
  }
}
