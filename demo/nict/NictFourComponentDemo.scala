import java.nio.file.{Files, Path, StandardCopyOption}
import java.nio.charset.StandardCharsets.UTF_8
import java.time.Instant
import java.util.UUID
import java.util.zip.ZipFile
import io.circe.Json
import io.circe.parser.parse
import org.goldenport.cncf.bootstrap.{BootstrapConfig, CncfBootstrap}
import org.goldenport.cncf.cli.RunMode
import org.goldenport.cncf.component.ComponentId
import org.goldenport.cncf.context.ExecutionContext
import org.goldenport.cncf.http.NictMcpHttp
import org.goldenport.cncf.mcp.McpProtocolRevision
import org.goldenport.cncf.spi.{ComponentSelector, SpiContract, SpiSocketRef}
import org.goldenport.cncf.spi.rule.engine.InferenceEngine
import org.goldenport.cncf.subsystem.Subsystem
import org.goldenport.protocol.{Property, Request}
import org.goldenport.protocol.operation.OperationResponse
import org.goldenport.record.Record
import org.simplemodeling.model.datatype.{EntityCollectionId, EntityId}

object NictFourComponentDemo {
  enum ColophonAccessChange {
    case Revoke, RevokeThenRestore, CorrectWhileRevokedThenRestore
  }

  final case class InferenceProvider(namespace: String, id: String, version: String, instance: String,
      engine: String, archive: Path, mode: Option[String] = None) {
    def component: String = s"$namespace.$id"
  }

  private final case class Fixture(root: Path, bokroot: Path, ids: InformationIds, config: BootstrapConfig)
  private final case class Correction(lookup: Json, corrected: (String, Long), reprint: (String, Long))
  private final case class VisibilityCheckpoint(generation: String, ids: InformationIds, active: (String, Long),
      publicBibliography: Boolean, auditorColophonAccess: Boolean = true)
  private final case class InformationIds(original: String, corrected: String, reprint: String, independent: Option[String],
      mixedVisibility: Boolean, recorrected: Option[String] = None) {
    def bindings: Json = {
      def _reference_(id: String): Json =
        Json.obj("id" -> Json.fromString(id), "revision" -> Json.fromInt(1))
      def _year_sources_(primary: String, second: Option[String]): Json = {
        val sources = Json.obj("primary" -> _reference_(primary))
        val years = second.fold(sources)(id => sources.mapObject(_.add("independent", _reference_(id))))
        Json.obj("B" -> Json.obj("yearSources" -> years))
      }
      if (mixedVisibility) Json.obj(
        "1" -> _year_sources_(original, None),
        "2" -> _year_sources_(original, None),
        "3" -> _year_sources_(corrected, None)
      ).mapObject(fields => recorrected.fold(fields) { id =>
        val years = _year_sources_(id, None)
        fields.add("4", years).add("5", years)
      })
      else independent match {
        case Some(id) => Json.obj(
          "1" -> _year_sources_(original, Some(id)),
          "2" -> _year_sources_(original, None),
          "3" -> _year_sources_(corrected, None)
        )
        case None => Json.obj(
          "1" -> Json.obj("B" -> _reference_(original), "B-reprint" -> _reference_(reprint)),
          "2" -> Json.obj("B" -> _reference_(corrected), "B-reprint" -> _reference_(reprint))
        )
      }
    }
    def restrictedValues: Vector[String] =
      Vector(original, corrected, reprint, "nict-colophon-B", "nict-colophon-B-reprint", _recorrection_evidence) ++ recorrected
  }

  private val _term_id = "nict:tide"
  private val _bok_source = "urn:textus:bok:nict"
  private val _component_name = "org.simplemodeling.textus.FactLens"
  private val _service_name = "FactScene"
  private val _sie_tool = "org.simplemodeling.textus.SemanticIntegrationEngine.SemanticRetrieval."
  private val _workbench_search = "org.simplemodeling.textus.KnowledgeWorkbench.entity.searchInformation"
  private val _workbench_detail = "org.simplemodeling.textus.KnowledgeWorkbench.Information.getInformation"
  private val _dataset_id = "urn:textus:nict:publications"
  private val _topic = "潮汐"
  private val _public_record = "nict-public-bibliography-B"
  private val _public_passage = "公開書誌「海辺の記録」にはB版が1920年に刊行されたとある。"
  private val _recorrection_evidence = "nict-recorrected-colophon-B"
  private val _instant = Instant.parse("2026-12-29T00:00:00Z")

  def main(args: Array[String]): Unit = {
    if (args.headOption.contains("visibility")) _run_builtin_visibility(args.tail)
    else run(args, None)
  }

  private def _run_builtin_visibility(args: Array[String]): Unit = {
    val Fixture(root, bokroot, ids, config) = _fixture(args, None, builtinVisibility = true)
    val readers = new NictMcpHttp.Readers
    _with_subsystem(config) { subsystem =>
      _verify_provider(subsystem, None)
      NictMcpHttp.rehearse(subsystem, readers) { http =>
        _record_readiness(root, http)
        _rehearse_revocation(subsystem, bokroot, readers, http.asReader(readers.auditorToken),
          http.asReader(readers.readerToken), ids, ColophonAccessChange.CorrectWhileRevokedThenRestore)
      }
    }
    Files.writeString(root.resolve("run-result.json"), Json.obj(
      "runDirectory" -> Json.fromString(root.toString), "readiness" -> Json.True,
      "inferenceEngine" -> Json.fromString("builtin"), "visibilityChanges" -> Json.True,
      "cleanup" -> Json.True, "terminal" -> Json.fromString("terminal")
    ).noSpaces)
  }

  def run(args: Array[String], provider: Option[InferenceProvider]): Unit = {
    val Fixture(root, bokroot, ids, config) = _fixture(args, provider)
    val readers = new NictMcpHttp.Readers
    val correction = _with_subsystem(config) { subsystem =>
      val lens = subsystem.findComponent(ComponentId(_component_name))
        .getOrElse(throw new IllegalStateException("Fact Lens CAR did not load"))
      val location = lens.getClass.getProtectionDomain.getCodeSource.getLocation
      require(lens.origin.label != "builtin" && lens.getClass.getName ==
        "org.simplemodeling.textus.factlens.FactLensRuntime", "Expected the packaged Fact Lens component")
      println(s"Fact Lens origin: ${lens.origin.label} · $location")
      _verify_provider(subsystem, provider)
      NictMcpHttp.rehearse(subsystem, readers) { mcp =>
        _record_readiness(root, mcp)
        _rehearse(subsystem, bokroot, mcp, readers, ids)
      }
    }
    _with_subsystem(config) { subsystem =>
      _verify_provider(subsystem, provider)
      _load_bok(subsystem, bokroot)
      _verify_current_year(subsystem, correction.corrected)
      _verify_current_year(subsystem, correction.reprint)
      _publish(subsystem, "2")
      NictMcpHttp.rehearse(subsystem, readers) { http =>
        val mcp = http.asReader(readers.auditorToken)
        println(s"Restarted CNCF HTTP endpoint: ${mcp.endpoint} (SIE rebuilt from persisted Workbench Information)")
        _initialize_mcp(mcp)
        _verify_withdrawn(mcp, correction.lookup, "After restart")
      }
    }
    Files.writeString(root.resolve("run-result.json"), Json.obj(
      "runDirectory" -> Json.fromString(root.toString), "readiness" -> Json.True,
      "clients" -> Json.True, "restart" -> Json.True, "twoReaders" -> Json.True, "directSie" -> Json.True,
      "directWorkbench" -> Json.True,
      "inferenceEngine" -> Json.fromString(provider.fold("builtin")(_.engine)),
      "inferenceProvider" -> Json.fromString(provider.fold(_component_name)(_.component)),
      "cleanup" -> Json.True, "terminal" -> Json.fromString("terminal")
    ).noSpaces)
  }

  def runWithSupportChanges(args: Array[String], provider: InferenceProvider,
      accessChange: Option[ColophonAccessChange] = None): Unit = {
    require(provider.mode.exists(Set("support-rehearsal", "visibility-rehearsal")),
      "The support changes require a rehearsal-only SPI mode")
    require(accessChange.isEmpty || provider.mode.contains("visibility-rehearsal"),
      "Colophon access changes require reader-specific visibility")
    val restore = accessChange.exists(_ != ColophonAccessChange.Revoke)
    val correctionWhileRevoked = accessChange.contains(ColophonAccessChange.CorrectWhileRevokedThenRestore)
    val Fixture(root, bokroot, ids, config) = _fixture(args, Some(provider))
    val readers = new NictMcpHttp.Readers
    _with_support_provider(config, provider) { subsystem =>
      NictMcpHttp.rehearse(subsystem, readers) { http =>
        _record_readiness(root, http)
        val auditor = http.asReader(readers.auditorToken)
        val restricted = http.asReader(readers.readerToken)
        accessChange match {
          case Some(change) => _rehearse_revocation(subsystem, bokroot, readers, auditor, restricted, ids, change)
          case None if ids.mixedVisibility => _rehearse_visibility(subsystem, bokroot, auditor, restricted, ids)
          case None => _rehearse_supports(subsystem, bokroot, auditor, restricted, ids)
        }
      }
    }
    Files.writeString(root.resolve("run-result.json"), Json.obj(
      "runDirectory" -> Json.fromString(root.toString), "readiness" -> Json.True,
      "supportChanges" -> Json.True, "initialSupportCount" -> Json.fromInt(2),
      "remainingSupportCount" -> Json.fromInt(1), "finalSupportCount" -> Json.fromInt(if (restore && !correctionWhileRevoked) 1 else 0),
      "visibilityChanges" -> Json.fromBoolean(ids.mixedVisibility),
      "colophonAccessRevoked" -> Json.fromBoolean(accessChange.nonEmpty),
      "colophonAccessRestored" -> Json.fromBoolean(restore),
      "colophonCorrectedWhileRevoked" -> Json.fromBoolean(correctionWhileRevoked),
      "inferenceEngine" -> Json.fromString(provider.engine), "inferenceProvider" -> Json.fromString(provider.component),
      "cleanup" -> Json.True, "terminal" -> Json.fromString("terminal")
    ).noSpaces)
  }

