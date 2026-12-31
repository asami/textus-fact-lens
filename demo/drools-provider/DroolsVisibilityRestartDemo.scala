import java.nio.file.Path

object DroolsVisibilityRestartDemo {
  def main(args: Array[String]): Unit = {
    require(args.length == 9, "Expected restart phase, fixture directory and seven CAR paths")
    val provider = NictFourComponentDemo.InferenceProvider(
      "org.simplemodeling.textus", "FactLensDroolsPrototype", "0.1.0-SNAPSHOT", "default", "drools",
      Path.of(args.last), Some("visibility-rehearsal")
    )
    NictFourComponentDemo.runVisibilityRestart(args.tail.init, provider, args.head)
  }
}
