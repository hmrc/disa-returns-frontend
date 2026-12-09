/*
 * Copyright 2025 HM Revenue & Customs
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

import models.ReportingState
import config.FrontendAppConfig
import controllers.actions.*
import models.{MonthlyReturn, ReportingContext}
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.when
import org.scalatest.concurrent.{IntegrationPatience, ScalaFutures}
import org.scalatest.freespec.AnyFreeSpec
import org.scalatest.matchers.must.Matchers
import org.scalatest.{TestData as _, *}
import org.scalatestplus.mockito.MockitoSugar.mock
import play.api.Application
import play.api.i18n.{Messages, MessagesApi}
import play.api.inject.bind
import play.api.inject.guice.GuiceApplicationBuilder
import play.api.test.FakeRequest
import play.api.test.Helpers.stubControllerComponents
import services.ReportingContextSource
import uk.gov.hmrc.http.*
import uk.gov.hmrc.http.client.{HttpClientV2, RequestBuilder}

import java.time.LocalDate
import scala.concurrent.{ExecutionContext, Future}

trait SpecBase
    extends AnyFreeSpec
    with Matchers
    with TryValues
    with EitherValues
    with OptionValues
    with ScalaFutures
    with IntegrationPatience
    with TestData {

  implicit val ec: ExecutionContext                                = scala.concurrent.ExecutionContext.Implicits.global
  implicit val hc: HeaderCarrier                                   = HeaderCarrier()
  protected val mockHttpClient: HttpClientV2                       = mock[HttpClientV2]
  protected val mockRequestBuilder: RequestBuilder                 = mock[RequestBuilder]
  protected val testReportingContextSource: ReportingContextSource = new ReportingContextSource {
    override def get(zReference: String)(implicit hc: HeaderCarrier): Future[ReportingContext] =
      Future.successful(
        ReportingContext(
          LocalDate.now(testReportingWindowClock),
          reportingState = ReportingState.Open
        )
      )
  }

  protected trait HttpClientTestSetup {
    val httpClient: HttpClientV2       = mock[HttpClientV2]
    val requestBuilder: RequestBuilder = mock[RequestBuilder]

    def respondWith(method: String, url: String, response: HttpResponse): Unit =
      when(requestBuilder.execute[Any](any(), any())).thenAnswer { invocation =>
        val reads = invocation.getArgument[HttpReads[Any]](0)
        Future(reads.read(method, url, response))
      }
  }

  def messages(app: Application): Messages = app.injector.instanceOf[MessagesApi].preferred(FakeRequest())

  protected def manageIsasUrl(app: Application): String = app.injector.instanceOf[FrontendAppConfig].manageIsasUrl

  protected def applicationBuilder(
    monthlyReturn: Option[MonthlyReturn] = None
  ): GuiceApplicationBuilder = {
    val bodyParsers = stubControllerComponents().parsers

    new GuiceApplicationBuilder()
      .overrides(
        bind[IdentifierAction].toInstance(
          new FakeIdentifierAction(
            bodyParsers,
            testZReference,
            testUserDetails,
            LocalDate.now(testReportingWindowClock),
            reportingState = ReportingState.Open
          )
        ),
        bind[DataRetrievalAction].toInstance(new FakeDataRetrievalAction(monthlyReturn)),
        bind[java.time.Clock].toInstance(testReportingWindowClock),
        bind[ReportingContextSource].toInstance(testReportingContextSource),
        bind[HttpClientV2].toInstance(mockHttpClient),
        bind[RequestBuilder].toInstance(mockRequestBuilder)
      )
  }
}