  def runVisibilityRestart(args: Array[String], provider: InferenceProvider, phase: String): Unit = {
    require(provider.mode.contains("visibility-rehearsal"), "The restart rehearsal requires reader-specific Drools sessions")
    require(args.length == 7, "Expected a working directory and CARs for Fact Lens, BoK, SIE, Scraper, Workbench and Lake")
    phase match {
      case "withdraw" => _withdraw_then_stop(args, provider)
      case "restore-withdrawal" => _restore_withdrawal_then_correct(args, provider)
      case "restore-correction" => _restore_correction(args, provider)
      case "correct-while-revoked" => _correct_while_revoked_then_stop(args, provider)
      case "correct-while-revoked-before-recorrection" =>
        _correct_while_revoked_then_stop(args, provider, prepareRecorrection = true)
      case "restore-revoked-correction" => _restart_then_restore_revoked_correction(args, provider)
      case "restore-recorrected" => _restart_from_recorrection(args, provider, "4")
      case "restore-public-bibliography" => _restart_from_recorrection(args, provider, "4", restorePublicBibliography = true)
      case "restart-with-public-bibliography" => _restart_from_recorrection(args, provider, "5")
      case "revoke-colophon-with-public-bibliography" => _restart_from_recorrection(args, provider, "5", revokeColophonAccess = true)
      case _ => throw new IllegalArgumentException("Unknown visibility restart phase")
    }
  }

  private def _withdraw_then_stop(args: Array[String], provider: InferenceProvider): Unit = {
    val Fixture(root, bokroot, ids, config) = _fixture(args, Some(provider))
    val readers = new NictMcpHttp.Readers
    val checkpoint = _with_support_provider(config, provider) { subsystem =>
      NictMcpHttp.rehearse(subsystem, readers) { http =>
        _record_readiness(root, http)
        val auditor = http.asReader(readers.auditorToken)
        val restricted = http.asReader(readers.readerToken)
        val original = _start_visibility(subsystem, bokroot, auditor, restricted, ids)
        val withdrawn = VisibilityCheckpoint("2", ids, original, publicBibliography = false)
        _publish(subsystem, withdrawn.generation, Vector("B"))
        _verify_visibility_withdrawal(auditor, restricted, ids, "Before first restart")
        withdrawn
      }
    }
    _save_checkpoint(root, checkpoint)
  }

  private def _restore_withdrawal_then_correct(args: Array[String], provider: InferenceProvider): Unit = {
    val root = Path.of(args.head).toRealPath()
    val checkpoint = _read_checkpoint(root, "2")
    val readers = new NictMcpHttp.Readers
    val corrected = _with_support_provider(_config(args, root, Some(provider)), provider) { subsystem =>
      _rebuild_public_scene(subsystem, root, checkpoint, 1920)
      NictMcpHttp.rehearse(subsystem, readers) { http =>
        _record_readiness(root, http, "after-withdrawal-process.json")
        val auditor = http.asReader(readers.auditorToken)
        val restricted = http.asReader(readers.readerToken)
        _initialize_mcp(auditor)
        _initialize_mcp(restricted)
        _verify_visibility_withdrawal(auditor, restricted, checkpoint.ids, "After restart from public support withdrawal")

        val corrected = _admit_year(subsystem, "B", 1950, 3, checkpoint.ids.corrected)
        _verify_current_year(subsystem, corrected)
        _publish(subsystem, "3", Vector("B"))
        _verify_visibility_correction(auditor, restricted, checkpoint.ids, "Before second restart")
        checkpoint.copy(generation = "3", active = corrected)
      }
    }
    _save_checkpoint(root, corrected)
  }

  private def _restore_correction(args: Array[String], provider: InferenceProvider): Unit = {
    val root = Path.of(args.head).toRealPath()
    val checkpoint = _read_checkpoint(root, "3")
    val readers = new NictMcpHttp.Readers
    _with_support_provider(_config(args, root, Some(provider)), provider) { subsystem =>
      _rebuild_public_scene(subsystem, root, checkpoint, 1950)
      NictMcpHttp.rehearse(subsystem, readers) { http =>
        _record_readiness(root, http, "after-correction-process.json")
        val auditor = http.asReader(readers.auditorToken)
        val restricted = http.asReader(readers.readerToken)
        _initialize_mcp(auditor)
        _initialize_mcp(restricted)
        _verify_public_bibliography(restricted, checkpoint.ids, present = false)
        _verify_visibility_correction(auditor, restricted, checkpoint.ids, "After restart from the 1950 correction")
      }
    }
    val processRecords = Vector("server-process.json", "after-withdrawal-process.json", "after-correction-process.json")
      .map(file => parse(Files.readString(root.resolve(file))).fold(throw _, identity))
    val pids = processRecords.map(_.hcursor.get[Long]("pid").fold(throw _, identity))
    require(pids.distinct.size == 3, "The rehearsal must exercise three separate JVM processes")
    Files.writeString(root.resolve("run-result.json"), Json.obj(
      "runDirectory" -> Json.fromString(root.toString), "readiness" -> Json.True,
      "restartAfterWithdrawal" -> Json.True, "restartAfterCorrection" -> Json.True, "bothRestarts" -> Json.True,
      "processes" -> Json.arr(processRecords*),
      "inferenceEngine" -> Json.fromString(provider.engine), "inferenceProvider" -> Json.fromString(provider.component),
      "cleanup" -> Json.True, "terminal" -> Json.fromString("terminal")
    ).noSpaces)
  }

  private def _correct_while_revoked_then_stop(args: Array[String], provider: InferenceProvider,
      prepareRecorrection: Boolean = false): Unit = {
    val Fixture(root, bokroot, ids, config) = _fixture(args, Some(provider), prepareRecorrection)
    val readers = new NictMcpHttp.Readers()
    val checkpoint = _with_support_provider(config, provider) { subsystem =>
      NictMcpHttp.rehearse(subsystem, readers) { http =>
        _record_readiness(root, http)
        val auditor = http.asReader(readers.auditorToken)
        val restricted = http.asReader(readers.readerToken)
        _begin_visibility_revocation(subsystem, bokroot, readers, auditor, restricted, ids)
        val reference = _correct_revoked_colophon(subsystem, readers, auditor, restricted, ids)
        VisibilityCheckpoint("3", ids, reference, publicBibliography = false,
          auditorColophonAccess = readers.auditorHasColophonAccess)
      }
    }
    _save_checkpoint(root, checkpoint)
    println("Saved generation 3 and the revoked auditor access state before restart")
  }

  private def _restart_then_restore_revoked_correction(args: Array[String], provider: InferenceProvider): Unit = {
    val root = Path.of(args.head).toRealPath()
    val checkpoint = _read_checkpoint(root, "3", expectedAuditorAccess = false)
    val readers = new NictMcpHttp.Readers(initialAuditorColophonAccess = checkpoint.auditorColophonAccess)
    val active = _with_support_provider(_config(args, root, Some(provider)), provider) { subsystem =>
      _rebuild_public_scene(subsystem, root, checkpoint, 1950)
      NictMcpHttp.rehearse(subsystem, readers) { http =>
        _record_readiness(root, http, "after-revoked-restart-process.json")
        val auditor = http.asReader(readers.auditorToken)
        val restricted = http.asReader(readers.readerToken)
        _initialize_mcp(auditor)
        _initialize_mcp(restricted)
        require(!readers.auditorHasColophonAccess, "The saved auditor revocation must be applied before serving reads")
        println("Restarted with the auditor's colophon access still revoked")
        _verify_empty_visibility(auditor, checkpoint.ids, "Auditor still revoked after restart", Vector("3", "2", "1"))
        _verify_colophon_inputs(subsystem, restricted, checkpoint.ids, checkpoint.active,
          "after restart before restoration", generation = "3", year = 1950)
        _restore_auditor_access(readers)
        _verify_restored_correction(subsystem, auditor, restricted, checkpoint.ids, checkpoint.active)
        checkpoint.ids.recorrected.fold(checkpoint) { id =>
          val reference = _recorrect_after_restoration(subsystem, auditor, restricted, checkpoint.ids, id)
          checkpoint.copy(generation = "4", active = reference)
        }
      }
    }
    val processes = Vector("server-process.json", "after-revoked-restart-process.json")
      .map(file => parse(Files.readString(root.resolve(file))).fold(throw _, identity))
    val pids = processes.map(_.hcursor.get[Long]("pid").fold(throw _, identity))
    require(pids.distinct.size == 2, "The correction and the restoration must run in different JVM processes")
    val recorrected = active.generation == "4"
    _save_checkpoint(root, active.copy(auditorColophonAccess = readers.auditorHasColophonAccess))
    Files.writeString(root.resolve("run-result.json"), Json.obj(
      "runDirectory" -> Json.fromString(root.toString), "readiness" -> Json.True,
      "colophonCorrectedWhileRevoked" -> Json.True, "revocationPreservedOnRestart" -> Json.True,
      "restorationAfterRevokedRestart" -> Json.True, "finalSupportCount" -> Json.fromInt(if (recorrected) 1 else 0),
      "recorrectedAfterRestoration" -> Json.fromBoolean(recorrected), "finalGeneration" -> Json.fromString(active.generation),
      "auditorColophonAccessAtRestart" -> Json.fromBoolean(checkpoint.auditorColophonAccess),
      "auditorColophonAccessAfterRestoration" -> Json.fromBoolean(readers.auditorHasColophonAccess),
      "processes" -> Json.arr(processes*),
      "inferenceEngine" -> Json.fromString(provider.engine), "inferenceProvider" -> Json.fromString(provider.component),
      "cleanup" -> Json.True, "terminal" -> Json.fromString("terminal")
    ).noSpaces)
  }

