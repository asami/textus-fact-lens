import java.nio.file.Path
import NictFourComponentDemo.ColophonAccessChange

object DroolsProviderDemo {
  def main(args: Array[String]): Unit = {
    val option = args.lastOption
    val mode = option.flatMap {
      case "--support-changes" => Some("support-rehearsal")
      case "--reader-visibility" => Some("visibility-rehearsal")
      case "--revoke-colophon-access" | "--restore-colophon-access" | "--correct-colophon-while-revoked" =>
        Some("visibility-rehearsal")
      case _ => None
    }
    val paths = if (mode.nonEmpty) args.init else args
    require(paths.length == 8, "Expected the four-component rehearsal arguments followed by the Drools provider CAR")
    val provider = NictFourComponentDemo.InferenceProvider(
      "org.simplemodeling.textus", "FactLensDroolsPrototype", "0.1.0-SNAPSHOT", "default", "drools",
      Path.of(paths.last), mode
    )
    val accessChange = option.collect {
      case "--revoke-colophon-access" => ColophonAccessChange.Revoke
      case "--restore-colophon-access" => ColophonAccessChange.RevokeThenRestore
      case "--correct-colophon-while-revoked" => ColophonAccessChange.CorrectWhileRevokedThenRestore
    }
    if (mode.nonEmpty)
      NictFourComponentDemo.runWithSupportChanges(paths.init, provider, accessChange)
    else NictFourComponentDemo.run(paths.init, Some(provider))
  }
}
