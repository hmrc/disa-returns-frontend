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

import base.{ReportingStatusFixtures, SpecBase}
import config.FrontendAppConfig
import org.mockito.ArgumentMatchers.{any, eq as eqTo}
import org.mockito.Mockito.{verify, when}
import org.scalatestplus.mockito.MockitoSugar.mock
import play.api.http.Status.{BAD_GATEWAY, OK}
import play.api.libs.json.Json
import uk.gov.hmrc.http.{HttpResponse, UpstreamErrorResponse}

import java.net.URL
import scala.concurrent.Future

class ReturnsSubmissionConnectorSpec extends SpecBase with ReportingStatusFixtures {

  private val internalAuthToken = "test-internal-auth-token"

  private def setUp(status: Int, body: String = "{}"): ReturnsSubmissionConnector = {
    val appConfig = mock[FrontendAppConfig]
    val response  = mock[HttpResponse]
    when(appConfig.disaReturnsSubmissionBaseUrl).thenReturn("http://submission")
    when(appConfig.internalAuthToken).thenReturn(internalAuthToken)
    when(mockHttpClient.get(any())(any())).thenReturn(mockRequestBuilder)
    when(mockRequestBuilder.setHeader(any())).thenReturn(mockRequestBuilder)
    when(mockRequestBuilder.execute[HttpResponse](any(), any())).thenReturn(Future.successful(response))
    when(response.status).thenReturn(status)
    when(response.json).thenReturn(Json.parse(body))

    new ReturnsSubmissionConnector(mockHttpClient, appConfig)
  }

  "ReturnsSubmissionConnector.getReportingStatus" - {

    "must call the submission reporting-status endpoint with the internal-auth token and return the status" in {
      val connector = setUp(OK, testReportingStatusJson)

      connector.getReportingStatus(testZReference).futureValue mustBe testReportingStatus(obligationClosed = true)

      verify(mockHttpClient).get(
        eqTo(new URL(s"http://submission/disa-returns-submission/monthly/$testZReference/reporting-status"))
      )(any())
      verify(mockRequestBuilder).setHeader(eqTo(Seq("Authorization" -> internalAuthToken))*)
    }

    "must fail when submission returns an error" in {
      val connector = setUp(BAD_GATEWAY)

      connector.getReportingStatus(testZReference).failed.futureValue mustBe a[UpstreamErrorResponse]
    }
  }
}