  private def _save_checkpoint(root: Path, checkpoint: VisibilityCheckpoint): Unit = {
    val target = root.resolve("active-scene.json")
    val staging = root.resolve("active-scene.next.json")
    Files.writeString(staging, Json.obj(
      "generation" -> Json.fromString(checkpoint.generation),
      "publicBibliography" -> Json.fromBoolean(checkpoint.publicBibliography),
      "auditorColophonAccess" -> Json.fromBoolean(checkpoint.auditorColophonAccess),
      "original" -> Json.fromString(checkpoint.ids.original),
      "corrected" -> Json.fromString(checkpoint.ids.corrected),
      "recorrected" -> checkpoint.ids.recorrected.fold(Json.Null)(Json.fromString),
      "reprint" -> Json.fromString(checkpoint.ids.reprint),
      "activeInformation" -> Json.fromString(checkpoint.active._1),
      "activeRevision" -> Json.fromLong(checkpoint.active._2)
    ).noSpaces)
    Files.move(staging, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
  }

  private def _restart_from_recorrection(args: Array[String], provider: InferenceProvider,
      generation: String, restorePublicBibliography: Boolean = false, revokeColophonAccess: Boolean = false): Unit = {
    val root = Path.of(args.head).toRealPath()
    val checkpoint = _read_checkpoint(root, generation)
    val previousProcessFile = if (checkpoint.publicBibliography) "before-public-bibliography-restart-process.json"
      else "before-recorrected-restart-process.json"
    val previous = parse(Files.readString(root.resolve(previousProcessFile))).fold(throw _, identity)
    _write_assembly(root, root.resolve("bok"), checkpoint.ids, Some(provider), _fact_lens_version(Path.of(args(1))))
    val readers = new NictMcpHttp.Readers(initialAuditorColophonAccess = checkpoint.auditorColophonAccess)
    val currentCheckpoint = _with_support_provider(_config(args, root, Some(provider)), provider) { subsystem =>
      _rebuild_public_scene(subsystem, root, checkpoint, 1920)
      NictMcpHttp.rehearse(subsystem, readers) { http =>
        _record_readiness(root, http)
        val auditor = http.asReader(readers.auditorToken)
        val restricted = http.asReader(readers.readerToken)
        _initialize_mcp(auditor)
        _initialize_mcp(restricted)
        if (checkpoint.publicBibliography) {
          _verify_bibliography_visibility(subsystem, auditor, restricted, checkpoint, "after restart with public bibliography")
          if (revokeColophonAccess) {
            readers.revokeAuditorColophonAccess()
            val revoked = checkpoint.copy(auditorColophonAccess = readers.auditorHasColophonAccess)
            println("Revoked the auditor's fact-lens.nict.colophon.read capability on the same HTTP listener with the same token")
            _verify_bibliography_visibility(subsystem, auditor, restricted, revoked, "after auditor revocation with public bibliography")
            revoked
          } else checkpoint
        } else {
          _verify_recorrected_visibility(subsystem, auditor, restricted, checkpoint.ids, checkpoint.active,
            "after restart from recorrection")
          if (restorePublicBibliography) _restore_public_bibliography(subsystem, auditor, restricted, checkpoint)
          else checkpoint
        }
      }
    }
    val current = parse(Files.readString(root.resolve("server-process.json"))).fold(throw _, identity)
    def _process_identity_(record: Json): (Long, String) =
      (record.hcursor.get[Long]("pid").fold(throw _, identity),
        record.hcursor.get[String]("startedAt").fold(throw _, identity))
    require(_process_identity_(previous) != _process_identity_(current), "The recorrected snapshot must use a new JVM")
    if (currentCheckpoint != checkpoint) _save_checkpoint(root, currentCheckpoint)
    val auditorRevoked = checkpoint.auditorColophonAccess && !currentCheckpoint.auditorColophonAccess
    val publicSupportCount = if (currentCheckpoint.publicBibliography) 1 else 0
    val auditorSupportCount = publicSupportCount + (if (currentCheckpoint.auditorColophonAccess) 1 else 0)
    Files.writeString(root.resolve("run-result.json"), Json.obj(
      "runDirectory" -> Json.fromString(root.toString), "readiness" -> Json.True,
      "recorrectedRestart" -> Json.fromBoolean(!checkpoint.publicBibliography), "finalGeneration" -> Json.fromString(currentCheckpoint.generation),
      "publicBibliographyRestored" -> Json.fromBoolean(restorePublicBibliography),
      "publicBibliographyRestart" -> Json.fromBoolean(checkpoint.publicBibliography),
      "auditorColophonRevokedWithPublicBibliography" -> Json.fromBoolean(currentCheckpoint.publicBibliography && auditorRevoked),
      "finalSupportCount" -> Json.fromInt(auditorSupportCount),
      "publicReaderSupportCount" -> Json.fromInt(publicSupportCount),
      "auditorColophonAccessAtRestart" -> Json.fromBoolean(checkpoint.auditorColophonAccess),
      "auditorColophonAccessAfterChecks" -> Json.fromBoolean(currentCheckpoint.auditorColophonAccess),
      "processes" -> Json.arr(previous, current),
      "inferenceEngine" -> Json.fromString(provider.engine), "inferenceProvider" -> Json.fromString(provider.component),
      "cleanup" -> Json.True, "terminal" -> Json.fromString("terminal")
    ).noSpaces)
  }

  private def _restore_public_bibliography(subsystem: Subsystem, auditor: NictMcpHttp, restricted: NictMcpHttp,
      checkpoint: VisibilityCheckpoint): VisibilityCheckpoint = {
    val current = checkpoint.copy(generation = "5", publicBibliography = true)
    _publish(subsystem, current.generation, Vector("B"), current.publicBibliography)
    _verify_bibliography_visibility(subsystem, auditor, restricted, current, "after public bibliography restoration")
    current
  }

  private def _verify_bibliography_visibility(subsystem: Subsystem, auditor: NictMcpHttp, restricted: NictMcpHttp,
      current: VisibilityCheckpoint, stage: String): Unit = {
    _verify_public_bibliography(restricted, current.ids, present = true)
    _verify_current_year(subsystem, current.active, 1920)
    _verify_recorrected_colophon(subsystem, current.active)
    val publicRecords = Set(_public_record)
    val auditorRecords = if (current.auditorColophonAccess) publicRecords + current.active._1 else publicRecords
    val hiddenFromAuditor = Option.unless(current.auditorColophonAccess)(current.ids)
    val auditorLookup = _verify_supports(auditor, current.generation, auditorRecords, s"Auditor $stage", hiddenFromAuditor)
    val publicLookup = _verify_supports(restricted, current.generation, publicRecords, s"Public reader $stage", Some(current.ids))
    require(auditorLookup == publicLookup, "Both readers must select the same Fact ID and revision")
    val old = Vector("1", "2", "3", "4")
    _verify_stale_fact_reads(auditor, current.ids, s"Auditor $stage", old)
    _verify_stale_fact_reads(restricted, current.ids, s"Public reader $stage", old)
  }

  private def _read_checkpoint(root: Path, expectedGeneration: String, expectedAuditorAccess: Boolean = true): VisibilityCheckpoint = {
    val cursor = parse(Files.readString(root.resolve("active-scene.json"))).fold(throw _, identity).hcursor
    def _string_(name: String): String = cursor.get[String](name).fold(throw _, identity)
    val recorrected = cursor.get[Option[String]]("recorrected").fold(throw _, identity)
    val ids = InformationIds(_string_("original"), _string_("corrected"), _string_("reprint"), None,
      mixedVisibility = true, recorrected = recorrected)
    val checkpoint = VisibilityCheckpoint(_string_("generation"), ids,
      _string_("activeInformation") -> cursor.get[Long]("activeRevision").fold(throw _, identity),
      cursor.get[Boolean]("publicBibliography").fold(throw _, identity),
      cursor.get[Option[Boolean]]("auditorColophonAccess").fold(throw _, identity).getOrElse(true))
    val expectedId = expectedGeneration match {
      case "2" => ids.original
      case "3" => ids.corrected
      case "4" | "5" => ids.recorrected.getOrElse(throw new IllegalStateException("Missing recorrected Workbench Information ID"))
      case _ => throw new IllegalArgumentException("Unknown visibility checkpoint generation")
    }
    require(checkpoint.generation == expectedGeneration && checkpoint.publicBibliography == (expectedGeneration == "5") &&
      checkpoint.auditorColophonAccess == expectedAuditorAccess &&
      checkpoint.active._1 == expectedId && checkpoint.active._2 > 0L, "Expected the saved current visibility snapshot")
    checkpoint
  }

  private def _rebuild_public_scene(subsystem: Subsystem, root: Path, checkpoint: VisibilityCheckpoint, year: Int): Unit = {
    _verify_current_year(subsystem, checkpoint.active, year)
    _load_bok(subsystem, root.resolve("bok"))
    _publish(subsystem, checkpoint.generation, Vector("B"), checkpoint.publicBibliography)
    println(s"Rebuilt SIE generation ${checkpoint.generation} with public bibliography=${checkpoint.publicBibliography} " +
      s"and read persisted Workbench colophon ($year)")
  }

  private def _with_support_provider[A](config: BootstrapConfig, provider: InferenceProvider)
      (test: Subsystem => A): A = _with_subsystem(config) { subsystem =>
    val owner = subsystem.findComponent(ComponentId(provider.component)).collect { case x: AutoCloseable => x }
      .getOrElse(throw new IllegalStateException("The support rehearsal must own and close the provider"))
    try {
      _verify_provider(subsystem, Some(provider))
      test(subsystem)
    } finally owner.close()
  }

  private def _fixture(args: Array[String], provider: Option[InferenceProvider], prepareRecorrection: Boolean = false,
      builtinVisibility: Boolean = false): Fixture = {
    require(args.length == 7, "Expected a working directory and CARs for Fact Lens, BoK, SIE, Scraper, Workbench and Lake")
    val root = Path.of(args.head).toRealPath()
    val bokroot = Files.createDirectory(root.resolve("bok"))
    _write_bok_fixture(bokroot)
    val independent = Option.when(provider.exists(_.mode.contains("support-rehearsal")))(_entity_id("information"))
    val visibility = builtinVisibility || provider.exists(_.mode.contains("visibility-rehearsal"))
    val ids = InformationIds(_entity_id("information"), _entity_id("information"), _entity_id("information"),
      independent, visibility, Option.when(prepareRecorrection)(_entity_id("information")))
    _write_assembly(root, bokroot, ids, provider, _fact_lens_version(Path.of(args(1))))
    Fixture(root, bokroot, ids, _config(args, root, provider))
  }

  private def _config(args: Array[String], root: Path, provider: Option[InferenceProvider]): BootstrapConfig = {
    val assembly = root.resolve("assembly.yaml")
    val bokroot = root.resolve("bok")
    val archives = args.tail.map(Path.of(_)).toVector ++ provider.map(_.archive)
    val cararguments = archives.map(path => s"--component-file=${path.toRealPath()}").toArray
    BootstrapConfig(
      cwd = root,
      args = cararguments ++ Array(
        s"--textus.assembly.descriptor=$assembly",
        s"--textus.local-data.root=$root",
        s"--textus.resource.url.file.roots=$bokroot",
        s"--textus.component.org.simplemodeling.textus.knowledge-workbench.datastores.application.path=${root.resolve("workbench.db")}",
        "command"
      ),
      modeHint = Some(RunMode.Command)
    )
  }

  private def _record_readiness(root: Path, mcp: NictMcpHttp, file: String = "server-process.json"): Unit = {
    val process = ProcessHandle.current()
    Files.writeString(root.resolve(file), Json.obj(
      "endpoint" -> Json.fromString(mcp.endpoint.toString),
      "pid" -> Json.fromLong(process.pid()),
      "startedAt" -> Json.fromString(process.info().startInstant().orElseThrow().toString)
    ).noSpaces)
    println(s"CNCF HTTP endpoint: ${mcp.endpoint} (JVM ${process.pid()})")
  }

  private def _verify_provider(subsystem: Subsystem, provider: Option[InferenceProvider]): Unit = {
    given ExecutionContext = ExecutionContext.create()
    val contract = SpiContract(InferenceEngine.contractname, classOf[InferenceEngine])
    val socket = SpiSocketRef(_component_name, "default", contract.name)
    val binding = subsystem.componentApiResolver.resolveBinding(contract, ComponentSelector(), Some(socket)).TAKE
    val engine = provider.fold("builtin")(_.engine)
    val component = provider.fold(_component_name)(_.component)
    require(binding.provider.component == component && binding.selection.engine.contains(engine) &&
      binding.selection.mode == provider.flatMap(_.mode),
      s"Fact Lens must bind $component with engine=$engine")
    provider.foreach { selected =>
      val loaded = subsystem.findComponent(ComponentId(component)).getOrElse(
        throw new IllegalStateException("Expected the provider CAR component"))
      require(loaded.origin.label != "builtin" && binding.metadata.instanceId == loaded.instanceId,
        "Expected the selected packaged inference provider instance")
      println(s"Inference provider CAR: ${loaded.getClass.getProtectionDomain.getCodeSource.getLocation} (${selected.archive.getFileName})")
    }
    println(s"Fact Lens inference-engine SPI: ${binding.provider.component}, engine=$engine, instance=${binding.provider.instanceId}")
  }

  private def _with_subsystem[A](config: BootstrapConfig)(test: Subsystem => A): A = {
    val handle = CncfBootstrap.initialize(config).TAKE
    try test(handle.subsystem)
    finally handle.close()
  }

  private def _load_bok(subsystem: Subsystem, bokroot: Path): Unit = {
    val admitted = _call(subsystem, "Bok", "BokRetrieval", "replaceKnowledgeSource", "source" -> Record.data(
      "sourceId" -> _bok_source, "datasetId" -> _bok_source, "generation" -> "nict-bok-1",
      "resource" -> bokroot.toUri.toString
    ))
    require(admitted.hcursor.get[String]("status").contains("complete"), "BoK fixture was not admitted")
  }

  private def _initialize_mcp(mcp: NictMcpHttp): Unit = {
    val protocol = McpProtocolRevision.PREFERRED.print
    val initialize = Json.obj("jsonrpc" -> Json.fromString("2.0"), "id" -> Json.fromString("initialize"),
      "method" -> Json.fromString("initialize"), "params" -> Json.obj("protocolVersion" -> Json.fromString(protocol)))
    val initialized = mcp.post(initialize, None).get
    require(initialized.hcursor.downField("result").get[String]("protocolVersion").contains(protocol),
      "MCP must accept the requested protocol version")
    val notification = Json.obj("jsonrpc" -> Json.fromString("2.0"), "method" -> Json.fromString("notifications/initialized"))
    require(mcp.post(notification, Some(protocol), expectedStatus = 202).isEmpty,
      "MCP must accept the initialized notification with an empty body")
    val catalog = _rpc(mcp, "tools/list", Json.obj()).hcursor.get[Vector[Json]]("tools").fold(throw _, identity)
    val tools = catalog.flatMap(_.hcursor.get[String]("name").toOption).toSet
    val expected = Set("searchFacts", "getFact", "explainFact").map(_tool_name) ++
      Set(_sie_tool + "query", _sie_tool + "explain", _workbench_search, _workbench_detail)
    require(tools == expected, "Expected only the rehearsal Fact Lens, SIE and Workbench reads")
  }

  private def _rehearse(subsystem: Subsystem, bokroot: Path, http: NictMcpHttp,
      readers: NictMcpHttp.Readers, ids: InformationIds): Correction = {
    val names = Set("Bok", "SemanticIntegrationEngine", "KnowledgeWorkbench", "FactLens")
    val loaded = subsystem.components.map(_.componentId.name).toSet
    require(names.forall(name => loaded(s"org.simplemodeling.textus.$name")), "All four components must be loaded")
    println("BoK, SIE, Workbench and Fact Lens loaded (Scraper and Lake support their dependencies)")
    _load_bok(subsystem, bokroot)
    val original = _admit_year(subsystem, "B", 1920, 1, ids.original)
    val reprint = _admit_year(subsystem, "B-reprint", 1950, 1, ids.reprint)
    _publish(subsystem, "1")

    val mcp = http.asReader(readers.auditorToken)
    val restricted = http.asReader(readers.readerToken)
    _initialize_mcp(mcp)
    _initialize_mcp(restricted)

    val searchargs = Json.obj("concept" -> Json.fromString(_topic))
    val before = _tool(mcp, "searchFacts", searchargs)
    val items = before.hcursor.get[Vector[Json]]("items").fold(throw _, identity)
    require(items.map(_.hcursor.get[String]("edition_id").toOption) == Vector(Some("B")), "Only edition B should qualify")
    val selected = items.head.hcursor
    val lookup = Json.obj("id" -> selected.downField("id").focus.get, "revision" -> selected.downField("revision").focus.get)
    val detail = _tool(mcp, "getFact", lookup)
    val proof = _tool(mcp, "explainFact", lookup)
    require(detail == items.head && detail.hcursor.get[Int]("publication_year").contains(1920), "Expected the 1920 detail")
    require(proof.hcursor.get[String]("concept_id").contains(_term_id) &&
      proof.hcursor.get[String]("rule").contains("edition-before-1945") &&
      proof.hcursor.get[String]("rule_version").contains("1"), "Expected the actual BoK concept and inference rule")
    val premises = proof.hcursor.get[Vector[Json]]("premises").fold(throw _, identity)
    require(premises.flatMap(_.hcursor.get[String]("record_id").toOption).toSet == Set("nict-chapter-B", original._1) &&
      premises.exists(premise => premise.hcursor.get[String]("record_id").contains(original._1) &&
        premise.hcursor.get[Long]("revision").contains(original._2) &&
        premise.hcursor.get[String]("passage").contains("刊年：1920年")), "Expected chapter and admitted colophon evidence")
    println(s"Before correction / searchFacts: ${before.noSpaces}")
    println(s"Before correction / getFact: ${detail.noSpaces}")
    println(s"Before correction / explainFact: ${proof.noSpaces}")

    val empty = Json.obj("items" -> Json.arr())
    val absent = Json.obj("status" -> Json.fromString("not-found"))
    val readerresults = Vector(
      ("searchFacts", searchargs, empty),
      ("getFact", lookup, absent),
      ("explainFact", lookup, absent)
    )
    readerresults.foreach { case (operation, arguments, expected) =>
      val response = _tool(restricted, operation, arguments)
      require(response == expected, s"Restricted reader must receive only the empty result for $operation")
      println(s"Restricted reader before correction / $operation: ${response.noSpaces}")
    }
    require(_tool(mcp, "explainFact", lookup) == proof, "Authorized proof must remain visible after the restricted-reader checks")
    _verify_public_sie(restricted, ids, "before correction")
    _verify_workbench(mcp, restricted, ids, Vector(original._1 -> 1920), "before correction")
    val anonymouscall = Json.obj(
      "jsonrpc" -> Json.fromString("2.0"), "id" -> Json.fromString("unauthenticated"),
      "method" -> Json.fromString("tools/call"), "params" -> Json.obj(
        "name" -> Json.fromString(_tool_name("getFact")), "arguments" -> lookup
      )
    )
    require(http.post(anonymouscall, Some(McpProtocolRevision.PREFERRED.print), expectedStatus = 401).isEmpty,
      "The HTTP endpoint must require reader authentication")

    val corrected = _admit_year(subsystem, "B", 1950, 2, ids.corrected)
    _publish(subsystem, "2")
    val projected = _call(subsystem, "SemanticIntegrationEngine", "KnowledgeFederation", "queryDataset",
      "sourceId" -> _dataset_id, "text" -> _topic, "limit" -> 8)
    val candidates = projected.hcursor.get[Vector[Json]]("results").fold(throw _, identity).map { candidate =>
      val cursor = candidate.hcursor
      val metadata = parse(cursor.get[String]("metadata").fold(throw _, identity)).fold(throw _, identity).hcursor
      require(metadata.downField("federation").get[String]("generation").contains("2"),
        "All current SIE candidate pointers must come from the corrected generation")
      cursor.get[String]("documentId").fold(throw _, identity) ->
        metadata.downField("domain").get[String]("editionId").fold(throw _, identity)
    }
    require(candidates.size == 2 && candidates.toMap ==
      Map("nict-chapter-B" -> "B", "nict-chapter-B-reprint" -> "B-reprint"),
      "Both public chapters should remain searchable after correction")
    _verify_current_year(subsystem, corrected)
    val old = _call(subsystem, "KnowledgeWorkbench", "Information", "getInformation", "id" -> original._1)
    require(old.hcursor.downField("information").downField("target").get[String]("content").contains("刊年：1920年"),
      "The original immutable Information should still exist in Workbench")
    println(s"Correction: SIE generation 2 references Workbench ${corrected._1} revision ${corrected._2} (1950)")
    _verify_withdrawn(mcp, lookup, "After correction")
    _verify_public_sie(restricted, ids, "after correction")
    _verify_workbench(mcp, restricted, ids, Vector(original._1 -> 1920, corrected._1 -> 1950), "after correction")
    Correction(lookup, corrected, reprint)
  }

  private def _verify_current_year(subsystem: Subsystem, reference: (String, Long), year: Int = 1950): Unit = {
    val (informationid, revision) = reference
    val response = _call(subsystem, "KnowledgeWorkbench", "Information", "getInformation", "id" -> informationid).hcursor
    val information = response.downField("information")
    require(response.get[Long]("revision").contains(revision) &&
      information.get[String]("id").contains(informationid) &&
      information.downField("target").get[String]("content").contains(s"刊年：${year}年"),
      s"Expected persisted $year passage for $informationid at revision $revision")
  }

  private def _rehearse_supports(subsystem: Subsystem, bokroot: Path, auditor: NictMcpHttp,
      restricted: NictMcpHttp, ids: InformationIds): Unit = {
    _load_bok(subsystem, bokroot)
    val independentid = ids.independent.getOrElse(throw new IllegalStateException("Expected a second Workbench source"))
    _admit_year(subsystem, "B", 1920, 1, ids.original)
    _admit_year(subsystem, "B", 1920, 1, independentid, Some("nict-library-entry-B"))
    _initialize_mcp(auditor)
    _initialize_mcp(restricted)

    _publish(subsystem, "1", Vector("B"))
    val both = _verify_supports(auditor, "1", Set(ids.original, independentid))
    require(_tool(restricted, "explainFact", both) == Json.obj("status" -> Json.fromString("not-found")),
      "The restricted reader must not see the session's support records")

    _publish(subsystem, "2", Vector("B"))
    val remaining = _verify_supports(auditor, "2", Set(ids.original))
    require(remaining.hcursor.get[String]("id") == both.hcursor.get[String]("id"),
      "Withdrawing one source must leave the same selection ID")
    val archived = _call(subsystem, "KnowledgeWorkbench", "Information", "getInformation", "id" -> independentid)
    require(archived.hcursor.downField("information").get[String]("id").contains(independentid),
      "Withdraw the supporting premise while preserving the historical Information")

    val corrected = _admit_year(subsystem, "B", 1950, 3, ids.corrected)
    _verify_current_year(subsystem, corrected)
    _publish(subsystem, "3", Vector("B"))
    _verify_withdrawn(auditor, remaining, "After final support correction", "3")
  }

  private def _rehearse_visibility(subsystem: Subsystem, bokroot: Path, auditor: NictMcpHttp,
      restricted: NictMcpHttp, ids: InformationIds): Unit = {
    _start_visibility(subsystem, bokroot, auditor, restricted, ids)
    _publish(subsystem, "2", Vector("B"))
    _verify_visibility_withdrawal(auditor, restricted, ids, "After public support withdrawal")

    val corrected = _admit_year(subsystem, "B", 1950, 3, ids.corrected)
    _verify_current_year(subsystem, corrected)
    _publish(subsystem, "3", Vector("B"))
    _verify_visibility_correction(auditor, restricted, ids, "After final support correction")
  }

  private def _rehearse_revocation(subsystem: Subsystem, bokroot: Path, readers: NictMcpHttp.Readers,
      auditor: NictMcpHttp, restricted: NictMcpHttp, ids: InformationIds, change: ColophonAccessChange): Unit = {
    val original = _begin_visibility_revocation(subsystem, bokroot, readers, auditor, restricted, ids)

    val corrected = Option.when(change == ColophonAccessChange.CorrectWhileRevokedThenRestore) {
      _correct_revoked_colophon(subsystem, readers, auditor, restricted, ids)
    }

    if (change != ColophonAccessChange.Revoke) {
      _restore_auditor_access(readers)
      corrected match {
        case Some(reference) =>
          _verify_restored_correction(subsystem, auditor, restricted, ids, reference)
        case None =>
          _verify_supports(auditor, "2", Set(ids.original), "Auditor after restoration")
          val absent = Json.obj("status" -> Json.fromString("not-found"))
          Vector("getFact", "explainFact").foreach { operation =>
            require(_tool(auditor, operation, _visibility_lookup("1")) == absent,
              "Restoring the colophon permission must not restore the old public proof")
          }
          _verify_withdrawn(restricted, _visibility_lookup("1"), "Public reader after auditor restoration", "2", Some(ids))
          _verify_colophon_inputs(subsystem, restricted, ids, original, "after restoration")
      }
    }
  }

  private def _begin_visibility_revocation(subsystem: Subsystem, bokroot: Path, readers: NictMcpHttp.Readers,
      auditor: NictMcpHttp, restricted: NictMcpHttp, ids: InformationIds): (String, Long) = {
    val original = _start_visibility(subsystem, bokroot, auditor, restricted, ids)
    _publish(subsystem, "2", Vector("B"))
    _verify_visibility_withdrawal(auditor, restricted, ids, "Before revoking the auditor's colophon access")

    readers.revokeAuditorColophonAccess()
    println("Revoked the auditor's fact-lens.nict.colophon.read capability on the same HTTP listener")
    _verify_empty_visibility(auditor, ids, "Auditor after revocation", Vector("2", "1"))
    _verify_withdrawn(restricted, _visibility_lookup("1"), "Public reader after auditor revocation", "2", Some(ids))
    _verify_colophon_inputs(subsystem, restricted, ids, original, "after revocation")
    original
  }

  private def _correct_revoked_colophon(subsystem: Subsystem, readers: NictMcpHttp.Readers,
      auditor: NictMcpHttp, restricted: NictMcpHttp, ids: InformationIds): (String, Long) = {
    require(!readers.auditorHasColophonAccess, "Apply the correction while the auditor is still revoked")
    val reference = _admit_year(subsystem, "B", 1950, 3, ids.corrected)
    _publish(subsystem, "3", Vector("B"))
    _verify_colophon_inputs(subsystem, restricted, ids, reference, "after correcting while access was revoked",
      generation = "3", year = 1950)
    _verify_empty_visibility(auditor, ids, "Auditor still revoked after correction", Vector("3", "2", "1"))
    reference
  }

  private def _restore_auditor_access(readers: NictMcpHttp.Readers): Unit = {
    readers.restoreAuditorColophonAccess()
    println("Restored the auditor's fact-lens.nict.colophon.read capability on the same HTTP listener and token")
  }

  private def _verify_restored_correction(subsystem: Subsystem, auditor: NictMcpHttp, restricted: NictMcpHttp,
      ids: InformationIds, reference: (String, Long)): Unit = {
    val revisions = Vector("2", "1", "3")
    _verify_empty_visibility(auditor, ids, "Auditor restored after correction", revisions)
    _verify_empty_visibility(restricted, ids, "Public reader after corrected auditor restoration", revisions)
    _verify_colophon_inputs(subsystem, restricted, ids, reference, "after restoration following correction",
      generation = "3", year = 1950)
  }

  private def _recorrect_after_restoration(subsystem: Subsystem, auditor: NictMcpHttp, restricted: NictMcpHttp,
      ids: InformationIds, informationId: String): (String, Long) = {
    require(informationId != ids.original && informationId != ids.corrected, "The recorrection requires a new Information ID")
    val reference = _admit_year(subsystem, "B", 1920, 4, informationId, Some(_recorrection_evidence))
    _publish(subsystem, "4", Vector("B"))
    _verify_recorrected_visibility(subsystem, auditor, restricted, ids, reference, "after recorrection")
    reference
  }

  private def _verify_recorrected_visibility(subsystem: Subsystem, auditor: NictMcpHttp, restricted: NictMcpHttp,
      ids: InformationIds, reference: (String, Long), stage: String): Unit = {
    _verify_colophon_inputs(subsystem, restricted, ids, reference, stage, generation = "4", year = 1920)
    _verify_recorrected_colophon(subsystem, reference)
    _verify_supports(auditor, "4", Set(reference._1), s"Auditor $stage")
    println(s"The generation 4 explanation $stage cites only the new Workbench colophon as year evidence")
    val old = Vector("1", "2", "3")
    _verify_stale_fact_reads(auditor, ids, s"Auditor $stage", old)
    _verify_empty_visibility(restricted, ids, s"Public reader $stage", old :+ "4")
  }

  private def _verify_recorrected_colophon(subsystem: Subsystem, reference: (String, Long)): Unit = {
    val record = _call(subsystem, "KnowledgeWorkbench", "Information", "getInformation", "id" -> reference._1)
    val evidence = record.hcursor.downField("information").downField("target")
      .get[Vector[Json]]("evidenceRefs").fold(throw _, identity)
    require(evidence.size == 1 && evidence.exists(source =>
      source.hcursor.get[String]("id").contains(_recorrection_evidence) &&
        source.hcursor.get[String]("revision").contains("4")),
      "The selected Workbench Information must carry the new colophon evidence at revision 4")
  }

  private def _verify_stale_fact_reads(mcp: NictMcpHttp, ids: InformationIds, stage: String, revisions: Vector[String]): Unit = {
    val absent = Json.obj("status" -> Json.fromString("not-found"))
    revisions.foreach { revision =>
      Vector("getFact", "explainFact").foreach { operation =>
        val reply = _tool_reply(mcp, _tool_name(operation), _visibility_lookup(revision))
        _verify_no_colophon(reply, ids, s"$stage, old revision $revision")
        val result = _tool_content(reply, operation)
        require(result == absent, s"$operation must not return revision $revision of the re-derived selection")
        println(s"$stage / $operation (old revision $revision): ${result.noSpaces}")
      }
    }
  }

  private def _verify_empty_visibility(mcp: NictMcpHttp, ids: InformationIds, stage: String, revisions: Vector[String]): Unit = {
    def _check_(operation: String, arguments: Json, expected: Json): Unit = {
      val reply = _tool_reply(mcp, _tool_name(operation), arguments)
      _verify_no_colophon(reply, ids, s"$stage $operation")
      val result = _tool_content(reply, operation)
      require(result == expected, s"$stage must receive the empty result for $operation")
      println(s"$stage / $operation: ${result.noSpaces}")
    }
    val absent = Json.obj("status" -> Json.fromString("not-found"))
    // Replay the detail and proof directly before a search can reconcile the Drools session.
    Vector("explainFact", "getFact").foreach { operation =>
      revisions.foreach(revision => _check_(operation, _visibility_lookup(revision), absent))
    }
    _check_("searchFacts", Json.obj("concept" -> Json.fromString(_topic)), Json.obj("items" -> Json.arr()))
  }

  private def _verify_colophon_inputs(subsystem: Subsystem, restricted: NictMcpHttp, ids: InformationIds,
      reference: (String, Long), stage: String, generation: String = "2", year: Int = 1920): Unit = {
    val dataset = _call(subsystem, "SemanticIntegrationEngine", "KnowledgeFederation", "inspectDataset",
      "sourceId" -> _dataset_id, "datasetId" -> _dataset_id)
    require(dataset.hcursor.get[String]("generation").contains(generation), s"Expected SIE generation $generation $stage")
    _verify_public_bibliography(restricted, ids, present = false)
    _verify_current_year(subsystem, reference, year)
    println(s"Current inputs $stage: SIE generation $generation without public bibliography, Workbench colophon still $year")
  }

  private def _start_visibility(subsystem: Subsystem, bokroot: Path, auditor: NictMcpHttp,
      restricted: NictMcpHttp, ids: InformationIds): (String, Long) = {
    _load_bok(subsystem, bokroot)
    val original = _admit_year(subsystem, "B", 1920, 1, ids.original)
    _initialize_mcp(auditor)
    _initialize_mcp(restricted)

    _publish(subsystem, "1", Vector("B"), publicBibliography = true)
    _verify_public_bibliography(restricted, ids, present = true)
    val both = _verify_supports(auditor, "1", Set(ids.original, _public_record), "Auditor")
    val public = _verify_supports(restricted, "1", Set(_public_record), "Public reader", Some(ids))
    require(both == public, "Both readers must see the same selection identity while public support is active")
    original
  }

  private def _verify_visibility_withdrawal(auditor: NictMcpHttp, restricted: NictMcpHttp,
      ids: InformationIds, stage: String): Unit = {
    _verify_public_bibliography(restricted, ids, present = false)
    val old = _visibility_lookup("1")
    _verify_withdrawn(restricted, old, s"$stage · Public reader", "2", Some(ids))
    _verify_supports(auditor, "2", Set(ids.original), s"$stage · Auditor")
    Vector("getFact", "explainFact").foreach { operation =>
      require(_tool(auditor, operation, old) == Json.obj("status" -> Json.fromString("not-found")),
        s"$stage must not return the auditor's old public-support revision")
    }
  }

  private def _verify_visibility_correction(auditor: NictMcpHttp, restricted: NictMcpHttp,
      ids: InformationIds, stage: String): Unit = {
    Vector("1", "2").foreach { revision =>
      val lookup = _visibility_lookup(revision)
      _verify_withdrawn(auditor, lookup, s"$stage · Auditor · prior revision $revision", "3")
      _verify_withdrawn(restricted, lookup, s"$stage · Public reader · prior revision $revision", "3", Some(ids))
    }
  }

  private def _visibility_lookup(revision: String): Json =
    Json.obj("id" -> Json.fromString("B:selected"), "revision" -> Json.fromString(revision))

  private def _verify_public_bibliography(mcp: NictMcpHttp, ids: InformationIds, present: Boolean): Unit = {
    val response = _tool_reply(mcp, _sie_tool + "query", Json.obj("text" -> Json.fromString(_topic),
      "sourceId" -> Json.fromString(_dataset_id), "registerKnowledgeSpace" -> Json.False))
    _verify_no_values(response, ids.restrictedValues ++ Vector("刊年：1920年", "1950", "奥付"), "SIE public bibliography")
    val results = _tool_content(response, "SIE public bibliography").hcursor.get[Vector[Json]]("results").fold(throw _, identity)
    val candidates = results.flatMap(_.hcursor.get[String]("documentId").toOption).toSet
    require(candidates.contains("nict-chapter-B") && candidates.contains(_public_record) == present,
      "The public SIE query must agree with the expected bibliography visibility")
    println(s"Public SIE bibliography present: $present")
  }

  private def _fact_response(mcp: NictMcpHttp, operation: String, args: Json, hidden: Option[InformationIds]): Json =
    hidden match {
      case None => _tool(mcp, operation, args)
      case Some(ids) =>
        val response = _tool_reply(mcp, _tool_name(operation), args)
        _verify_no_values(response, ids.restrictedValues ++ Vector("刊年：1920年", "1950", "奥付"),
          s"Fact Lens public reader $operation", Set("B:year"))
        _tool_content(response, operation)
    }

  private def _verify_supports(mcp: NictMcpHttp, revision: String, expectedRecords: Set[String],
      reader: String = "Auditor", hidden: Option[InformationIds] = None): Json = {
    val lookup = _visibility_lookup(revision)
    // Probe the known proof before any search can reconcile the reader's Drools session.
    val proof = _fact_response(mcp, "explainFact", lookup, hidden).hcursor
    val search = _fact_response(mcp, "searchFacts", Json.obj("concept" -> Json.fromString(_topic)), hidden)
    val item = Json.obj("id" -> Json.fromString("B:selected"), "revision" -> Json.fromString(revision),
      "edition_id" -> Json.fromString("B"), "publication_year" -> Json.fromInt(1920))
    require(search.hcursor.get[Vector[Json]]("items").contains(Vector(item)), "Expected one B selection at 1920")
    require(_fact_response(mcp, "getFact", lookup, hidden) == item, "Search and detail must agree on the surviving selection")
    require(proof.get[String]("id").contains("B:selected") && proof.get[String]("revision").contains(revision) &&
      proof.get[String]("rule").contains("edition-before-1945") &&
      proof.get[String]("rule_version").contains("2"), "Expected the independent-support survey rule")
    val supports = proof.get[Vector[Json]]("supports").fold(throw _, identity)
    val records = supports.map { support =>
      val premises = support.hcursor.get[Vector[Json]]("premises").fold(throw _, identity)
      require(premises.size == 2 && premises.exists(_.hcursor.get[String]("record_id").contains("nict-chapter-B")),
        "Each support must cite the chapter and one independent year source")
      val year = premises.find(p => !p.hcursor.get[String]("record_id").contains("nict-chapter-B"))
        .getOrElse(throw new IllegalStateException("Missing 1920 year premise"))
      val id = year.hcursor.get[String]("record_id").fold(throw _, identity)
      val passage = if (id == _public_record) _public_passage else "刊年：1920年"
      val sourceRevision = if (id == _public_record) revision.toLong else 1L
      require(year.hcursor.get[Long]("revision").contains(sourceRevision) && year.hcursor.get[String]("passage").contains(passage),
        "Expected the passage and revision of the admitted year source")
      id
    }
    require(supports.size == expectedRecords.size && records.toSet == expectedRecords,
      "Fact Lens must return just the active support records")
    val flat = proof.get[Vector[Json]]("premises").fold(throw _, identity)
      .flatMap(_.hcursor.get[String]("record_id").toOption).toSet
    require(flat == (expectedRecords + "nict-chapter-B"), "No withdrawn record may remain in the flattened premises")
    println(s"$reader · Fact Lens generation $revision: B:selected (1920), current independent supports=${supports.size}")
    lookup
  }

  private def _verify_withdrawn(mcp: NictMcpHttp, lookup: Json, stage: String, currentrevision: String = "2",
      hidden: Option[InformationIds] = None): Unit = {
    val searchargs = Json.obj("concept" -> Json.fromString(_topic))
    val after = _fact_response(mcp, "searchFacts", searchargs, hidden)
    require(after == Json.obj("items" -> Json.arr()), s"$stage search must be empty")
    println(s"$stage / searchFacts: ${after.noSpaces}")
    val absent = Json.obj("status" -> Json.fromString("not-found"))
    Vector("getFact", "explainFact").foreach { operation =>
      val replay = _fact_response(mcp, operation, lookup, hidden)
      val currentlookup = lookup.mapObject(_.add("revision", Json.fromString(currentrevision)))
      require(replay == absent && _fact_response(mcp, operation, currentlookup, hidden) == absent,
        s"$stage $operation must withhold the previous claim for both revisions")
      println(s"$stage / $operation (old ID and revision): ${replay.noSpaces}")
    }
  }

  private def _entity_id(kind: String): String =
    EntityId.restore("major", "minor", EntityCollectionId("major", "minor", kind),
      _instant, UUID.randomUUID().toString.replace("-", "")).TAKE.print

  private def _admit_year(subsystem: Subsystem, editionid: String, year: Int, generation: Int,
      informationid: String, evidenceid: Option[String] = None): (String, Long) = {
    val admitted = _call(subsystem, "KnowledgeWorkbench", "Information", "admitInformation",
      "id" -> informationid, "candidateId" -> _entity_id("information_candidate"), "candidateRevision" -> 1L,
      "approval" -> Record.data("actor" -> NictMcpHttp.auditorId, "occurredAt" -> _instant.toString,
        "reason" -> "Fictional sample admission for the NICT rehearsal"),
      "target" -> Record.data("content" -> s"刊年：${year}年", "context" -> editionid,
        "evidenceRefs" -> Vector(Record.data("id" -> evidenceid.getOrElse(s"nict-colophon-$editionid"), "kind" -> "fixture",
          "revision" -> generation.toString, "retrievalState" -> "available"))))
    val revision = admitted.hcursor.get[Long]("revision").fold(throw _, identity)
    require(revision == 1L, "A newly admitted fixture Information must start at revision one")
    informationid -> revision
  }

  private def _publish(subsystem: Subsystem, generation: String, editions: Vector[String] = Vector("B", "B-reprint"),
      publicBibliography: Boolean = false): Unit = {
    val dataset = _dataset_id
    val chapters = editions.map { editionid =>
      val chapter = "章題「潮汐」"
      val metadata = Json.obj("editionId" -> Json.fromString(editionid), "conceptId" -> Json.fromString(_term_id),
        "chapter" -> Json.fromString(chapter))
      Record.data("id" -> s"nict-chapter-$editionid", "sourceId" -> dataset,
        "content" -> s"海辺の記録 $chapter", "metadata" -> metadata.noSpaces)
    }
    val bibliography = Option.when(publicBibliography) {
      val metadata = Json.obj("kind" -> Json.fromString("public-publication-year"),
        "editionId" -> Json.fromString("B"), "conceptId" -> Json.fromString(_term_id),
        "year" -> Json.fromInt(1920), "passage" -> Json.fromString(_public_passage))
      Record.data("id" -> _public_record, "sourceId" -> dataset, "content" -> s"$_topic $_public_passage",
        "metadata" -> metadata.noSpaces)
    }
    val statements = editions.flatMap { editionid =>
      val edition = s"urn:textus:nict:edition:$editionid"
      Vector(
        Record.data("id" -> s"chapter-edition-$editionid", "subject" -> s"urn:textus:nict:chapter:$editionid",
          "predicate" -> "urn:textus:nict:in-edition", "objectValue" -> edition, "objectType" -> "iri"),
        Record.data("id" -> s"edition-title-$editionid", "subject" -> edition,
          "predicate" -> "urn:textus:nict:title", "objectValue" -> s"海辺の記録 $editionid", "objectType" -> "literal")
      )
    }
    val result = _call(subsystem, "SemanticIntegrationEngine", "KnowledgeFederation", "replaceDataset",
      "datasetId" -> dataset, "sourceId" -> dataset, "generation" -> generation,
      "documents" -> (chapters ++ bibliography), "assertions" -> statements)
    require(result.hcursor.get[String]("state").contains("complete"), "Expected complete SIE replacement")
  }

  private def _verify_public_sie(mcp: NictMcpHttp, ids: InformationIds, stage: String): Unit = {
    val query = Json.obj("text" -> Json.fromString(_topic), "includeRdf" -> Json.True,
      "includeKnowledgeFrame" -> Json.True, "registerKnowledgeSpace" -> Json.False)
    val searches = Vector("unscoped" -> query, "source-scoped" ->
      query.mapObject(_.add("sourceId", Json.fromString(_dataset_id))))
    searches.foreach { case (scope, arguments) =>
      val result = _public_sie_call(mcp, "query", arguments, ids)
      val documents = result.hcursor.get[Vector[Json]]("results").fold(throw _, identity)
        .flatMap(_.hcursor.get[String]("documentId").toOption).toSet
      require(Set("nict-chapter-B", "nict-chapter-B-reprint").subsetOf(documents),
        s"SIE $scope search must return both public chapters")
      println(s"Direct SIE $scope query $stage: both chapters; no restricted content or metadata")
    }
    val details = Vector("chapter" -> "urn:textus:nict:in-edition", "edition" -> "urn:textus:nict:title")
    details.foreach { case (kind, predicate) =>
      val result = _public_sie_call(mcp, "explain", Json.obj(
        "entityType" -> Json.fromString(kind), "id" -> Json.fromString(s"urn:textus:nict:$kind:B"),
        "includeKnowledgeFrame" -> Json.True, "registerKnowledgeSpace" -> Json.False
      ), ids)
      val chunks = result.hcursor.get[Vector[Json]]("results").fold(throw _, identity)
      require(chunks.exists(_.hcursor.get[String]("text").toOption.exists(_.contains(predicate))),
        s"SIE must return a real public $kind assertion")
      println(s"Direct SIE $kind explain $stage: public assertion; no restricted content or metadata")
    }
  }

  private def _public_sie_call(mcp: NictMcpHttp, operation: String, arguments: Json, ids: InformationIds): Json = {
    val response = _tool_reply(mcp, _sie_tool + operation, arguments)
    _verify_no_colophon(response, ids, s"SIE $operation")
    _tool_content(response, s"SIE $operation")
  }

  private def _verify_workbench(auditor: NictMcpHttp, restricted: NictMcpHttp, ids: InformationIds,
      records: Vector[(String, Int)], stage: String): Unit = {
    val query = Json.obj("query.includeTotal" -> Json.True)
    val visible = _tool_content(_tool_reply(auditor, _workbench_search, query), "Workbench auditor search")
    val results = visible.hcursor.get[Vector[Json]]("data").fold(throw _, identity)
    val visibleids = results.map(_.hcursor.get[String]("id").fold(throw _, identity)).toSet
    require(visibleids == (records.map(_._1).toSet + ids.reprint) &&
      visible.hcursor.get[Int]("totalCount").contains(results.size), "Auditor should find the admitted Workbench records")
    println(s"Direct Workbench auditor search $stage: admitted records and visible total")

    val filtered = _tool_reply(restricted, _workbench_search, query)
    _verify_no_colophon(filtered, ids, "Workbench restricted search")
    val search = _tool_content(filtered, "Workbench restricted search").hcursor
    require(search.get[Vector[Json]]("data").contains(Vector.empty) && search.get[Int]("fetchedCount").contains(0) &&
      search.get[Int]("totalCount").contains(0), "Restricted Workbench search must return no records and zero counts")
    println(s"Direct Workbench restricted search $stage: no records, total zero, no restricted content or metadata")

    def _detail_(reader: NictMcpHttp, id: String): Json =
      _tool_reply(reader, _workbench_detail, Json.obj("id" -> Json.fromString(id)))

    val missing = _detail_(restricted, _entity_id("information"))
    require(_tool_content(missing, "Workbench missing detail", failed = true) ==
      Json.obj("status" -> Json.fromString("not-found")), "Workbench must return an opaque not-found for an absent ID")
    records.foreach { case (id, year) =>
      val detail = _tool_content(_detail_(auditor, id), "Workbench auditor detail").hcursor
      val information = detail.downField("information")
      val target = information.downField("target")
      val evidence = target.get[Vector[Json]]("evidenceRefs").fold(throw _, identity)
      require(information.get[String]("id").contains(id) && detail.get[Long]("revision").contains(1L) &&
        target.get[String]("context").contains("B") && target.get[String]("content").contains(s"刊年：${year}年") &&
        evidence.exists(_.hcursor.get[String]("id").contains("nict-colophon-B")), "Auditor should receive the actual colophon and evidence")
      println(s"Direct Workbench auditor detail $stage: expected B colophon, revision, and evidence")

      val hidden = _detail_(restricted, id)
      _verify_no_colophon(hidden, ids, "Workbench restricted detail")
      require(hidden == missing, "Workbench must give the same response for a restricted or absent Information ID")
      println(s"Direct Workbench restricted detail $stage: known ID returns not-found with no restricted content or metadata")
    }
  }

  private def _verify_no_colophon(response: Json, ids: InformationIds, label: String): Unit = {
    val forbidden = ids.restrictedValues ++ Vector(
      "1920", "1950", "奥付", "刊年", "informationId", "information_id", "informationRevision", "information_revision",
      "B:year", "B:selected"
    )
    _verify_no_values(response, forbidden, label)
  }

  private def _verify_no_values(response: Json, forbidden: Vector[String], label: String,
      exact: Set[String] = Set.empty): Unit = {
    def _check_(value: Json): Unit = value.fold(
      (), _ => (), number => require(!forbidden.contains(number.toString), s"Restricted number in $label response"),
      text => {
        require(!exact(text) && !forbidden.exists(text.contains), s"Restricted value in $label response")
        val trimmed = text.trim
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) parse(trimmed).toOption.foreach(_check_)
      },
      items => items.foreach(_check_),
      fields => fields.toVector.foreach { case (key, item) =>
        require(!exact(key) && !forbidden.exists(key.contains), s"Restricted field in $label response")
        _check_(item)
      }
    )
    _check_(response)
  }

