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

package config

import base.SpecBase
import com.typesafe.config.ConfigFactory
import org.apache.pekko.Done
import org.apache.pekko.actor.ActorSystem
import org.mockito.ArgumentMatchers.{any, eq as eqTo}
import org.mockito.Mockito.{never, times, verify, when}
import org.scalatest.BeforeAndAfterAll
import org.scalatestplus.mockito.MockitoSugar.mock
import play.api.http.HttpVerbs.{GET, POST}
import play.api.http.Status.*
import play.api.libs.concurrent.DefaultFutures
import play.api.libs.json.{JsValue, Json}
import uk.gov.hmrc.http.*
import uk.gov.hmrc.http.client.{HttpClientV2, RequestBuilder}

import scala.concurrent.Future

class InternalAuthTokenInitialiserSpec extends SpecBase with BeforeAndAfterAll {

  private val actorSystem       = ActorSystem("InternalAuthTokenInitialiserSpec")
  private val config            =
    ConfigFactory.parseString("http-verbs.retries.intervals = [10ms]").withFallback(ConfigFactory.load())
  private val internalAuthUrl   = "http://localhost:8470"
  private val tokenUrl          = s"$internalAuthUrl/test-only/token"
  private val internalAuthToken = "test-internal-auth-token"
  private val expectedBody      = Json.obj(
    "token"       -> internalAuthToken,
    "principal"   -> "disa-returns-frontend",
    "permissions" -> Json.arr(
      Json.obj(
        "resourceType"     -> "disa-returns-submission",
        "resourceLocation" -> "*",
        "actions"          -> Json.arr("READ")
      )
    )
  )

  override protected def afterAll(): Unit = {
    actorSystem.terminate()
    super.afterAll()
  }

  private trait TestSetup {
    val httpClient: HttpClientV2           = mock[HttpClientV2]
    val getRequestBuilder: RequestBuilder  = mock[RequestBuilder]
    val postRequestBuilder: RequestBuilder = mock[RequestBuilder]
    val appConfig: FrontendAppConfig       = mock[FrontendAppConfig]

    when(appConfig.internalAuthService).thenReturn(internalAuthUrl)
    when(appConfig.internalAuthToken).thenReturn(internalAuthToken)
    when(appConfig.appName).thenReturn("disa-returns-frontend")
    when(httpClient.get(any())(any())).thenReturn(getRequestBuilder)
    when(httpClient.post(any())(any())).thenReturn(postRequestBuilder)
    when(getRequestBuilder.setHeader(any())).thenReturn(getRequestBuilder)
    when(postRequestBuilder.withBody(any[JsValue]())(any(), any(), any())).thenReturn(postRequestBuilder)

    def tokenCheckReturns(status: Int): Unit = respondWith(getRequestBuilder, GET, status)

    def tokenCreationReturns(status: Int): Unit = respondWith(postRequestBuilder, POST, status)

    private def respondWith(builder: RequestBuilder, method: String, status: Int): Unit =
      when(builder.execute[Any](any(), any())).thenAnswer { invocation =>
        val reads = invocation.getArgument[HttpReads[Any]](0)
        Future(reads.read(method, tokenUrl, HttpResponse(status)))
      }

    lazy val initialiser = new InternalAuthTokenInitialiserImpl(
      actorSystem,
      appConfig,
      config,
      httpClient,
      new DefaultFutures(actorSystem)
    )
  }

  "InternalAuthTokenInitialiserImpl" - {

    "must not create a token when the existing token is already valid" in new TestSetup {
      tokenCheckReturns(OK)

      initialiser.initialised.futureValue mustBe Done
      verify(getRequestBuilder).setHeader("Authorization" -> internalAuthToken)
      verify(httpClient, never()).post(any())(any())
    }

    "must create a token with READ permission on disa-returns-submission when the token is not valid" in new TestSetup {
      tokenCheckReturns(NOT_FOUND)
      tokenCreationReturns(CREATED)

      initialiser.initialised.futureValue mustBe Done
      verify(httpClient).post(eqTo(url"$tokenUrl"))(any())
      verify(postRequestBuilder).withBody(eqTo(expectedBody))(any(), any(), any())
    }

    "must fail without retrying when token creation returns an unexpected success status" in new TestSetup {
      tokenCheckReturns(NOT_FOUND)
      tokenCreationReturns(OK)

      initialiser.initialised.failed.futureValue mustBe a[RuntimeException]
      verify(postRequestBuilder, times(1)).execute[Any](any(), any())
    }

    "must retry and then fail when token creation returns an error status" in new TestSetup {
      tokenCheckReturns(NOT_FOUND)
      tokenCreationReturns(FORBIDDEN)

      initialiser.initialised.failed.futureValue mustBe an[UpstreamErrorResponse]
      verify(postRequestBuilder, times(2)).execute[Any](any(), any())
    }

    "must retry and then fail when checking the token returns a server error" in new TestSetup {
      tokenCheckReturns(SERVICE_UNAVAILABLE)

      initialiser.initialised.failed.futureValue mustBe an[UpstreamErrorResponse]
      verify(getRequestBuilder, times(2)).execute[Any](any(), any())
      verify(httpClient, never()).post(any())(any())
    }
  }

  "NoOpInternalAuthTokenInitialiser" - {
    "must complete immediately" in {
      new NoOpInternalAuthTokenInitialiser().initialised.futureValue mustBe Done
    }
  }
}
