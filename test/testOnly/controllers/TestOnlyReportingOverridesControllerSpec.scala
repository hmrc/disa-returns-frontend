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

package testOnly.controllers

import base.SpecBase
import org.mockito.ArgumentMatchers.{any, eq as eqTo}
import org.mockito.Mockito.*
import org.scalatestplus.mockito.MockitoSugar.mock
import play.api.Application
import play.api.inject.bind
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import testOnly.connectors.TestOnlyReportingOverridesConnector
import testOnly.connectors.TestOnlyReportingOverridesConnector.CurrentOverrides
import testOnly.forms.TestOnlyReportingOverrides

import java.time.LocalDate
import scala.concurrent.Future

class TestOnlyReportingOverridesControllerSpec extends SpecBase {
  private val overridesPath = s"$registrationFrontendRoutePrefix/test-only/reporting-overrides"
  private val resetPath     = s"$overridesPath/reset"

  private val windowStart = LocalDate.parse("2026-06-06")
  private val windowEnd   = LocalDate.parse("2026-06-19")
  private val systemDate  = LocalDate.parse("2026-06-17")

  private val windowStartDayField   = "reportingWindowStart.day"
  private val windowStartMonthField = "reportingWindowStart.month"
  private val windowStartYearField  = "reportingWindowStart.year"
  private val windowEndDayField     = "reportingWindowEnd.day"
  private val windowEndMonthField   = "reportingWindowEnd.month"
  private val windowEndYearField    = "reportingWindowEnd.year"
  private val systemDateDayField    = "systemDate.day"
  private val systemDateMonthField  = "systemDate.month"
  private val systemDateYearField   = "systemDate.year"

  private val windowStartDay  = windowStart.getDayOfMonth.toString
  private val windowEndDay    = windowEnd.getDayOfMonth.toString
  private val systemDateDay   = systemDate.getDayOfMonth.toString
  private val monthValue      = windowStart.getMonthValue.toString
  private val yearValue       = windowStart.getYear.toString
  private val emptyFieldValue = ""

  private def applicationWithConnector(connector: TestOnlyReportingOverridesConnector): Application =
    applicationBuilder()
      .configure("application.router" -> "testOnlyDoNotUseInAppConf.Routes")
      .overrides(bind[TestOnlyReportingOverridesConnector].toInstance(connector))
      .build()

