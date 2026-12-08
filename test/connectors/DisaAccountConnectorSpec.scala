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

import base.SpecBase
import config.FrontendAppConfig
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.{verify, when}
import org.scalatestplus.mockito.MockitoSugar.mock
import play.api.http.HttpVerbs.GET
import play.api.http.Status.*
import play.api.libs.json.{JsResultException, Json}
import uk.gov.hmrc.http.*

class DisaAccountConnectorSpec extends SpecBase {

  private val baseUrl         = "http://localhost:12105"
  private val preferencesUrl  = s"$baseUrl/disa-account/agents/preferences"
  private val registrationUrl = s"$baseUrl/disa-account/registration/$testZReference"

  private trait TestSetup extends HttpClientTestSetup {
    val appConfig = mock[FrontendAppConfig]
    when(appConfig.disaAccountBaseUrl).thenReturn(baseUrl)
    when(httpClient.get(any())(any())).thenReturn(requestBuilder)

    val connector = new DisaAccountConnector(httpClient, appConfig)
  }

  "DisaAccountConnector.getAgentZReference" - {
    "must read the selected ZReference from the preferences response" in new TestSetup {
      respondWith(GET, preferencesUrl, HttpResponse(OK, Json.obj("zReference" -> testZReference), Map.empty))

      connector.getAgentZReference().futureValue mustBe Some(testZReference)
      verify(httpClient).get(url"$preferencesUrl")
    }

    "must treat a whitespace-only reference as no selection" in new TestSetup {
      respondWith(GET, preferencesUrl, HttpResponse(OK, """{"zReference":"  "}"""))

      connector.getAgentZReference().futureValue mustBe None
    }

    "must treat missing preferences as no selection" in new TestSetup {
      respondWith(GET, preferencesUrl, HttpResponse(NOT_FOUND))

      connector.getAgentZReference().futureValue mustBe None
    }

    "must fail when the selected reference is not a string" in new TestSetup {
      respondWith(GET, preferencesUrl, HttpResponse(OK, """{"zReference":42}"""))

      connector.getAgentZReference().failed.futureValue mustBe a[JsResultException]
    }

    "must propagate forbidden preferences rather than treating them as missing" in new TestSetup {
      respondWith(GET, preferencesUrl, HttpResponse(FORBIDDEN))

      val error = connector.getAgentZReference().failed.futureValue
      error mustBe an[UpstreamErrorResponse]
      error.asInstanceOf[UpstreamErrorResponse].statusCode mustBe FORBIDDEN
    }
  }

  "DisaAccountConnector.getCompanyName" - {
    "must use the company name from the registration for the requested reference" in new TestSetup {
      val json = Json.obj("businessVerification" -> Json.obj("companyName" -> testCompanyName))
      respondWith(GET, registrationUrl, HttpResponse(OK, json, Map.empty))

      connector.getCompanyName(testZReference).futureValue mustBe Some(testCompanyName)
      verify(httpClient).get(url"$registrationUrl")
    }

    "must return no name when the registration has not been found" in new TestSetup {
      respondWith(GET, registrationUrl, HttpResponse(NOT_FOUND))

      connector.getCompanyName(testZReference).futureValue mustBe None
    }

    "must propagate a registration service failure" in new TestSetup {
      respondWith(GET, registrationUrl, HttpResponse(SERVICE_UNAVAILABLE))

      val error = connector.getCompanyName(testZReference).failed.futureValue
      error mustBe an[UpstreamErrorResponse]
      error.asInstanceOf[UpstreamErrorResponse].statusCode mustBe SERVICE_UNAVAILABLE
    }
  }
}
