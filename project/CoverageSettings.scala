import sbt.Setting
import scoverage.ScoverageKeys

object CoverageSettings {

  private val excludedPackages: Seq[String] = Seq(
    "<empty>",
    """.*\$anon.*""",
    "Reverse.*",
    "app.*",
    "prod.*",
    ".*Routes.*",
    "testOnly.*",
    "testOnlyDoNotUseInAppConf.*",
    "uk.gov.hmrc.BuildInfo",
    "models.FileUploadDetails",
    "models.FileValidationError",
    "models.InlineError",
    "models.MonthlyReturnSaveResult",
    "models.ReportingContext",
    "models.ValidationResult",
    "models.requests.DataRequest",
    "models.requests.IdentifierRequest",
    "models.requests.OptionalDataRequest",
    "models.upscan.UploadRequest",
    "models.upscan.UpscanInitiateRequest",
    "models.upscan.UpscanInitiateResponse"
  )

  val settings: Seq[Setting[?]] = Seq(
    ScoverageKeys.coverageExcludedPackages := excludedPackages.mkString(";"),
    ScoverageKeys.coverageMinimumStmtTotal := 90,
    ScoverageKeys.coverageFailOnMinimum := true,
    ScoverageKeys.coverageHighlighting := true
  )
}
