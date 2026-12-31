import org.goldenport.cozy.CozyPlugin.autoImport._
import org.goldenport.cozy.{CozyProjectIdentityContract, CozyProjectIdentityEvidence}

lazy val identityEvidence = settingKey[CozyProjectIdentityEvidence]("Validated component identity from project.yaml")

lazy val root = project.in(file(".")).enablePlugins(org.goldenport.cozy.CozyPlugin).settings(
  identityEvidence := CozyProjectIdentityContract.requireAdmitted(cozyProjectMetadata.value, scalaBinaryVersion.value),
  organization := identityEvidence.value.organization.get,
  moduleName := identityEvidence.value.moduleName.get,
  name := moduleName.value,
  version := identityEvidence.value.effectiveVersion,
  scalaVersion := cozyProjectMetadata.value.value("build.scalaVersion").get,
  resolvers += "SimpleModeling.org" at "https://www.simplemodeling.org/repository/maven",
  libraryDependencies ++= cozyProjectMetadata.value.list("build.dependencies.compile").map { coordinate =>
    coordinate.split(":", -1).toList match {
      case group :: "" :: artifact :: revision :: Nil => group %% artifact % revision
      case group :: artifact :: revision :: Nil => group % artifact % revision
      case _ => sys.error(s"Invalid compile dependency in project.yaml: $coordinate")
    }
  },
  Compile / scalacOptions ++= Seq("-release:17"),
  cozyManifestMetadata ++= cozyProjectMetadata.value.mapUnder("packaging.car.manifest_metadata") ++
    identityEvidence.value.manifestMetadata
)
