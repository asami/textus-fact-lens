package org.goldenport.cncf.http

import cats.effect.IO
import io.circe.{Json, JsonObject}
import io.circe.parser.parse
import org.goldenport.{Conclusion, Consequence}
import org.goldenport.cncf.component.ComponentId
import org.goldenport.cncf.context.ExecutionContext
import org.goldenport.cncf.mcp.{McpJsonRpcAdapter, McpJsonRpcOutcome, McpProtocolRevision}
import org.goldenport.cncf.security.IngressSecurityResolver
import org.goldenport.cncf.subsystem.{Subsystem, SubsystemExecutionProfile}
import org.goldenport.protocol.{Property, Request}
import org.goldenport.protocol.operation.OperationResponse
import org.http4s.{Header, HttpRoutes, MediaType, Request as HttpRequest, Response as HttpResponse, Status}
import org.http4s.dsl.io.*
import org.http4s.headers.`Content-Type`
import org.typelevel.ci.CIString

// Demo-only HTTP ingress. The existing CNCF adapter still negotiates the
// protocol and provides the catalog. The admitted read calls keep the verified user.
private[http] final class NictAuthenticatedMcp(subsystem: Subsystem) {
  private final case class Tool(
    component: String, service: String, operation: String,
    requiredstrings: Set[String], optionalstrings: Set[String] = Set.empty, booleans: Set[String] = Set.empty,
    requiredFalse: Option[String] = None
  ) {
    def name: String = s"$component.$service.$operation"

    def accepts(arguments: JsonObject): Boolean = {
      val keys = arguments.keys.toSet
      requiredstrings.subsetOf(keys) &&
      keys.subsetOf(requiredstrings ++ optionalstrings ++ booleans) &&
      arguments.toVector.forall { case (field, value) =>
        if (booleans(field)) value.isBoolean else value.asString.exists(_.nonEmpty)
      } &&
      requiredFalse.forall(field => arguments(field).flatMap(_.asBoolean).contains(false))
    }

    def catalogEntry(description: String): Json = {
      val strings = (requiredstrings ++ optionalstrings).toVector.sorted.map(_ -> Json.obj("type" -> Json.fromString("string")))
      val flags = booleans.toVector.sorted.map(_ -> Json.obj("type" -> Json.fromString("boolean")))
      Json.obj(
        "name" -> Json.fromString(name), "description" -> Json.fromString(description),
        "inputSchema" -> Json.obj(
          "type" -> Json.fromString("object"),
          "properties" -> Json.obj((strings ++ flags)*),
          "required" -> Json.arr(requiredstrings.toVector.sorted.map(Json.fromString)*),
          "additionalProperties" -> Json.False
        )
      )
    }
  }

  private val _component_name = "org.simplemodeling.textus.FactLens"
  private val _service_name = "FactScene"
  private val _sie_name = "org.simplemodeling.textus.SemanticIntegrationEngine"
  private val _workbench_name = "org.simplemodeling.textus.KnowledgeWorkbench"
  private val _workbench_search = Tool(_workbench_name, "entity", "searchInformation", Set.empty,
    booleans = Set("query.includeTotal"))
  private val _workbench_detail = Tool(_workbench_name, "Information", "getInformation", Set("id"))
  private val _native_tools = Vector(
    Tool(_component_name, _service_name, "searchFacts", Set("concept")),
    Tool(_component_name, _service_name, "getFact", Set("id", "revision")),
    Tool(_component_name, _service_name, "explainFact", Set("id", "revision")),
    Tool(_sie_name, "SemanticRetrieval", "query", Set("text"), optionalstrings = Set("sourceId"),
      booleans = Set("includeRdf", "includeKnowledgeFrame", "registerKnowledgeSpace"), requiredFalse = Some("registerKnowledgeSpace")),
    Tool(_sie_name, "SemanticRetrieval", "explain", Set("entityType", "id"),
      booleans = Set("includeKnowledgeFrame", "registerKnowledgeSpace"), requiredFalse = Some("registerKnowledgeSpace"))
  ).map(tool => tool.name -> tool).toMap
  // Workbench 0.1.1 leaves its services out of the default MCP catalog.
  private val _workbench_catalog = Vector(
    _workbench_search.catalogEntry("Search Information visible to the authenticated reader."),
    _workbench_detail.catalogEntry("Read visible Information by its canonical ID.")
  )
  private val _tools = _native_tools ++ Vector(_workbench_search, _workbench_detail).map(tool => tool.name -> tool)
  private val _lens = subsystem.findComponent(ComponentId(_component_name))
    .getOrElse(throw new IllegalStateException("Fact Lens CAR is required"))
  private val _adapter = new McpJsonRpcAdapter(subsystem)

  val routes: HttpRoutes[IO] = HttpRoutes.of[IO] {
    case request @ POST -> Root / "mcp" =>
      _authenticate(request) match {
        case None => IO.pure(HttpResponse[IO](Status.Unauthorized)
          .putHeaders(Header.Raw(CIString("WWW-Authenticate"), "Bearer")))
        case Some(context) =>
          request.as[String].map(body => _http(_handle(body, _header(request, "MCP-Protocol-Version"), context)))
      }
  }

  private def _authenticate(request: HttpRequest[IO]): Option[ExecutionContext] =
    _header(request, "Authorization").filter(_.startsWith("Bearer ")).flatMap { authorization =>
      IngressSecurityResolver.resolve(
        SubsystemExecutionProfile.Authenticated,
        _lens.logic.executionContext(),
        Map("Authorization" -> authorization)
      ).toOption.map(_.executionContext)
    }

  private def _header(request: HttpRequest[IO], name: String): Option[String] =
    request.headers.headers.filter(_.name == CIString(name)) match {
      case header :: Nil => Some(header.value)
      case _ => None
    }

  private def _handle(body: String, version: Option[String], context: ExecutionContext): McpJsonRpcOutcome = {
    val parsed = parse(body).toOption
    parsed.flatMap(_.hcursor.get[String]("method").toOption) match {
      case Some("tools/call") => _call(parsed.get, version, context)
      case Some("tools/list") =>
        _adapter.handle(body, version) match {
          case McpJsonRpcOutcome.Response(envelope) if envelope.hcursor.downField("result").succeeded =>
            val tools = envelope.hcursor.downField("result").get[Vector[Json]]("tools").getOrElse(Vector.empty)
            val scoped = tools.filter(_.hcursor.get[String]("name").toOption.exists(_native_tools.contains))
            McpJsonRpcOutcome.Response(envelope.mapObject(_.add("result", Json.obj("tools" -> Json.arr((scoped ++ _workbench_catalog)*)))))
          case other => other
        }
      case _ => _adapter.handle(body, version)
    }
  }

  private def _call(body: Json, version: Option[String], context: ExecutionContext): McpJsonRpcOutcome = {
    val envelope = body.hcursor
    val id = envelope.downField("id").focus.getOrElse(Json.Null)
    if (!envelope.get[String]("jsonrpc").contains("2.0") ||
        !(id.isString || id.isNumber) || !version.exists(value => McpProtocolRevision.parseC(value).isSuccess))
      _error(id, -32600, "Invalid request")
    else {
      val params = envelope.downField("params")
      val selected = for {
        name <- params.get[String]("name").toOption
        tool <- _tools.get(name)
        arguments <- params.get[JsonObject]("arguments").toOption
        if tool.accepts(arguments)
      } yield tool -> arguments.toVector.map { case (name, value) =>
        Property(name, value.asString.getOrElse(value.noSpaces), None)
      }
      selected match {
        case None => _error(id, -32602, "Invalid rehearsal tool arguments")
        case Some((tool, arguments)) =>
          val request = Request.of(component = tool.component, service = tool.service,
            operation = tool.operation, properties = arguments.toList)
          subsystem.executeOperationResponseInContext(request, context) match {
            case Consequence.Success(OperationResponse.RecordResponse(record)) =>
              _result(id, record.toJsonString, failed = false)
            case Consequence.Failure(conclusion) if tool == _workbench_detail &&
                Set(Conclusion.WebCode.Forbidden, Conclusion.WebCode.NotFound).contains(Conclusion.Status.webCodeOf(conclusion)) =>
              _result(id, Json.obj("status" -> Json.fromString("not-found")).noSpaces, failed = true)
            case Consequence.Failure(conclusion) =>
              System.err.println(s"Rehearsal ${tool.name} failed: ${conclusion.display}")
              _result(id, "Operation unavailable", failed = true)
            case _ =>
              _result(id, "Operation unavailable", failed = true)
          }
      }
    }
  }

  private def _error(id: Json, code: Int, message: String): McpJsonRpcOutcome =
    McpJsonRpcOutcome.ProtocolFailure(Some(Json.obj(
      "jsonrpc" -> Json.fromString("2.0"), "id" -> id,
      "error" -> Json.obj("code" -> Json.fromInt(code), "message" -> Json.fromString(message))
    )))

  private def _result(id: Json, content: String, failed: Boolean): McpJsonRpcOutcome =
    McpJsonRpcOutcome.Response(Json.obj(
      "jsonrpc" -> Json.fromString("2.0"), "id" -> id,
      "result" -> Json.obj("isError" -> Json.fromBoolean(failed), "content" -> Json.arr(
        Json.obj("type" -> Json.fromString("text"), "text" -> Json.fromString(content))
      ))
    ))

  private def _http(outcome: McpJsonRpcOutcome): HttpResponse[IO] = outcome match {
    case McpJsonRpcOutcome.AcceptedNotification => HttpResponse[IO](Status.Accepted)
    case other => other.responseBody match {
      case Some(body) =>
        HttpResponse[IO](Status.Ok).withEntity(body.noSpaces)
          .withContentType(`Content-Type`(MediaType.application.json))
          .putHeaders(Header.Raw(CIString("Cache-Control"), "no-store"))
      case None => HttpResponse[IO](Status.BadRequest)
    }
  }
}
