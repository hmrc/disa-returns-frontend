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

import base.SpecBase
import config.FrontendAppConfig
import org.mockito.ArgumentMatchers.{any, eq as eqTo}
import org.mockito.Mockito.{verify, when}
import org.scalatestplus.mockito.MockitoSugar.mock
import play.api.http.HttpVerbs.*
import play.api.http.Status.*
import play.api.libs.json.{JsValue, Json}
import uk.gov.hmrc.http.*

class BackendConnectorSpec extends SpecBase {

  private val baseUrl            = "http://localhost:1207"
  private val monthlyReturnUrl   = s"$baseUrl/disa-returns-backend/monthly/$testZReference/$testTaxYear/$testMonth"
  private val reportingWindowUrl = s"$baseUrl/disa-returns-backend/reporting-window/status/$testZReference"
  private val reference          = "test-reference"
  private val filesUrl           = s"$monthlyReturnUrl/files"
  private val fileUrl            = s"$filesUrl/$reference"
  private val declarationsUrl    = s"$monthlyReturnUrl/declarations"

  private trait TestSetup extends HttpClientTestSetup {
    val appConfig = mock[FrontendAppConfig]
    when(appConfig.disaReturnsBackendBaseUrl).thenReturn(baseUrl)
    when(httpClient.get(any())(any())).thenReturn(requestBuilder)
    when(httpClient.post(any())(any())).thenReturn(requestBuilder)
    when(httpClient.put(any())(any())).thenReturn(requestBuilder)
    when(httpClient.delete(any())(any())).thenReturn(requestBuilder)
    when(requestBuilder.withBody(any[JsValue]())(any(), any(), any())).thenReturn(requestBuilder)

    val connector = new BackendConnector(httpClient, appConfig)
  }

  "BackendConnector.isReportingWindowOpen" - {
    "must return the status supplied by backend" in new TestSetup {
      respondWith(GET, reportingWindowUrl, HttpResponse(OK, """{"reportingWindowOpen":false}"""))

      connector.isReportingWindowOpen(testZReference).futureValue mustBe false
      verify(httpClient).get(url"$reportingWindowUrl")
    }

    "must fail when backend returns an error" in new TestSetup {
      respondWith(GET, reportingWindowUrl, HttpResponse(BAD_GATEWAY))

      connector.isReportingWindowOpen(testZReference).failed.futureValue mustBe a[UpstreamErrorResponse]
    }
  }

  "BackendConnector.retrieve" - {
    "must decode the return from the requested tax year and month" in new TestSetup {
      respondWith(
        GET,
        monthlyReturnUrl,
        HttpResponse(OK, Json.obj("submissionId" -> testSubmissionId.toString, "nilReturn" -> false), Map.empty)
      )

      connector.retrieve(testZReference, testTaxYear, testMonth).futureValue mustBe Some(emptyMonthlyReturn)
      verify(httpClient).get(url"$monthlyReturnUrl")
    }
  }

  "BackendConnector.createMonthlyReturn" - {
    "must use the assigned submission ID and the requested nil-return choice" in new TestSetup {
      respondWith(
        POST,
        monthlyReturnUrl,
        HttpResponse(CREATED, Json.obj("submissionId" -> testSubmissionId.toString), Map.empty)
      )

      connector.createMonthlyReturn(true, testZReference, testTaxYear, testMonth).futureValue mustBe
        emptyMonthlyReturn.copy(nilReturn = true)
      verify(httpClient).post(url"$monthlyReturnUrl")
      verify(requestBuilder).withBody(eqTo(Json.obj("nilReturn" -> true)))(any(), any(), any())
    }
  }

  "BackendConnector.updateNilReturn" - {
    "must send the changed answer to the nilReturn endpoint and decode the updated return" in new TestSetup {
      val endpoint = s"$monthlyReturnUrl/nilReturn"
      respondWith(
        PUT,
        endpoint,
        HttpResponse(OK, Json.obj("submissionId" -> testSubmissionId.toString, "nilReturn" -> false), Map.empty)
      )

      connector.updateNilReturn(false, testZReference, testTaxYear, testMonth).futureValue mustBe emptyMonthlyReturn
      verify(httpClient).put(url"$endpoint")
      verify(requestBuilder).withBody(eqTo(Json.obj("value" -> false)))(any(), any(), any())
    }
  }

  "BackendConnector.declareMonthlyReturn" - {
    "must accept a no-content response from the declaration endpoint" in new TestSetup {
      respondWith(POST, declarationsUrl, HttpResponse(NO_CONTENT))

      connector.declareMonthlyReturn(testZReference, testTaxYear, testMonth).futureValue
      verify(httpClient).post(url"$declarationsUrl")
    }

    "must preserve the conflict status when the return has already been declared" in new TestSetup {
      respondWith(POST, declarationsUrl, HttpResponse(CONFLICT))

      connector.declareMonthlyReturn(testZReference, testTaxYear, testMonth).failed.futureValue mustBe
        UpstreamErrorResponse("declareMonthlyReturn failed", CONFLICT)
    }
  }

  "BackendConnector.createFileUpload" - {
    "must submit the Upscan reference to the files endpoint" in new TestSetup {
      respondWith(POST, filesUrl, HttpResponse(CREATED))

      connector.createFileUpload(testZReference, testTaxYear, testMonth, reference).futureValue
      verify(httpClient).post(url"$filesUrl")
      verify(requestBuilder).withBody(eqTo(Json.obj("reference" -> reference)))(any(), any(), any())
    }

    "must preserve the status when the reporting window has closed" in new TestSetup {
      respondWith(POST, filesUrl, HttpResponse(UNPROCESSABLE_ENTITY))

      connector.createFileUpload(testZReference, testTaxYear, testMonth, reference).failed.futureValue mustBe
        UpstreamErrorResponse("createFileUpload failed", UNPROCESSABLE_ENTITY)
    }
  }

  "BackendConnector.getFileUpload" - {
    "must return None when the requested reference is not found" in new TestSetup {
      respondWith(GET, fileUrl, HttpResponse(NOT_FOUND))

      connector.getFileUpload(testZReference, testTaxYear, testMonth, reference).futureValue mustBe None
      verify(httpClient).get(url"$fileUrl")
    }
  }

  "BackendConnector.deleteFileUpload" - {
    "must delete only the requested file reference" in new TestSetup {
      respondWith(DELETE, fileUrl, HttpResponse(NO_CONTENT))

      connector.deleteFileUpload(testZReference, testTaxYear, testMonth, reference).futureValue
      verify(httpClient).delete(url"$fileUrl")
    }

    "must preserve the failure status and retry header when the backend is unavailable" in new TestSetup {
      val headers = Map("Retry-After" -> Seq("60"))
      respondWith(DELETE, fileUrl, HttpResponse(SERVICE_UNAVAILABLE, headers = headers))

      connector.deleteFileUpload(testZReference, testTaxYear, testMonth, reference).failed.futureValue mustBe
        UpstreamErrorResponse("deleteFileUpload failed", SERVICE_UNAVAILABLE, SERVICE_UNAVAILABLE, headers)
    }
  }
}
