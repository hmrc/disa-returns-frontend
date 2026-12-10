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

import _root_.connectors.ReturnsSubmissionConnector
import models.ReportingContext
import services.{ReportingContextSource, SystemClock}
import testOnly.connectors.TestOnlyReportingOverridesConnector
import uk.gov.hmrc.http.HeaderCarrier

import javax.inject.{Inject, Singleton}
import scala.concurrent.{ExecutionContext, Future}

@Singleton
class TestOnlyBackendReportingContextSource @Inject() (
  connector: TestOnlyReportingOverridesConnector,
  clock: SystemClock,
  returnsSubmissionConnector: ReturnsSubmissionConnector
)(implicit ec: ExecutionContext)
    extends ReportingContextSource {
  override def get(zReference: String)(implicit hc: HeaderCarrier): Future[ReportingContext] =
    for {
      current         <- connector.get(zReference)
      reportingStatus <- returnsSubmissionConnector.getReportingStatus(zReference)
    } yield ReportingContext(current.systemDate.getOrElse(clock.currentDate), reportingStatus)
}
