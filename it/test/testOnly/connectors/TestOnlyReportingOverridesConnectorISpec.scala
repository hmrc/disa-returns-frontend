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

package testOnly.connectors

import base.ISpecBase
import com.github.tomakehurst.wiremock.client.WireMock.*
import play.api.http.Status.*
import testOnly.forms.TestOnlyReportingOverrides
import uk.gov.hmrc.http.{HeaderCarrier, UpstreamErrorResponse}

import java.time.LocalDate

class TestOnlyReportingOverridesConnectorISpec extends ISpecBase {
  private lazy val connector = inject[TestOnlyReportingOverridesConnector]

  private val overridesPath = "/disa-returns-submission/test-only/overrides"
  private val path          = s"$overridesPath/$testZReference"
  private val deletePath    = s"$overridesPath/delete"

  "TestOnlyReportingOverridesConnector.get" - {
    "must get the typed aggregate overrides exactly once" in {
      wireMockServer.stubFor(
        get(urlEqualTo(path)).willReturn(
          okJson(
            s"""{"zReference":"$testZReference","clock":{"date":"2026-06-17"},"reportingWindow":{"startDate":"2026-06-06T00:00:00Z","endDate":"2026-06-19T23:59:59.999999999Z"}}"""
          )
        )
      )

      val current = connector.get(testZReference)(HeaderCarrier()).futureValue

      current.systemDate mustBe Some(LocalDate.parse("2026-06-17"))
      current.reportingWindow mustBe Some(
        LocalDate.parse("2026-06-06") -> LocalDate.parse("2026-06-19")
      )
      wireMockServer.verify(1, getRequestedFor(urlEqualTo(path)))
    }

    "must map null clock and reporting-window overrides to None" in {
      wireMockServer.stubFor(
        get(urlEqualTo(path)).willReturn(
          okJson(
            s"""{"zReference":"$testZReference","clock":null,"reportingWindow":null}"""
          )
        )
      )

      val current = connector.get(testZReference)(HeaderCarrier()).futureValue

      current.systemDate mustBe None
      current.reportingWindow mustBe None
    }

    Seq(NOT_FOUND, INTERNAL_SERVER_ERROR).foreach { status =>
      s"must fail when submission returns status $status" in {
        wireMockServer.stubFor(get(urlEqualTo(path)).willReturn(aResponse().withStatus(status)))

        val error = connector.get(testZReference)(HeaderCarrier()).failed.futureValue

        error mustBe an[UpstreamErrorResponse]
        error.asInstanceOf[UpstreamErrorResponse].statusCode mustBe status
      }
    }
  }

  "TestOnlyReportingOverridesConnector.set" - {
    "must replace all overrides for that reference with one PUT" in {
      wireMockServer.stubFor(put(urlEqualTo(overridesPath)).willReturn(noContent()))
      val overrides = TestOnlyReportingOverrides(
        LocalDate.parse("2026-06-06"),
        LocalDate.parse("2026-06-19"),
        Some(LocalDate.parse("2026-06-17"))
      )

      connector.set(testZReference, overrides)(HeaderCarrier()).futureValue

      wireMockServer.verify(
        1,
        putRequestedFor(urlEqualTo(overridesPath)).withRequestBody(
          equalToJson(
            s"""{"zReferences":["$testZReference"],"clock":{"date":"2026-06-17"},"reportingWindow":{"startDate":"2026-06-06T00:00:00Z","endDate":"2026-06-19T23:59:59.999999999Z"}}"""
          )
        )
      )
    }

    "must send a null clock when the optional system date is empty" in {
      wireMockServer.stubFor(put(urlEqualTo(overridesPath)).willReturn(noContent()))
      val overrides = TestOnlyReportingOverrides(
        LocalDate.parse("2026-06-06"),
        LocalDate.parse("2026-06-19"),
        None
      )

      connector.set(testZReference, overrides)(HeaderCarrier()).futureValue

      wireMockServer.verify(
        1,
        putRequestedFor(urlEqualTo(overridesPath)).withRequestBody(
          equalToJson(
            s"""{"zReferences":["$testZReference"],"clock":null,"reportingWindow":{"startDate":"2026-06-06T00:00:00Z","endDate":"2026-06-19T23:59:59.999999999Z"}}"""
          )
        )
      )
    }

    "must fail when submission rejects the replacement" in {
      wireMockServer.stubFor(put(urlEqualTo(overridesPath)).willReturn(badRequest()))
      val overrides = TestOnlyReportingOverrides(
        LocalDate.parse("2026-06-06"),
        LocalDate.parse("2026-06-19"),
        None
      )

      connector.set(testZReference, overrides)(HeaderCarrier()).failed.futureValue mustBe an[UpstreamErrorResponse]
    }
  }

  "TestOnlyReportingOverridesConnector.reset" - {
    "must delete the overrides for that reference with one POST" in {
      wireMockServer.stubFor(post(urlEqualTo(deletePath)).willReturn(noContent()))

      connector.reset(testZReference)(HeaderCarrier()).futureValue

      wireMockServer.verify(
        1,
        postRequestedFor(urlEqualTo(deletePath))
          .withRequestBody(equalToJson(s"""{"zReferences":["$testZReference"]}"""))
      )
    }

    "must fail when submission cannot delete the overrides" in {
      wireMockServer.stubFor(post(urlEqualTo(deletePath)).willReturn(serviceUnavailable()))

      val error = connector.reset(testZReference)(HeaderCarrier()).failed.futureValue

      error mustBe an[UpstreamErrorResponse]
      error.asInstanceOf[UpstreamErrorResponse].statusCode mustBe SERVICE_UNAVAILABLE
    }
  }
}
