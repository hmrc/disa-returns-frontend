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

package services

import models.ReportingState
import base.{ReportingStatusFixtures, SpecBase}
import connectors.ReturnsSubmissionConnector
import models.ReportingContext
import org.mockito.ArgumentMatchers.{any, eq => eqTo}
import org.mockito.Mockito.{times, verify, when}
import org.scalatestplus.mockito.MockitoSugar.mock

import scala.concurrent.Future

class ReportingContextSourceSpec extends SpecBase with ReportingStatusFixtures {
  "SystemReportingContextSource" - {
    "must combine the local system date and the submission reporting status" in {
      val returnsSubmissionConnector = mock[ReturnsSubmissionConnector]
      when(returnsSubmissionConnector.getReportingStatus(eqTo(testZReference))(any()))
        .thenReturn(
          Future.successful(
            testReportingStatus(reportingWindowOpen = false, obligationClosed = true, monthlyReturnDeclared = true)
          )
        )
      val source                     = new SystemReportingContextSource(
        new SystemClock(testReportingWindowClock),
        returnsSubmissionConnector
      )

      source.get(testZReference).futureValue mustBe ReportingContext(
        testReportingWindowInstant.atZone(testReportingWindowClock.getZone).toLocalDate,
        reportingState = ReportingState.WindowClosed
      )
      verify(returnsSubmissionConnector, times(1)).getReportingStatus(eqTo(testZReference))(any())
    }
  }
}
