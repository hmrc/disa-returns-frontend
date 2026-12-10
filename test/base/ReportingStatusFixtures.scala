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

package base

import models.ReportingStatus

import java.time.Instant

trait ReportingStatusFixtures {

  protected val testReportingStatusJson: String =
    """
      |{
      |  "reportingWindowOpen": true,
      |  "reportingWindowStart": "2026-06-06T00:00:00Z",
      |  "reportingWindowEnd": "2026-06-19T23:59:59Z",
      |  "resolvedAt": "2026-06-12T00:00:00Z",
      |  "taxYear": "2026-27",
      |  "month": 2,
      |  "obligationClosed": true,
      |  "monthlyReturnDeclared": false
      |}
      |""".stripMargin

  protected def testReportingStatus(
    reportingWindowOpen: Boolean = true,
    obligationClosed: Boolean = false,
    monthlyReturnDeclared: Boolean = false
  ): ReportingStatus =
    ReportingStatus(
      reportingWindowOpen = reportingWindowOpen,
      reportingWindowStart = Instant.parse("2026-06-06T00:00:00Z"),
      reportingWindowEnd = Instant.parse("2026-06-19T23:59:59Z"),
      resolvedAt = Instant.parse("2026-06-12T00:00:00Z"),
      taxYear = "2026-27",
      month = 2,
      obligationClosed = obligationClosed,
      monthlyReturnDeclared = monthlyReturnDeclared
    )
}
