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

import config.FrontendAppConfig
import models.ReportingStatus
import play.api.http.Status.OK
import uk.gov.hmrc.http.HttpReads.Implicits.*
import uk.gov.hmrc.http.client.HttpClientV2
import uk.gov.hmrc.http.{HeaderCarrier, HttpResponse, StringContextOps, UpstreamErrorResponse}

import javax.inject.{Inject, Singleton}
import scala.concurrent.{ExecutionContext, Future}

@Singleton
class ReturnsSubmissionConnector @Inject() (
  httpClient: HttpClientV2,
  appConfig: FrontendAppConfig
)(implicit ec: ExecutionContext) {

  def getReportingStatus(zReference: String)(implicit hc: HeaderCarrier): Future[ReportingStatus] =
    httpClient
      .get(url"${appConfig.disaReturnsSubmissionBaseUrl}/disa-returns-submission/monthly/$zReference/reporting-status")
      .setHeader("Authorization" -> appConfig.internalAuthToken)
      .execute[HttpResponse]
      .flatMap { response =>
        if (response.status == OK) {
          Future.successful(response.json.as[ReportingStatus])
        } else {
          Future.failed(UpstreamErrorResponse("Failed to get submission reporting status", response.status))
        }
      }
}
