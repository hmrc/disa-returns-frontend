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

import base.ISpecBase
import com.github.tomakehurst.wiremock.client.WireMock.*
import play.api.libs.json.JsResultException
import uk.gov.hmrc.http.*
import play.api.http.Status.*

class DisaAccountConnectorISpec extends ISpecBase {

  private lazy val connector = inject[DisaAccountConnector]

  private val registrationPath = s"/disa-account/registration/$testZReference"

  private val preferencesPath = "/disa-account/agents/preferences"

  "DisaAccountConnector.getAgentZReference" - {
    "must retrieve the selected reference using the current credentials" in {
      wireMockServer.stubFor(
        get(urlEqualTo(preferencesPath))
          .withHeader("Authorization", equalTo("Bearer agent-token"))
          .willReturn(okJson(s"""{"zReference":"$testZReference"}"""))
      )

      val hc = HeaderCarrier(authorization = Some(Authorization("Bearer agent-token")))
      connector.getAgentZReference()(hc).futureValue mustBe Some(testZReference)
      wireMockServer.verify(1, getRequestedFor(urlEqualTo(preferencesPath)))
    }

    Seq("{}", """{"zReference":null}""", """{"zReference":""}""", """{"zReference":"   "}""")
      .foreach { body =>
        s"must return None for an absent reference in $body" in {
          wireMockServer.stubFor(get(urlEqualTo(preferencesPath)).willReturn(okJson(body)))
          connector.getAgentZReference()(HeaderCarrier()).futureValue mustBe None
        }
      }

    "must return None when preferences do not exist or have expired" in {
      wireMockServer.stubFor(get(urlEqualTo(preferencesPath)).willReturn(notFound()))
      connector.getAgentZReference()(HeaderCarrier()).futureValue mustBe None
    }

    Seq(BAD_REQUEST, UNAUTHORIZED, FORBIDDEN, INTERNAL_SERVER_ERROR, SERVICE_UNAVAILABLE).foreach { status =>
      s"must preserve upstream status $status" in {
        wireMockServer.stubFor(get(urlEqualTo(preferencesPath)).willReturn(aResponse().withStatus(status)))
        val error = connector.getAgentZReference()(HeaderCarrier()).failed.futureValue
        error mustBe an[UpstreamErrorResponse]
        error.asInstanceOf[UpstreamErrorResponse].statusCode mustBe status
      }
    }

    "must fail when the reference has an invalid type" in {
      wireMockServer.stubFor(get(urlEqualTo(preferencesPath)).willReturn(okJson("""{"zReference":123}""")))
      connector.getAgentZReference()(HeaderCarrier()).failed.futureValue mustBe a[JsResultException]
    }

    "must fail when the response is not JSON" in {
      wireMockServer.stubFor(get(urlEqualTo(preferencesPath)).willReturn(ok("invalid JSON")))
      connector.getAgentZReference()(HeaderCarrier()).failed.futureValue mustBe a[Exception]
    }
  }

  "DisaAccountConnector.getCompanyName" - {

    "must return the company name from the registration details" in {
      wireMockServer.stubFor(
        get(urlEqualTo(registrationPath))
          .willReturn(
            okJson(
              s"""
                |{
                |  "groupId": "$testGroupId",
                |  "businessVerification": {
                |    "ctUtr": "1234567890",
                |    "companyName": "$testCompanyName",
                |    "companyNumber": "12345678"
                |  },
                |  "isaProductsChangeUnderReview": false
                |}
                |""".stripMargin
            )
          )
      )

      connector.getCompanyName(testZReference)(HeaderCarrier()).futureValue mustBe Some(testCompanyName)

      wireMockServer.verify(1, getRequestedFor(urlEqualTo(registrationPath)))
    }

    "must return None when the registration details have no company name" in {
      wireMockServer.stubFor(
        get(urlEqualTo(registrationPath))
          .willReturn(okJson(s"""{"groupId": "$testGroupId", "isaProductsChangeUnderReview": false}"""))
      )

      connector.getCompanyName(testZReference)(HeaderCarrier()).futureValue mustBe None
    }

    "must return None when no registration details are found" in {
      wireMockServer.stubFor(
        get(urlEqualTo(registrationPath))
          .willReturn(notFound())
      )

      connector.getCompanyName(testZReference)(HeaderCarrier()).futureValue mustBe None
    }

    "must fail with an UpstreamErrorResponse for any other status" in {
      wireMockServer.stubFor(
        get(urlEqualTo(registrationPath))
          .willReturn(serverError())
      )

      val error = connector.getCompanyName(testZReference)(HeaderCarrier()).failed.futureValue

      error mustBe an[UpstreamErrorResponse]
      error.asInstanceOf[UpstreamErrorResponse].statusCode mustBe INTERNAL_SERVER_ERROR
    }
  }
}
