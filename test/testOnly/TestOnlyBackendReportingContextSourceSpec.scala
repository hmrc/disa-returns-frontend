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

package testOnly

import models.ReportingState
import base.{ReportingStatusFixtures, SpecBase}
import _root_.connectors.ReturnsSubmissionConnector
import models.ReportingContext
import org.mockito.ArgumentMatchers.{any, eq as eqTo}
import org.mockito.Mockito.{times, verify, when}
import org.scalatestplus.mockito.MockitoSugar.mock
import testOnly.connectors.TestOnlyReportingOverridesConnector
import testOnly.connectors.TestOnlyReportingOverridesConnector.CurrentOverrides
import services.SystemClock

import java.time.LocalDate
import scala.concurrent.Future

class TestOnlyBackendReportingContextSourceSpec extends SpecBase with ReportingStatusFixtures {
  "TestOnlyBackendReportingContextSource" - {
    "must combine the clock override with the submission reporting status" in {
      val connector                  = mock[TestOnlyReportingOverridesConnector]
      val returnsSubmissionConnector = mock[ReturnsSubmissionConnector]
      val overrideDate               = LocalDate.parse("2026-06-16")
      when(connector.get(eqTo(testZReference))(any())).thenReturn(
        Future.successful(
          CurrentOverrides(
            systemDate = Some(overrideDate),
            reportingWindow = None
          )
        )
      )
      when(returnsSubmissionConnector.getReportingStatus(eqTo(testZReference))(any()))
        .thenReturn(Future.successful(testReportingStatus(reportingWindowOpen = false, obligationClosed = true)))
      val source                     = new TestOnlyBackendReportingContextSource(
        connector,
        new SystemClock(testReportingWindowClock),
        returnsSubmissionConnector
      )

      source.get(testZReference).futureValue mustBe ReportingContext(
        overrideDate,
        reportingState = ReportingState.WindowClosed
      )

      verify(connector, times(1)).get(eqTo(testZReference))(any())
      verify(returnsSubmissionConnector, times(1)).getReportingStatus(eqTo(testZReference))(any())
    }

    "must fall back to the frontend system clock when there is no clock override" in {
      val connector                  = mock[TestOnlyReportingOverridesConnector]
      val returnsSubmissionConnector = mock[ReturnsSubmissionConnector]
      when(connector.get(eqTo(testZReference))(any()))
        .thenReturn(Future.successful(CurrentOverrides(systemDate = None, reportingWindow = None)))
      when(returnsSubmissionConnector.getReportingStatus(eqTo(testZReference))(any()))
        .thenReturn(Future.successful(testReportingStatus(monthlyReturnDeclared = true)))
      val source                     = new TestOnlyBackendReportingContextSource(
        connector,
        new SystemClock(testReportingWindowClock),
        returnsSubmissionConnector
      )

      source.get(testZReference).futureValue mustBe ReportingContext(
        LocalDate.now(testReportingWindowClock),
        reportingState = ReportingState.Declared
      )

      verify(connector, times(1)).get(eqTo(testZReference))(any())
      verify(returnsSubmissionConnector, times(1)).getReportingStatus(eqTo(testZReference))(any())
    }
  }
}
