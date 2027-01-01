package org.simplemodeling.textus.factlens

import io.circe.{ACursor, Json}
import io.circe.parser.parse
import org.goldenport.Consequence
import org.goldenport.cncf.action.{ActionCall, QueryAction}
import org.goldenport.cncf.component.{Component, ComponentCreate, ComponentId, ComponentInstanceId}
import org.goldenport.cncf.config.ComponentConfigurationKey
import org.goldenport.cncf.context.ExecutionContext
import org.goldenport.cncf.rule.{Fact, FactId, FactName, RuleFactValue}
import org.goldenport.cncf.security.SecuritySubject
import org.goldenport.cncf.spi.{ComponentSelector, SpiProvider, SpiProviderComponent, SpiSelection, SpiSocketRef}
import org.goldenport.cncf.spi.rule.engine.{BuiltinInferenceEngineProvider, InferenceEngine, InferenceEngineSocket}
import org.goldenport.cncf.subsystem.Subsystem
import org.goldenport.protocol.{Property, Protocol, Request}
import org.goldenport.protocol.handler.ProtocolHandler
import org.goldenport.protocol.operation.{OperationRequest, OperationResponse}
import org.goldenport.protocol.spec
import org.goldenport.record.Record

final class FactLensRuntime extends FactLensComponent with InferenceEngineSocket with SpiProviderComponent {
  override def spiSelection: SpiSelection = SpiSelection(engine = Some("builtin"))
  def spiProviders: Vector[SpiProvider[?]] = Vector(BuiltinInferenceEngineProvider())
}

object FactLensRuntime {
  val componentName = "org.simplemodeling.textus.FactLens"
  val serviceName = FactLensComponent.FactSceneService.name
  val datasetId = "urn:textus:nict:publications"
  val topic = "潮汐"
  val colophonReadCapability = "fact-lens.nict.colophon.read"
  private val _public_year_kind = "public-publication-year"
  private val _public_year_config = ComponentConfigurationKey.optionalString("textus.fact-lens.nict.public-year-evidence")
  private val _workbench_bindings = ComponentConfigurationKey.requiredString("textus.fact-lens.nict.workbench-bindings")
  private final case class Indexed(record: ACursor, domain: ACursor) {
    def isPublicYear: Boolean = domain.get[String]("kind").contains(_public_year_kind)
  }

  object Factory extends Component.SinglePrimaryBundleFactory {
    protected def create_Component(params: ComponentCreate): Component =
      new FactLensRuntime().withMcpReadyServices(Set(serviceName))

    protected def create_Core(params: ComponentCreate, component: Component): Component.Core =
      _core(component.asInstanceOf[FactLensRuntime])
  }

  private def _core(component: FactLensRuntime): Component.Core = {
    val componentid = ComponentId(componentName)
    val generated = FactLensComponent.FactSceneService.specification
    val operations = generated.operations.operations.map(definition => new ReadOperation(definition, component))
    val service = spec.ServiceDefinition.Instance(generated.copy(operations = spec.OperationDefinitionGroup(operations)))
    val protocol = Protocol(
      services = spec.ServiceDefinitionGroup(Vector(service)),
      handler = ProtocolHandler.default
    )
    Component.Core.create(componentName, componentid, ComponentInstanceId.default(componentid), protocol)
  }

  private final class ReadOperation(definition: spec.OperationDefinition, owner: FactLensRuntime)
      extends spec.OperationDefinition {
    val specification = definition.specification
    private val operationname = definition.name

    def createOperationRequest(req: Request): Consequence[OperationRequest] = Consequence.success(new QueryAction {
      val request = req
      def createCall(actioncore: ActionCall.Core): ActionCall = new ActionCall {
        val core = actioncore
        def execute(): Consequence[OperationResponse] = Consequence {
          given ExecutionContext = core.executionContext
          val arguments = req.toRecord
          val subject = SecuritySubject.from(core.executionContext.security)
          val result = if (!subject.isAuthenticated ||
              (operationname == "searchFacts" && arguments.getString("concept") != Some(topic))) {
            _hidden(operationname)
          } else {
            val subsystem = owner.subsystem.getOrElse(throw new IllegalStateException("Fact Lens has no subsystem"))
            val restricted = subject.hasCapability(colophonReadCapability)
            val publicYear = component_configuration(_public_year_config).TAKE.value.contains("enabled")
            if (!restricted && !publicYear) _hidden(operationname)
            else {
              val bindings = Option.when(restricted) {
                component_configuration(_workbench_bindings).TAKE.value.getOrElse(
                  throw new IllegalStateException("Missing private Workbench bindings"))
              }
              val instance = owner.instanceMetadata.map(_.instance).orElse(owner.coreOption.map(_.instanceId.instance))
              val socket = SpiSocketRef(componentName, owner.spiSocketName, owner.spiContract.name, instance)
              val (revision, concept, facts) = _read_scene(subsystem, owner.inferenceEngine, bindings, publicYear,
                subsystem.componentApiResolver.resolveBinding(owner.spiContract, ComponentSelector(), Some(socket))
                  .TAKE.selection.engine.contains("builtin"))
              operationname match {
                case "searchFacts" => Record.data("items" -> facts.map(_summary(_, revision)))
                case _ =>
                  facts.find(fact => arguments.getString("id").contains(fact.factId.value) &&
                    arguments.getString("revision").contains(revision)) match {
                    case None => _hidden(operationname)
                    case Some(fact) if operationname == "getFact" => _summary(fact, revision)
                    case Some(fact) => _explanation(fact, revision, concept)
                  }
              }
            }
          }
          OperationResponse(result)
        }
      }
    })
  }

