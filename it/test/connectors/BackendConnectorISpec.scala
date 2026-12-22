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
import models.*
import uk.gov.hmrc.http.*

class BackendConnectorISpec extends ISpecBase {

  private lazy val connector = inject[BackendConnector]

  private val monthlyReturn               = MonthlyReturn(
    submissionId = testSubmissionId,
    nilReturn = true
  )
  private val monthlyReturnJson           =
    s"""
      |{
      |  "zReference": "$testZReference",
      |  "submissionId": "$testSubmissionId",
      |  "taxYear": "$testTaxYear",
      |  "month": $testMonth,
      |  "nilReturn": true,
      |  "fileUploads": [],
      |  "createdOn": "2026-03-15T12:00:00Z",
      |  "lastUpdated": "2026-03-15T12:00:00Z"
      |}
      |""".stripMargin
  private val createRequestJson           =
    """
      |{
      |  "nilReturn": true
      |}
      |""".stripMargin
  private val createResponseJson          =
    s"""
      |{
      |  "submissionId": "$testSubmissionId"
      |}
      |""".stripMargin
  private val updateRequestJson           =
    """
      |{
      |  "value": true
      |}
      |""".stripMargin
  private val testReference               = "2b4d6f3a-8c1e-4e4b-9c7a-123456789abc"
  private val createFileUploadRequestJson =
    s"""
      |{
      |  "reference": "$testReference"
      |}
      |""".stripMargin

  private val monthlyReturnPath    =
    s"/disa-returns-backend/monthly/$testZReference/$testTaxYear/$testMonth"
  private val declarationPath      = s"$monthlyReturnPath/declarations"
  private val updateNilReturnPath  = s"$monthlyReturnPath/nilReturn"
  private val createFileUploadPath = s"$monthlyReturnPath/files"
  private val fileUploadPath       = s"$monthlyReturnPath/files/$testReference"