  private def _tool_reply(mcp: NictMcpHttp, name: String, arguments: Json): Json =
    _rpc_reply(mcp, "tools/call", Json.obj("name" -> Json.fromString(name), "arguments" -> arguments))

  private def _tool_content(response: Json, label: String, failed: Boolean = false): Json = {
    val result = response.hcursor.downField("result")
    require(result.get[Boolean]("isError").contains(failed), s"Unexpected MCP tool outcome for $label")
    val content = result.downField("content").downN(0).get[String]("text").fold(throw _, identity)
    parse(content).fold(throw _, identity)
  }

  private def _call(subsystem: Subsystem, component: String, service: String, operation: String,
      properties: (String, Any)*): Json = {
    val request = Request.of(component = s"org.simplemodeling.textus.$component", service = service, operation = operation,
      properties = properties.toList.map((name, value) => Property(name, value, None)))
    subsystem.executeOperationResponse(request).TAKE match {
      case OperationResponse.RecordResponse(record) => parse(record.toJsonString).fold(throw _, identity)
      case other => throw new IllegalStateException(s"Expected a record from $component.$service.$operation: $other")
    }
  }

  private def _tool_name(operation: String): String =
    s"${_component_name}.${_service_name}.$operation"

  private def _tool(mcp: NictMcpHttp, operation: String, arguments: Json): Json = {
    val result = _rpc(mcp, "tools/call", Json.obj("name" -> Json.fromString(_tool_name(operation)), "arguments" -> arguments))
    require(!result.hcursor.get[Boolean]("isError").getOrElse(false), s"MCP $operation failed: ${result.noSpaces}")
    val content = result.hcursor.downField("content").downN(0).get[String]("text").fold(throw _, identity)
    parse(content).fold(throw _, identity)
  }

