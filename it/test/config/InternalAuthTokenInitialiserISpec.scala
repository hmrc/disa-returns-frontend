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

import base.ISpecBase
import com.github.tomakehurst.wiremock.client.WireMock.*
import org.apache.pekko.Done
import play.api.Application
import play.api.test.Helpers.running
import uk.gov.hmrc.http.UpstreamErrorResponse
import play.api.http.Status.*

class InternalAuthTokenInitialiserISpec extends ISpecBase {

  private val tokenPath         = "/test-only/token"
  private val internalAuthToken = "test-internal-auth-token"
  private val expectedBody      =
    s"""
      |{
      |  "token": "$internalAuthToken",
      |  "principal": "disa-returns-frontend",
      |  "permissions": [
      |    {
      |      "resourceType": "disa-returns-submission",
      |      "resourceLocation": "*",
      |      "actions": ["READ"]
      |    }
      |  ]
      |}
      |""".stripMargin

  private def application: Application =
    applicationBuilder
      .configure(
        "microservice.services.internal-auth.protocol" -> "http",
        "microservice.services.internal-auth.host"     -> "localhost",
        "microservice.services.internal-auth.port"     -> wireMockServer.port(),
        "internal-auth.token"                          -> internalAuthToken,
        "appName"                                      -> "disa-returns-frontend",
        "http-verbs.retries.intervals"                 -> Seq("10ms"),
        "create-internal-auth-token-on-start"          -> false
      )
      .build()

  private def withInitialiser(test: InternalAuthTokenInitialiserImpl => Unit): Unit = {
    val app = application
    running(app)(test(app.injector.instanceOf[InternalAuthTokenInitialiserImpl]))
  }

  private def stubTokenCheck(status: Int): Unit =
    wireMockServer.stubFor(
      get(urlEqualTo(tokenPath))
        .withHeader("Authorization", equalTo(internalAuthToken))
        .willReturn(aResponse().withStatus(status))
    )

  private def stubTokenCreation(status: Int): Unit =
    wireMockServer.stubFor(
      post(urlEqualTo(tokenPath))
        .withRequestBody(equalToJson(expectedBody))
        .willReturn(aResponse().withStatus(status))
    )

  "InternalAuthTokenInitialiserImpl" - {

    "must not create a token when the existing token is already valid" in {
      stubTokenCheck(OK)

      withInitialiser(_.initialised.futureValue mustBe Done)

      wireMockServer.verify(0, postRequestedFor(urlEqualTo(tokenPath)))
    }

    "must create a token with READ permission on disa-returns-submission when the token is not valid" in {
      stubTokenCheck(NOT_FOUND)
      stubTokenCreation(CREATED)

      withInitialiser(_.initialised.futureValue mustBe Done)

      wireMockServer.verify(1, postRequestedFor(urlEqualTo(tokenPath)).withRequestBody(equalToJson(expectedBody)))
    }

    "must fail without retrying when token creation returns an unexpected success status" in {
      stubTokenCheck(NOT_FOUND)
      stubTokenCreation(OK)

      withInitialiser(_.initialised.failed.futureValue mustBe a[RuntimeException])

      wireMockServer.verify(1, postRequestedFor(urlEqualTo(tokenPath)))
    }

    "must retry and then fail when token creation returns an error status" in {
      stubTokenCheck(NOT_FOUND)
      stubTokenCreation(FORBIDDEN)

      withInitialiser(_.initialised.failed.futureValue mustBe an[UpstreamErrorResponse])

      wireMockServer.verify(2, postRequestedFor(urlEqualTo(tokenPath)))
    }

    "must retry and then fail when checking the token returns a server error" in {
      stubTokenCheck(SERVICE_UNAVAILABLE)

      withInitialiser(_.initialised.failed.futureValue mustBe an[UpstreamErrorResponse])

      wireMockServer.verify(2, getRequestedFor(urlEqualTo(tokenPath)))
      wireMockServer.verify(0, postRequestedFor(urlEqualTo(tokenPath)))
    }
  }

  "NoOpInternalAuthTokenInitialiser" - {
    "must complete without calling internal-auth" in {
      new NoOpInternalAuthTokenInitialiser().initialised.futureValue mustBe Done

      wireMockServer.verify(0, anyRequestedFor(anyUrl()))
    }
  }
}