  "BackendConnector" - {

    "must retrieve a stored monthly return" in {
      wireMockServer.stubFor(
        get(urlEqualTo(monthlyReturnPath))
          .willReturn(okJson(monthlyReturnJson))
      )

      val result = connector.retrieve(testZReference, testTaxYear, testMonth)(HeaderCarrier()).futureValue

      result.value mustEqual monthlyReturn
    }

    "must return None when retrieve returns NotFound" in {
      wireMockServer.stubFor(
        get(urlEqualTo(monthlyReturnPath))
          .willReturn(notFound())
      )

      val result = connector.retrieve(testZReference, testTaxYear, testMonth)(HeaderCarrier()).futureValue

      result must not be defined
    }

    "must fail when retrieve returns a server error" in {
      wireMockServer.stubFor(
        get(urlEqualTo(monthlyReturnPath))
          .willReturn(serverError())
      )

      val result = connector.retrieve(testZReference, testTaxYear, testMonth)(HeaderCarrier()).failed.futureValue

      result mustBe an[UpstreamErrorResponse]
      result.asInstanceOf[UpstreamErrorResponse].statusCode mustBe 500
    }

    "must create a monthly return" in {
      wireMockServer.stubFor(
        post(urlEqualTo(monthlyReturnPath))
          .withRequestBody(equalToJson(createRequestJson))
          .willReturn(created().withHeader("Content-Type", "application/json").withBody(createResponseJson))
      )

      val result = connector
        .createMonthlyReturn(true, testZReference, testTaxYear, testMonth)(HeaderCarrier())
        .futureValue

      result mustEqual monthlyReturn
      wireMockServer.verify(
        postRequestedFor(urlEqualTo(monthlyReturnPath))
          .withRequestBody(equalToJson(createRequestJson))
      )
    }

    "must fail when creating a monthly return returns a server error" in {
      wireMockServer.stubFor(
        post(urlEqualTo(monthlyReturnPath))
          .willReturn(serverError())
      )

      val result = connector
        .createMonthlyReturn(true, testZReference, testTaxYear, testMonth)(HeaderCarrier())
        .failed
        .futureValue

      result mustBe an[UpstreamErrorResponse]
      result.asInstanceOf[UpstreamErrorResponse].statusCode mustBe 500
    }

    "must fail when creating a monthly return returns an invalid response body" in {
      wireMockServer.stubFor(
        post(urlEqualTo(monthlyReturnPath))
          .willReturn(created().withHeader("Content-Type", "application/json").withBody("""{"unexpected": true}"""))
      )

      val result = connector
        .createMonthlyReturn(true, testZReference, testTaxYear, testMonth)(HeaderCarrier())
        .failed
        .futureValue

      result mustBe a[JsValidationException]
    }

    "must update nilReturn on an existing monthly return" in {
      wireMockServer.stubFor(
        put(urlEqualTo(updateNilReturnPath))
          .withRequestBody(equalToJson(updateRequestJson))
          .willReturn(okJson(monthlyReturnJson))
      )

      val result = connector
        .updateNilReturn(true, testZReference, testTaxYear, testMonth)(HeaderCarrier())
        .futureValue

      result mustEqual monthlyReturn
      wireMockServer.verify(
        putRequestedFor(urlEqualTo(updateNilReturnPath))
          .withRequestBody(equalToJson(updateRequestJson))
      )
    }

    Seq(404, 500).foreach { status =>
      s"must fail when updating nilReturn returns status $status" in {
        wireMockServer.stubFor(
          put(urlEqualTo(updateNilReturnPath))
            .willReturn(aResponse().withStatus(status))
        )

        val result = connector
          .updateNilReturn(true, testZReference, testTaxYear, testMonth)(HeaderCarrier())
          .failed
          .futureValue

        result mustBe an[UpstreamErrorResponse]
        result.asInstanceOf[UpstreamErrorResponse].statusCode mustBe status
      }
    }

    "must create a file upload" in {
      wireMockServer.stubFor(
        post(urlEqualTo(createFileUploadPath))
          .withRequestBody(equalToJson(createFileUploadRequestJson))
          .willReturn(created().withHeader("Location", s"$createFileUploadPath/$testReference"))
      )

      connector
        .createFileUpload(testZReference, testTaxYear, testMonth, testReference)(HeaderCarrier())
        .futureValue

      wireMockServer.verify(
        postRequestedFor(urlEqualTo(createFileUploadPath))
          .withRequestBody(equalToJson(createFileUploadRequestJson))
      )
    }

    "must fail when creating a file upload returns an error status" in {
      wireMockServer.stubFor(
        post(urlEqualTo(createFileUploadPath))
          .withRequestBody(equalToJson(createFileUploadRequestJson))
          .willReturn(notFound())
      )

      val result = connector
        .createFileUpload(testZReference, testTaxYear, testMonth, testReference)(HeaderCarrier())
        .failed
        .futureValue

      result mustBe a[UpstreamErrorResponse]
    }

    "must fail when creating a file upload returns an unexpected success status" in {
      wireMockServer.stubFor(
        post(urlEqualTo(createFileUploadPath))
          .willReturn(ok())
      )

      val result = connector
        .createFileUpload(testZReference, testTaxYear, testMonth, testReference)(HeaderCarrier())
        .failed
        .futureValue

      result mustBe an[UpstreamErrorResponse]
      result.asInstanceOf[UpstreamErrorResponse].statusCode mustBe 200
    }

    "must declare a monthly return" in {
      wireMockServer.stubFor(
        post(urlEqualTo(declarationPath))
          .willReturn(noContent())
      )

      connector
        .declareMonthlyReturn(testZReference, testTaxYear, testMonth)(HeaderCarrier())
        .futureValue

      wireMockServer.verify(
        postRequestedFor(urlEqualTo(declarationPath))
      )
    }

    "must fail when declaring a monthly return returns an error status" in {
      wireMockServer.stubFor(
        post(urlEqualTo(declarationPath))
          .willReturn(aResponse().withStatus(409))
      )

      val result = connector
        .declareMonthlyReturn(testZReference, testTaxYear, testMonth)(HeaderCarrier())
        .failed
        .futureValue

      result mustBe a[UpstreamErrorResponse]
    }

    "must fail when declaring a monthly return returns an unexpected success status" in {
      wireMockServer.stubFor(
        post(urlEqualTo(declarationPath))
          .willReturn(ok())
      )

      val result = connector
        .declareMonthlyReturn(testZReference, testTaxYear, testMonth)(HeaderCarrier())
        .failed
        .futureValue

      result mustBe an[UpstreamErrorResponse]
      result.asInstanceOf[UpstreamErrorResponse].statusCode mustBe 200
    }

    "must retrieve a file upload with its row-level validation details" in {
      wireMockServer.stubFor(
        get(urlEqualTo(fileUploadPath)).willReturn(
          okJson(
            s"""
               |{
               |  "reference": "$testReference",
               |  "status": "VALIDATION_FAILURE",
               |  "fileUploadDetails": {
               |    "fileName": "return.csv",
               |    "validation": {
               |      "rowsValidated": 5,
               |      "validationErrors": 1,
               |      "status": "ValidationFailed",
               |      "inlineErrors": [{"rowNumber": 3, "errorCodes": ["E001"]}]
               |    }
               |  }
               |}
               |""".stripMargin
          )
        )
      )

      val result = connector
        .getFileUpload(testZReference, testTaxYear, testMonth, testReference)(HeaderCarrier())
        .futureValue

      val validation = ValidationResult(
        rowsValidated = 5,
        validationErrors = 1,
        status = FileUploadValidationStatus.ValidationFailed,
        inlineErrors = Seq(InlineError(3, Seq("E001")))
      )
      result.value mustEqual FileUpload(
        testReference,
        FileUploadStatus.ValidationFailure,
        Some(FileUploadDetails("return.csv", Some(validation)))
      )
      wireMockServer.verify(1, getRequestedFor(urlEqualTo(fileUploadPath)))
    }

    "must return None when the file upload is not found" in {
      wireMockServer.stubFor(get(urlEqualTo(fileUploadPath)).willReturn(notFound()))

      connector
        .getFileUpload(testZReference, testTaxYear, testMonth, testReference)(HeaderCarrier())
        .futureValue mustBe None
    }

    "must fail when retrieving a file upload returns a server error" in {
      wireMockServer.stubFor(get(urlEqualTo(fileUploadPath)).willReturn(serverError()))

      val result = connector
        .getFileUpload(testZReference, testTaxYear, testMonth, testReference)(HeaderCarrier())
        .failed
        .futureValue

      result mustBe an[UpstreamErrorResponse]
      result.asInstanceOf[UpstreamErrorResponse].statusCode mustBe 500
    }

    "must delete a file upload" in {
      wireMockServer.stubFor(
        delete(urlEqualTo(fileUploadPath))
          .willReturn(noContent())
      )

      connector
        .deleteFileUpload(testZReference, testTaxYear, testMonth, testReference)(HeaderCarrier())
        .futureValue

      wireMockServer.verify(
        deleteRequestedFor(urlEqualTo(fileUploadPath))
      )
    }

    "must fail when deleting a file upload returns an error status" in {
      wireMockServer.stubFor(
        delete(urlEqualTo(fileUploadPath))
          .willReturn(notFound())
      )

      val result = connector
        .deleteFileUpload(testZReference, testTaxYear, testMonth, testReference)(HeaderCarrier())
        .failed
        .futureValue

      result mustBe a[UpstreamErrorResponse]
    }
  }
}