  private def _rpc(mcp: NictMcpHttp, method: String, params: Json): Json = {
    val reply = _rpc_reply(mcp, method, params)
    reply.hcursor.downField("result").focus.getOrElse(throw new IllegalStateException(reply.noSpaces))
  }

  private def _rpc_reply(mcp: NictMcpHttp, method: String, params: Json): Json = {
    val request = Json.obj("jsonrpc" -> Json.fromString("2.0"), "id" -> Json.fromString(method),
      "method" -> Json.fromString(method), "params" -> params)
    mcp.post(request, Some(McpProtocolRevision.PREFERRED.print)).get
  }

  private def _write_bok_fixture(root: Path): Unit = {
    val manifest = Files.createDirectories(root.resolve("metadata/cncf")).resolve("knowledge-source.json")
    Files.writeString(manifest, """{"schemaVersion":"cncf.knowledge-source.v1","kind":"bok-site","id":"nict-bok","label":"NICT sample glossary","sourceRef":{"kind":"bok-site","value":"nict-bok"},"resources":[{"kind":"glossary-terms","href":"metadata/glossary/terms.json","mediaType":"application/json"}]}""")
    val terms = Files.createDirectories(root.resolve("metadata/glossary")).resolve("terms.json")
    Files.writeString(terms, s"""{"terms":[{"id":"$_term_id","title":"潮汐","definition_text":"海面が周期的に上下する現象。","category":"ocean","aliases":["潮の満ち引き"],"term_type":"concept"}]}""")
  }

