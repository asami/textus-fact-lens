package org.goldenport.cncf.http

import java.net.URI
import java.net.http.{HttpClient, HttpRequest, HttpResponse}
import java.time.Duration
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import cats.effect.IO
import cats.effect.unsafe.implicits.global
import com.comcast.ip4s.{Host, Port}
import io.circe.Json
import io.circe.parser.parse
import org.goldenport.Consequence
import org.goldenport.cncf.component.{Component, ComponentId, ComponentInit, ComponentInstanceId, ComponentOrigin}
import org.goldenport.cncf.context.{Capability, ExecutionContext, PrincipalId}
import org.goldenport.cncf.security.{AuthenticationProvider, AuthenticationRequest, AuthenticationResult}
import org.goldenport.cncf.subsystem.{GenericSubsystemAuthenticationProviderBinding, GenericSubsystemComponentBinding, Subsystem}
import org.goldenport.protocol.Protocol
import org.http4s.ember.server.EmberServerBuilder
import org.http4s.syntax.all.*

final class NictMcpHttp(val endpoint: URI, private val _token: Option[String] = None) {
  private val _client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
    .connectTimeout(Duration.ofSeconds(5)).build()

  def post(body: Json, protocol: Option[String], expectedStatus: Int = 200): Option[Json] = {
    val builder = HttpRequest.newBuilder(endpoint)
      .timeout(Duration.ofSeconds(15))
      .header("Content-Type", "application/json")
      .header("Accept", "application/json, text/event-stream")
      .POST(HttpRequest.BodyPublishers.ofString(body.noSpaces))
    protocol.foreach(builder.header("MCP-Protocol-Version", _))
    _token.foreach(token => builder.header("Authorization", s"Bearer $token"))
    val response = _client.send(builder.build(), HttpResponse.BodyHandlers.ofString())
    require(response.statusCode() == expectedStatus, s"Unexpected HTTP ${response.statusCode()}: ${response.body()}")
    Option.when(response.body().nonEmpty)(parse(response.body()).fold(throw _, identity))
  }

  def asReader(token: String): NictMcpHttp = new NictMcpHttp(endpoint, Some(token))
}

object NictMcpHttp {
  val auditorId = "nict_auditor"

  final class Readers(initialAuditorColophonAccess: Boolean = true) {
    val auditorToken: String = UUID.randomUUID().toString()
    val readerToken: String = UUID.randomUUID().toString()

    private val _auditor_colophon_access = new AtomicBoolean(initialAuditorColophonAccess)

    def auditorHasColophonAccess: Boolean = _auditor_colophon_access.get()

    def revokeAuditorColophonAccess(): Unit = {
      require(_auditor_colophon_access.compareAndSet(true, false), "The auditor's colophon access was already revoked")
    }

    def restoreAuditorColophonAccess(): Unit = {
      require(_auditor_colophon_access.compareAndSet(false, true), "The auditor's colophon access was already enabled")
    }

    private val _authenticator: AuthenticationProvider = new AuthenticationProvider {
      val name = "nict-fixture-readers"
      private val _auditor = AuthenticationResult(PrincipalId(auditorId))
      private val _auditor_with_colophon = _auditor.copy(
        capabilities = Set(Capability("fact-lens.nict.colophon.read"))
      )
      private val _reader = AuthenticationResult(PrincipalId("nict_reader"))

      def authenticate(request: AuthenticationRequest)(using ExecutionContext): Consequence[Option[AuthenticationResult]] =
        Consequence.success(request.accessToken.flatMap {
          case token if token == auditorToken =>
            Some(if (_auditor_colophon_access.get()) _auditor_with_colophon else _auditor)
          case token if token == readerToken => Some(_reader)
          case _ => None
        })
    }

    private[http] def install(subsystem: Subsystem): Unit = {
      val id = ComponentId("org.simplemodeling.textus.NictFixtureAuthentication")
      val component = new Component {
        override def authenticationProviders: Vector[AuthenticationProvider] = Vector(_authenticator)
      }
      val core = Component.Core.create(id.name, id, ComponentInstanceId.default(id), Protocol.empty)
      subsystem.add(component.initialize(ComponentInit(subsystem, core, ComponentOrigin.Builtin)))
      val descriptor = subsystem.descriptor.get
      val security = descriptor.security.get
      val authentication = security.authentication.get
      val binding = GenericSubsystemAuthenticationProviderBinding(_authenticator.name, id.name, enabled = Some(true))
      subsystem.withDescriptor(descriptor.copy(
        componentBindings = descriptor.componentBindings :+ GenericSubsystemComponentBinding(id.name),
        security = Some(security.copy(authentication = Some(authentication.copy(
          convention = Some("enabled"), providers = authentication.providers :+ binding
        ))))
      ))
    }
  }

  def rehearse[A](subsystem: Subsystem, readers: Readers)(verify: NictMcpHttp => A): A = {
    readers.install(subsystem)
    val server = new NictAuthenticatedMcp(subsystem)
    EmberServerBuilder.default[IO]
      .withHost(Host.fromString("127.0.0.1").get)
      .withPort(Port.fromInt(0).get)
      .withHttpApp(server.routes.orNotFound)
      .build
      .use { bound =>
        IO.blocking(verify(new NictMcpHttp(URI.create(s"http://127.0.0.1:${bound.address.getPort}/mcp"))))
      }
      .unsafeRunSync()
  }
}
