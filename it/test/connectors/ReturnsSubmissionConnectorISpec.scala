/*
 * Copyright 2026 HM Revenue & Customs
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

package connectors

import base.{ISpecBase, ReportingStatusFixtures}
import com.github.tomakehurst.wiremock.client.WireMock._
import play.api.Application
import play.api.inject.guice.GuiceApplicationBuilder
import play.api.libs.json.JsResultException
import play.api.test.Helpers.running
import uk.gov.hmrc.http.{HeaderCarrier, UpstreamErrorResponse}
import play.api.http.Status.*

class ReturnsSubmissionConnectorISpec extends ISpecBase with ReportingStatusFixtures {

  private val internalAuthToken   = "test-internal-auth-token"
  private val reportingStatusPath = s"/disa-returns-submission/monthly/$testZReference/reporting-status"

  private def application: Application =
    new GuiceApplicationBuilder()
      .configure(
        "microservice.services.disa-returns-submission.protocol" -> "http",
        "microservice.services.disa-returns-submission.host"     -> "localhost",
        "microservice.services.disa-returns-submission.port"     -> wireMockServer.port(),
        "internal-auth.token"                                    -> internalAuthToken
      )
      .build()

  private def appConnector(app: Application): ReturnsSubmissionConnector =
    app.injector.instanceOf[ReturnsSubmissionConnector]

  "ReturnsSubmissionConnector.getReportingStatus" - {

    "must retrieve the reporting status from submission using the internal-auth token" in {
      wireMockServer.stubFor(get(urlEqualTo(reportingStatusPath)).willReturn(okJson(testReportingStatusJson)))

      val app = application
      running(app) {
        appConnector(app).getReportingStatus(testZReference)(HeaderCarrier()).futureValue mustBe
          testReportingStatus(obligationClosed = true)
      }

      wireMockServer.verify(
        1,
        getRequestedFor(urlEqualTo(reportingStatusPath)).withHeader("Authorization", equalTo(internalAuthToken))
      )
    }

    "must fail when submission returns an error" in {
      wireMockServer.stubFor(get(urlEqualTo(reportingStatusPath)).willReturn(serverError()))

      val app = application
      running(app) {
        appConnector(app)
          .getReportingStatus(testZReference)(HeaderCarrier())
          .failed
          .futureValue mustBe an[UpstreamErrorResponse]
      }
    }

    Seq(UNAUTHORIZED, FORBIDDEN, NOT_FOUND, SERVICE_UNAVAILABLE).foreach { status =>
      s"must preserve upstream status $status" in {
        wireMockServer.stubFor(get(urlEqualTo(reportingStatusPath)).willReturn(aResponse().withStatus(status)))

        val app = application
        running(app) {
          val error = appConnector(app).getReportingStatus(testZReference)(HeaderCarrier()).failed.futureValue

          error mustBe an[UpstreamErrorResponse]
          error.asInstanceOf[UpstreamErrorResponse].statusCode mustBe status
        }
      }
    }

    "must fail when submission returns a reporting status that cannot be parsed" in {
      wireMockServer.stubFor(get(urlEqualTo(reportingStatusPath)).willReturn(okJson("""{"unexpected": true}""")))

      val app = application
      running(app) {
        appConnector(app)
          .getReportingStatus(testZReference)(HeaderCarrier())
          .failed
          .futureValue mustBe a[JsResultException]
      }
    }
  }
}
