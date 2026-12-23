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
import models.upscan.*
import uk.gov.hmrc.http.*
import play.api.http.Status.*

class UpscanConnectorISpec extends ISpecBase {

  private lazy val connector = inject[UpscanConnector]

  private val initiatePath = "/upscan/v2/initiate"

  private val initiateRequest = UpscanInitiateRequest(
    callbackUrl = "http://localhost:1200/callback",
    successRedirect = Some("http://localhost:1200/success"),
    errorRedirect = Some("http://localhost:1200/error"),
    minimumFileSize = Some(1L),
    maximumFileSize = Some(1024L),
    expectedFileType = Some("text/csv")
  )

  private val initiateRequestJson =
    """
      |{
      |  "callbackUrl": "http://localhost:1200/callback",
      |  "successRedirect": "http://localhost:1200/success",
      |  "errorRedirect": "http://localhost:1200/error",
      |  "minimumFileSize": 1,
      |  "maximumFileSize": 1024,
      |  "expectedFileType": "text/csv"
      |}
      |""".stripMargin

  private val initiateResponseJson =
    """
      |{
      |  "reference": "11370e18-6e24-453e-b45a-76d3e32ea33d",
      |  "uploadRequest": {
      |    "href": "https://bucketName.s3.eu-west-2.amazonaws.com",
      |    "fields": {
      |      "key": "11370e18-6e24-453e-b45a-76d3e32ea33d",
      |      "acl": "private"
      |    }
      |  }
      |}
      |""".stripMargin

  "UpscanConnector.initiateUpload" - {

    "must post the initiate request and return the upload details" in {
      wireMockServer.stubFor(
        post(urlEqualTo(initiatePath))
          .withRequestBody(equalToJson(initiateRequestJson))
          .willReturn(okJson(initiateResponseJson))
      )

      val result = connector.initiateUpload(initiateRequest)(HeaderCarrier()).futureValue

      result mustBe UpscanInitiateResponse(
        reference = "11370e18-6e24-453e-b45a-76d3e32ea33d",
        uploadRequest = UploadRequest(
          href = "https://bucketName.s3.eu-west-2.amazonaws.com",
          fields = Map("key" -> "11370e18-6e24-453e-b45a-76d3e32ea33d", "acl" -> "private")
        )
      )
      wireMockServer.verify(
        1,
        postRequestedFor(urlEqualTo(initiatePath)).withRequestBody(equalToJson(initiateRequestJson))
      )
    }

    Seq(BAD_REQUEST, INTERNAL_SERVER_ERROR, SERVICE_UNAVAILABLE).foreach { status =>
      s"must fail when upscan returns status $status" in {
        wireMockServer.stubFor(post(urlEqualTo(initiatePath)).willReturn(aResponse().withStatus(status)))

        val error = connector.initiateUpload(initiateRequest)(HeaderCarrier()).failed.futureValue

        error mustBe an[UpstreamErrorResponse]
        error.asInstanceOf[UpstreamErrorResponse].statusCode mustBe status
      }
    }

    "must fail when upscan returns a response that cannot be parsed" in {
      wireMockServer.stubFor(post(urlEqualTo(initiatePath)).willReturn(okJson("""{"reference": "abc"}""")))

      connector.initiateUpload(initiateRequest)(HeaderCarrier()).failed.futureValue mustBe a[JsValidationException]
    }
  }
}
