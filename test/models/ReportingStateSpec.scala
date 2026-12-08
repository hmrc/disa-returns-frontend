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

package models

import base.{ReportingStatusFixtures, SpecBase}

class ReportingStateSpec extends SpecBase with ReportingStatusFixtures {

  "ReportingState.from" - {

    "must be WindowClosed when the reporting window is closed, whatever the other flags say" in {
      for {
        obligationClosed      <- Seq(true, false)
        monthlyReturnDeclared <- Seq(true, false)
      } ReportingState.from(
        testReportingStatus(
          reportingWindowOpen = false,
          obligationClosed = obligationClosed,
          monthlyReturnDeclared = monthlyReturnDeclared
        )
      ) mustBe ReportingState.WindowClosed
    }

    "must be Declared when the window is open and the monthly return is declared, whether or not the obligation is closed" in {
      Seq(true, false).foreach { obligationClosed =>
        ReportingState.from(
          testReportingStatus(obligationClosed = obligationClosed, monthlyReturnDeclared = true)
        ) mustBe ReportingState.Declared
      }
    }

    "must be ObligationClosed when the window is open, the obligation is closed and the return is not declared" in {
      ReportingState.from(testReportingStatus(obligationClosed = true)) mustBe ReportingState.ObligationClosed
    }

    "must be Open when the window is open, the obligation is open and the return is not declared" in {
      ReportingState.from(testReportingStatus()) mustBe ReportingState.Open
    }
  }

  "ReportingState.reportingWindowOpen" - {

    "must be false only for WindowClosed" in {
      ReportingState.WindowClosed.reportingWindowOpen mustBe false
      Seq(ReportingState.Declared, ReportingState.ObligationClosed, ReportingState.Open)
        .foreach(_.reportingWindowOpen mustBe true)
    }
  }
}