  private def _fact_lens_version(car: Path): String = scala.util.Using.resource(new ZipFile(car.toFile)) { archive =>
    val descriptor = Option(archive.getEntry("component-descriptor.json"))
      .getOrElse(throw new IllegalArgumentException("Fact Lens CAR must have a component descriptor"))
    scala.util.Using.resource(archive.getInputStream(descriptor)) { input =>
      val component = parse(new String(input.readAllBytes(), UTF_8)).fold(throw _, identity).hcursor.downField("component")
      require(component.get[String]("namespace").contains("org.simplemodeling.textus") &&
        component.get[String]("id").contains("FactLens"), "Expected the Fact Lens CAR")
      val version = component.get[String]("version").fold(throw _, identity)
      require(version.matches("[0-9]+\\.[0-9]+\\.[0-9]+(?:-[A-Za-z0-9.]+)?"), "Unexpected Fact Lens CAR version")
      version
    }
  }

  private def _write_assembly(root: Path, bokroot: Path, ids: InformationIds, provider: Option[InferenceProvider],
      factLensVersion: String): Path = {
    val extra = provider.map(p =>
      s"  - {namespace: ${p.namespace}, id: ${p.id}, version: ${p.version}}"
    ).getOrElse("")
    val spi = provider.map { p =>
      val mode = p.mode.fold("")(name => s", mode: $name")
      s"""
      |spi:
      |  bindings:
      |    - socket: {component: $_component_name, contract: inference-engine, required: true}
      |      provider: {component: ${p.component}, instance: ${p.instance}}
      |      selection: {engine: ${p.engine}$mode}
      |""".stripMargin
    }.getOrElse("")
    val visibility = if (ids.mixedVisibility) "  textus.fact-lens.nict.public-year-evidence: enabled" else ""
    Files.writeString(root.resolve("assembly.yaml"), s"""subsystem: nict-fact-lens-rehearsal
      |version: 0.1.0
      |components:
      |  - {namespace: org.simplemodeling.textus, id: FactLens, version: $factLensVersion}
      |  - {namespace: org.simplemodeling.textus, id: Bok, version: 1.0.0}
      |  - {namespace: org.simplemodeling.textus, id: SemanticIntegrationEngine, version: 1.0.0}
      |  - {namespace: org.simplemodeling.textus, id: Scraper, version: 1.0.0}
      |  - {namespace: org.simplemodeling.textus, id: KnowledgeWorkbench, version: 1.0.0}
      |  - {namespace: org.simplemodeling.textus, id: KnowledgeLake, version: 1.0.0}
      |$extra
      |subsystemCapabilities:
      |  providers:
      |    - name: workbench-runtime-facilities
      |      component: org.simplemodeling.textus.KnowledgeWorkbench
      |      provides: [datastore.optimistic-concurrency@1, datastore.persistent@1, datastore.transactional@1, user-context.current@1]
      |config:
      |  textus.subsystem.user-mode: standalone
      |  textus.component.org.simplemodeling.textus.knowledge-workbench.datastores.application.policy: local-default
      |  textus.component.org.simplemodeling.textus.knowledge-workbench.datastores.application.kind: sqlite
      |  textus.bok.knowledge-backend.backend: memory
      |$visibility
      |  textus.fact-lens.nict.workbench-bindings: '${ids.bindings.noSpaces}'
      |  textus.bok.profile-registry:
      |    profiles:
      |      - profile: official
      |        source:
      |          sourceId: $_bok_source
      |          datasetId: $_bok_source
      |          generation: nict-bok-1
      |          resource: ${bokroot.toUri}
      |        evidence:
      |          uri: urn:textus:bok:nict:sample-glossary
      |          sourceId: $_bok_source
      |security:
      |  authentication:
      |    convention: disabled
      |    fallbackPrivilege: disabled
      |    localSubject:
      |      id: ${NictMcpHttp.auditorId}
      |""".stripMargin + spi)
  }
}