  private def _hidden(operationname: String): Record =
    if (operationname == "searchFacts") Record.data("items" -> Vector.empty[Record])
    else Record.data("status" -> "not-found")

  private def _read_scene(subsystem: Subsystem, engine: InferenceEngine, bindings: Option[String], publicYear: Boolean,
      separateDerivations: => Boolean)
      (using context: ExecutionContext): (String, String, Vector[PublicationSurvey.Selection]) = {
    val generation = _generation(subsystem)
    val generationbindings = bindings.map { json =>
      val current = parse(json).fold(throw _, identity).hcursor.downField(generation)
      require(current.succeeded, "Missing Workbench bindings for current SIE generation")
      current
    }
    val resolved = call(subsystem, Some(context), "Bok", "BokRetrieval", "explainTerm", "term" -> topic).hcursor
    require(_string(resolved, "status") == "matched", "Expected an admitted BoK term")
    val concept = _string(resolved.downField("result").downField("term"), "termId")
    val items = call(subsystem, Some(context), "SemanticIntegrationEngine", "KnowledgeFederation", "queryDataset",
      "sourceId" -> datasetId, "text" -> topic, "limit" -> 8)
      .hcursor.get[Vector[Json]]("results").fold(throw _, identity)
    val indexed = items.map { item =>
      val candidate = item.hcursor
      val metadata = parse(_string(candidate, "metadata")).fold(throw _, identity).hcursor
      require(_string(candidate, "sourceId") == datasetId &&
        _string(metadata.downField("federation"), "generation") == generation, "Inconsistent SIE generation")
      Indexed(candidate, metadata.downField("domain"))
    }
    val (bibliography, chapters) = indexed.partition(_.isPublicYear)
    lazy val separate = separateDerivations
    val selected = chapters.flatMap { chapter =>
      val domain = chapter.domain
      Option.when(_string(domain, "conceptId") == concept) {
        val editionid = _string(domain, "editionId")
        val topicfact = PublicationSurvey.SourceFact(
          Fact(FactId(s"$editionid:topic"), FactName("chapter-topic"), RuleFactValue.scalar(topic)),
          _string(chapter.record, "documentId"), generation.toLong, _string(domain, "chapter")
        )
        val primaryId = FactId(s"$editionid:year")
        val secondaryId = FactId(s"$editionid:year:independent")
        if (publicYear) {
          val primary = generationbindings.map { bindings =>
            val reference = bindings.downField(editionid).downField("yearSources").downField("primary")
            _year_source(subsystem, editionid, reference, primaryId)
          }
          val public = _public_year(bibliography, editionid, concept, generation, secondaryId)
          PublicationSurvey.inferWithIndependentYear(engine,
            PublicationSurvey.Edition(editionid, topicfact, primary), public, separate)
        } else {
          val reference = generationbindings.get.downField(editionid)
          val years = reference.downField("yearSources")
          if (years.succeeded) {
            val primary = _year_source(subsystem, editionid, years.downField("primary"), primaryId)
            val independent = years.downField("independent")
            val second = Option.when(independent.succeeded)(_year_source(subsystem, editionid, independent, secondaryId))
            require(second.forall(_.recordId != primary.recordId), "Independent year evidence must use a different record")
            PublicationSurvey.inferWithIndependentYear(engine,
              PublicationSurvey.Edition(editionid, topicfact, Some(primary)), second, separate)
          } else {
            val year = _year_source(subsystem, editionid, reference, primaryId)
            PublicationSurvey.infer(engine, PublicationSurvey.Edition(editionid, topicfact, Some(year)))
          }
        }
      }.flatten
    }
    require(_generation(subsystem) == generation, "SIE generation changed during inference")
    (generation, concept, selected)
  }