  "TestOnlyReportingOverridesController" - {
    "must reload the active backend overrides into the form" in {
      val connector   = mock[TestOnlyReportingOverridesConnector]
      when(connector.get(eqTo(testZReference))(any())).thenReturn(
        Future.successful(
          CurrentOverrides(
            systemDate = Some(systemDate),
            reportingWindow = Some(windowStart -> windowEnd)
          )
        )
      )
      val application = applicationWithConnector(connector)

      running(application) {
        val result = route(application, FakeRequest(GET, overridesPath)).value

        status(result) mustBe OK
        val html = contentAsString(result)
        inputValue(html, windowStartDayField) mustBe windowStartDay
        inputValue(html, windowStartMonthField) mustBe monthValue
        inputValue(html, windowStartYearField) mustBe yearValue
        inputValue(html, windowEndDayField) mustBe windowEndDay
        inputValue(html, windowEndMonthField) mustBe monthValue
        inputValue(html, windowEndYearField) mustBe yearValue
        inputValue(html, systemDateDayField) mustBe systemDateDay
        inputValue(html, systemDateMonthField) mustBe monthValue
        inputValue(html, systemDateYearField) mustBe yearValue
      }
    }

    "must leave the system date empty when there is no active clock override" in {
      val connector   = mock[TestOnlyReportingOverridesConnector]
      when(connector.get(eqTo(testZReference))(any())).thenReturn(
        Future.successful(
          CurrentOverrides(
            systemDate = None,
            reportingWindow = Some(windowStart -> windowEnd)
          )
        )
      )
      val application = applicationWithConnector(connector)

      running(application) {
        val result = route(application, FakeRequest(GET, overridesPath)).value

        status(result) mustBe OK
        val html = contentAsString(result)
        inputValue(html, windowStartDayField) mustBe windowStartDay
        inputValue(html, windowEndDayField) mustBe windowEndDay
        inputValue(html, systemDateDayField) mustBe empty
        inputValue(html, systemDateMonthField) mustBe empty
        inputValue(html, systemDateYearField) mustBe empty
      }
    }

    "must show a clock override even when there is no reporting-window override" in {
      val connector   = mock[TestOnlyReportingOverridesConnector]
      when(connector.get(eqTo(testZReference))(any())).thenReturn(
        Future.successful(CurrentOverrides(systemDate = Some(systemDate), reportingWindow = None))
      )
      val application = applicationWithConnector(connector)

      running(application) {
        val result = route(application, FakeRequest(GET, overridesPath)).value

        status(result) mustBe OK
        val html = contentAsString(result)
        inputValue(html, windowStartDayField) mustBe empty
        inputValue(html, windowEndDayField) mustBe empty
        inputValue(html, systemDateDayField) mustBe systemDateDay
        inputValue(html, systemDateMonthField) mustBe monthValue
        inputValue(html, systemDateYearField) mustBe yearValue
      }
    }

    "must reset the clock override when submitted with an empty system date" in {
      val connector   = mock[TestOnlyReportingOverridesConnector]
      val overrides   = TestOnlyReportingOverrides(windowStart, windowEnd, None)
      when(connector.set(eqTo(testZReference), eqTo(overrides))(any())).thenReturn(Future.successful(()))
      val application = applicationWithConnector(connector)

      running(application) {
        val result = route(
          application,
          FakeRequest(POST, overridesPath)
            .withFormUrlEncodedBody(
              windowStartDayField   -> windowStartDay,
              windowStartMonthField -> monthValue,
              windowStartYearField  -> yearValue,
              windowEndDayField     -> windowEndDay,
              windowEndMonthField   -> monthValue,
              windowEndYearField    -> yearValue,
              systemDateDayField    -> emptyFieldValue,
              systemDateMonthField  -> emptyFieldValue,
              systemDateYearField   -> emptyFieldValue
            )
        ).value

        status(result) mustBe SEE_OTHER
        verify(connector).set(eqTo(testZReference), eqTo(overrides))(any())
      }
    }

    "must show a validation error and leave the overrides unchanged when the start is after the end" in {
      val connector   = mock[TestOnlyReportingOverridesConnector]
      val application = applicationWithConnector(connector)

      running(application) {
        val request = FakeRequest(POST, overridesPath).withFormUrlEncodedBody(
          windowStartDayField   -> "20",
          windowStartMonthField -> monthValue,
          windowStartYearField  -> yearValue,
          windowEndDayField     -> windowEndDay,
          windowEndMonthField   -> monthValue,
          windowEndYearField    -> yearValue
        )
        val result  = route(application, request).value

        status(result) mustBe BAD_REQUEST
        contentAsString(result) must include(messages(application)("testOnly.reportingOverrides.window.invalid"))
        verifyNoInteractions(connector)
      }
    }

    "must clear overrides for the authenticated ZReference and redirect back to the form" in {
      val connector   = mock[TestOnlyReportingOverridesConnector]
      when(connector.reset(eqTo(testZReference))(any())).thenReturn(Future.successful(()))
      val application = applicationWithConnector(connector)

      running(application) {
        val result = route(application, FakeRequest(POST, resetPath)).value

        status(result) mustBe SEE_OTHER
        redirectLocation(result).value mustBe overridesPath
        verify(connector).reset(eqTo(testZReference))(any())
      }
    }

    "must return InternalServerError when the backend cannot reset the overrides" in {
      val connector   = mock[TestOnlyReportingOverridesConnector]
      when(connector.reset(eqTo(testZReference))(any())).thenReturn(Future.failed(new RuntimeException("failed")))
      val application = applicationWithConnector(connector)

      running(application) {
        val result = route(application, FakeRequest(POST, resetPath)).value

        status(result) mustBe INTERNAL_SERVER_ERROR
        redirectLocation(result) mustBe None
      }
    }
  }

  private def inputValue(html: String, name: String): String = {
    val input = """<input[^>]*>""".r.findAllIn(html).find(_.contains(s"name=\"$name\"")).value
    """value="([^"]*)""".r.findFirstMatchIn(input).map(_.group(1)).getOrElse(emptyFieldValue)
  }
}
