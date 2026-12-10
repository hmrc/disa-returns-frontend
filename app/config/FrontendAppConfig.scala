/*
 * Copyright 2025 HM Revenue & Customs
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package config

import com.google.inject.{Inject, Singleton}
import play.api.Configuration
import play.api.i18n.Lang
import play.api.mvc.RequestHeader
import uk.gov.hmrc.play.bootstrap.config.ServicesConfig

@Singleton
class FrontendAppConfig @Inject(config: Configuration) extends ServicesConfig(config) {

  val host: String    = getString("host")
  val appName: String = getString("appName")

  lazy val disaReturnsBackendBaseUrl: String    = baseUrl("disa-returns-backend")
  lazy val disaAccountBaseUrl: String           = baseUrl("disa-account")
  lazy val disaReturnsSubmissionBaseUrl: String = baseUrl("disa-returns-submission")
  lazy val internalAuthService: String          = baseUrl("internal-auth")
  lazy val internalAuthToken: String            = getString("internal-auth.token")

  lazy val registrationFrontendRoutePrefix: String = "/submit-manage-isas-return"

  private lazy val disaAccountFrontendBaseUrl: String = baseUrl("disa-account-frontend")

  private val contactHost                  = getString("contact-frontend.host")
  private val contactFormServiceIdentifier = "disa-returns-frontend"

  def feedbackUrl(implicit request: RequestHeader): String =
    s"$contactHost/contact/beta-feedback?service=$contactFormServiceIdentifier&backUrl=${host + request.uri}"

  val loginUrl: String         = getString("urls.login")
  val loginContinueUrl: String = getString("urls.loginContinue")
  val signOutUrl: String       = getString("urls.signOut")

  private val manageIsasUrlContext: String = "/manage-isas-account/manage-isas"
  val manageIsasUrl: String                = s"$disaAccountFrontendBaseUrl$manageIsasUrlContext"

  private val exitSurveyBaseUrl: String = baseUrl("feedback-frontend")
  val exitSurveyUrl: String             = s"$exitSurveyBaseUrl/feedback/disa-returns-frontend"

  val languageTranslationEnabled: Boolean = getBoolean("features.welsh-translation")
  val agentAuthenticationEnabled: Boolean = getBoolean("features.agent-authentication-enabled")

  def languageMap: Map[String, Lang] = Map(
    "en" -> Lang("en"),
    "cy" -> Lang("cy")
  )

  val timeout: Int   = getInt("timeout-dialog.timeout")
  val countdown: Int = getInt("timeout-dialog.countdown")

  lazy val upscanInitiateBase: String       = baseUrl("upscan-initiate")
  lazy val upscanMinFileSize: Int           = getInt("upscan.minFileSize")
  lazy val upscanMaxFileSize: Int           = getInt("upscan.maxFileSize")
  lazy val upscanAcceptedMimeTypes: String  = getString("upscan.acceptedMimeTypes")
  lazy val upscanAcceptedExtensions: String = getString("upscan.acceptedExtensions")

  val fileUploadMaxInlineErrors: Int = getInt("fileUploadValidation.maxInlineErrors")

  val monthlyReportTemplateResourcePath: Option[String] =
    config.getOptional[String]("monthlyReportTemplate.resourcePath")
  val monthlyReportTemplateFilename: Option[String]     =
    config.getOptional[String]("monthlyReportTemplate.filename")

  lazy val fileProcessingPollIntervalMillis: Int = getInt("fileProcessing.pollIntervalMillis")
  lazy val fileProcessingMaxWaitMinutes: Int     = getInt("fileProcessing.maxWaitMinutes")
}