  private def _public_year(bibliography: Vector[Indexed], edition: String, concept: String, generation: String,
      factid: FactId): Option[PublicationSurvey.SourceFact] = {
    val matches = bibliography.filter(entry => _string(entry.domain, "editionId") == edition &&
      _string(entry.domain, "conceptId") == concept)
    require(matches.size <= 1, "Expected at most one public bibliographic record per edition")
    matches.headOption.map { entry =>
      val domain = entry.domain
      val year = domain.get[Int]("year").fold(throw _, identity)
      PublicationSurvey.SourceFact(Fact(factid, FactName("publication-year"), RuleFactValue.scalar(year)),
        _string(entry.record, "documentId"), generation.toLong, _string(domain, "passage"))
    }
  }

  private def _year_source(subsystem: Subsystem, editionid: String, reference: ACursor, factid: FactId)
      (using context: ExecutionContext): PublicationSurvey.SourceFact = {
    val informationid = _string(reference, "id")
    val expectedrevision = reference.get[Long]("revision").fold(throw _, identity)
    val information = call(subsystem, Some(context), "KnowledgeWorkbench", "Information", "getInformation",
      "id" -> informationid).hcursor
    val target = information.downField("information").downField("target")
    require(_string(information.downField("information"), "id") == informationid &&
      _string(target, "context") == editionid, "Workbench Information identity or edition differs from SIE")
    val revision = information.get[Long]("revision").fold(throw _, identity)
    require(revision == expectedrevision, "Workbench revision differs from the current reference")
    val passage = _string(target, "content")
    require(passage.matches("刊年：[0-9]{4}年"), "Expected the sample colophon year")
    val year = passage.stripPrefix("刊年：").stripSuffix("年").toInt
    PublicationSurvey.SourceFact(Fact(factid, FactName("publication-year"), RuleFactValue.scalar(year)),
      informationid, revision, passage)
  }

  private def _generation(subsystem: Subsystem)(using context: ExecutionContext): String = {
    val dataset = call(subsystem, Some(context), "SemanticIntegrationEngine", "KnowledgeFederation", "inspectDataset",
      "sourceId" -> datasetId, "datasetId" -> datasetId).hcursor
    require(_string(dataset, "state") == "complete", "Expected a complete SIE source generation")
    _string(dataset, "generation")
  }

  private def _summary(fact: PublicationSurvey.Selection, revision: String): Record = {
    val year = fact.premises.find(_.fact.name == FactName("publication-year")).get.fact.value.value
    Record.data("id" -> fact.factId.value, "revision" -> revision,
      "edition_id" -> fact.editionId, "publication_year" -> year)
  }

  private def _explanation(fact: PublicationSurvey.Selection, revision: String, concept: String): Record = {
    def _premise_(premise: PublicationSurvey.SourceFact): Record =
      Record.data("fact_id" -> premise.fact.id.value, "record_id" -> premise.recordId,
        "revision" -> premise.revision, "passage" -> premise.passage)
    val explanation = Record.data("id" -> fact.factId.value, "revision" -> revision, "concept_id" -> concept,
      "rule" -> fact.ruleId.value, "rule_version" -> fact.ruleVersion.value,
      "premises" -> fact.premises.map(_premise_))
    if (fact.ruleVersion.value == "2")
      explanation ++ Record.data("supports" -> fact.supports.map(premises => Record.data("premises" -> premises.map(_premise_))))
    else explanation
  }

  private def _string(cursor: ACursor, field: String): String =
    cursor.get[String](field).fold(throw _, identity)

  def call(subsystem: Subsystem, context: Option[ExecutionContext], component: String, service: String,
      operation: String, properties: (String, Any)*): Json = {
    val request = Request.of(component = s"org.simplemodeling.textus.$component", service = service, operation = operation,
      properties = properties.toList.map((name, value) => Property(name, value, None)))
    val response = context.fold(subsystem.executeOperationResponse(request))(
      subsystem.executeOperationResponseInChildContext(request, _)
    ).TAKE
    response match {
      case OperationResponse.RecordResponse(record) => parse(record.toJsonString).fold(throw _, identity)
      case other => throw new IllegalStateException(s"Expected a record from $component.$service.$operation: $other")
    }
  }
}
