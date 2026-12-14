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

package testOnly.connectors

import base.SpecBase
import config.FrontendAppConfig
import org.mockito.ArgumentMatchers.{any, eq as eqTo}
import org.mockito.Mockito.{verify, when}
import org.scalatestplus.mockito.MockitoSugar.mock
import play.api.http.HttpVerbs.*
import play.api.http.Status.{BAD_REQUEST, NO_CONTENT, OK, SERVICE_UNAVAILABLE}
import play.api.libs.json.*
import testOnly.connectors.TestOnlyReportingOverridesConnector.CurrentOverrides
import testOnly.forms.TestOnlyReportingOverrides
import uk.gov.hmrc.http.*

import java.time.LocalDate

class TestOnlyReportingOverridesConnectorSpec extends SpecBase {

  private val clockField           = "clock"
  private val dateField            = "date"
  private val reportingWindowField = "reportingWindow"
  private val endDateField         = "endDate"

  private val baseUrl         = "http://localhost:12103"
  private val overridesUrl    = s"$baseUrl/disa-returns-submission/test-only/overrides"
  private val endpoint        = s"$overridesUrl/$testZReference"
  private val endpointUrl     = url"$endpoint"
  private val deleteEndpoint  = s"$overridesUrl/delete"
  private val leapDay         = LocalDate.of(2028, 2, 29)
  private val emptyOverrides  = Json.obj("zReference" -> testZReference)
  private val singleDayWindow = Json.obj(
    "startDate"  -> "2028-02-29T00:00:00Z",
    endDateField -> "2028-02-29T23:59:59.999999999Z"
  )

  private trait TestSetup extends HttpClientTestSetup {
    val appConfig = mock[FrontendAppConfig]
    when(appConfig.disaReturnsSubmissionBaseUrl).thenReturn(baseUrl)
    when(httpClient.get(any())(any())).thenReturn(requestBuilder)
    when(httpClient.put(any())(any())).thenReturn(requestBuilder)
    when(httpClient.post(any())(any())).thenReturn(requestBuilder)
    when(requestBuilder.withBody(any[JsValue]())(any(), any(), any())).thenReturn(requestBuilder)

    val connector = new TestOnlyReportingOverridesConnector(httpClient, appConfig)
  }

  "TestOnlyReportingOverridesConnector.get" - {
    "must read a clock override and convert both window boundaries to UTC calendar dates" in new TestSetup {
      val json = emptyOverrides ++ Json.obj(
        clockField           -> Json.obj(dateField -> "2028-03-01"),
        reportingWindowField -> singleDayWindow
      )
      respondWith(GET, endpoint, HttpResponse(OK, json, Map.empty))

      connector.get(testZReference).futureValue mustBe
        CurrentOverrides(Some(leapDay.plusDays(1)), Some(leapDay -> leapDay))
      verify(httpClient).get(endpointUrl)
    }

    "must treat omitted override fields as no overrides" in new TestSetup {
      respondWith(GET, endpoint, HttpResponse(OK, emptyOverrides, Map.empty))

      connector.get(testZReference).futureValue mustBe CurrentOverrides(None, None)
    }

    "must fail to decode a clock override with an invalid date" in new TestSetup {
      val json = emptyOverrides ++ Json.obj(clockField -> Json.obj(dateField -> "2028-02-30"))
      respondWith(GET, endpoint, HttpResponse(OK, json, Map.empty))

      val error = connector.get(testZReference).failed.futureValue
      error mustBe a[JsValidationException]
      error.getMessage must include(dateField)
    }

    "must fail to decode a window without an end date" in new TestSetup {
      val json = emptyOverrides ++ Json.obj(reportingWindowField -> (singleDayWindow - endDateField))
      respondWith(GET, endpoint, HttpResponse(OK, json, Map.empty))

      val error = connector.get(testZReference).failed.futureValue
      error mustBe a[JsValidationException]
      error.getMessage must include(endDateField)
    }
  }

  "TestOnlyReportingOverridesConnector.set" - {
    Seq(
      (Some(leapDay), Json.obj(dateField -> leapDay.toString), "set"),
      (None, JsNull, "clear")
    ).foreach { case (systemDate, expectedClock, operation) =>
      s"must $operation the clock and send the entire leap day as an inclusive UTC window for that reference" in new TestSetup {
        val expectedBody = Json.obj(
          "zReferences"        -> Seq(testZReference),
          clockField           -> expectedClock,
          reportingWindowField -> singleDayWindow
        )
        respondWith(PUT, overridesUrl, HttpResponse(NO_CONTENT))

        connector.set(testZReference, TestOnlyReportingOverrides(leapDay, leapDay, systemDate)).futureValue
        verify(httpClient).put(eqTo(url"$overridesUrl"))(any())
        verify(requestBuilder).withBody(eqTo(expectedBody))(any(), any(), any())
      }
    }

    "must fail rather than report success when submission rejects the replacement" in new TestSetup {
      respondWith(PUT, overridesUrl, HttpResponse(BAD_REQUEST))

      val error = connector.set(testZReference, TestOnlyReportingOverrides(leapDay, leapDay, None)).failed.futureValue
      error mustBe an[UpstreamErrorResponse]
      error.asInstanceOf[UpstreamErrorResponse].statusCode mustBe BAD_REQUEST
    }
  }

  "TestOnlyReportingOverridesConnector.reset" - {
    "must delete the override aggregate for that reference only" in new TestSetup {
      respondWith(POST, deleteEndpoint, HttpResponse(NO_CONTENT))

      connector.reset(testZReference).futureValue
      verify(httpClient).post(eqTo(url"$deleteEndpoint"))(any())
      verify(requestBuilder).withBody(eqTo(Json.obj("zReferences" -> Seq(testZReference))))(any(), any(), any())
    }

    "must fail rather than report a reset when submission is unavailable" in new TestSetup {
      respondWith(POST, deleteEndpoint, HttpResponse(SERVICE_UNAVAILABLE))

      val error = connector.reset(testZReference).failed.futureValue
      error mustBe an[UpstreamErrorResponse]
      error.asInstanceOf[UpstreamErrorResponse].statusCode mustBe SERVICE_UNAVAILABLE
    }
  }
}
