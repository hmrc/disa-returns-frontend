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
import play.api.http.Status.*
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

  private val validatedFileUploadJson =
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

  "BackendConnector" - {

    "must retrieve a stored monthly return" in {
      stubGet(monthlyReturnPath, okJson(monthlyReturnJson))

      connector.retrieve(testZReference, testTaxYear, testMonth).futureValue.value mustEqual monthlyReturn
    }

    "must return None when retrieve returns NotFound" in {
      stubGet(monthlyReturnPath, notFound())

      connector.retrieve(testZReference, testTaxYear, testMonth).futureValue must not be defined
    }

    "must fail when retrieve returns a server error" in {
      stubGet(monthlyReturnPath, serverError())

      upstreamStatusOf(connector.retrieve(testZReference, testTaxYear, testMonth)) mustBe INTERNAL_SERVER_ERROR
    }

    "must create a monthly return" in {
      stubPost(monthlyReturnPath, created().withHeader("Content-Type", "application/json").withBody(createResponseJson))

      connector.createMonthlyReturn(true, testZReference, testTaxYear, testMonth).futureValue mustEqual monthlyReturn
      wireMockServer.verify(
        postRequestedFor(urlEqualTo(monthlyReturnPath)).withRequestBody(equalToJson(createRequestJson))
      )
    }

    "must fail when creating a monthly return returns a server error" in {
      stubPost(monthlyReturnPath, serverError())

      upstreamStatusOf(
        connector.createMonthlyReturn(true, testZReference, testTaxYear, testMonth)
      ) mustBe INTERNAL_SERVER_ERROR
    }

    "must fail when creating a monthly return returns an invalid response body" in {
      stubPost(
        monthlyReturnPath,
        created().withHeader("Content-Type", "application/json").withBody("""{"unexpected": true}""")
      )

      connector
        .createMonthlyReturn(true, testZReference, testTaxYear, testMonth)
        .failed
        .futureValue mustBe a[JsValidationException]
    }

    "must update nilReturn on an existing monthly return" in {
      stubPut(updateNilReturnPath, okJson(monthlyReturnJson))

      connector.updateNilReturn(true, testZReference, testTaxYear, testMonth).futureValue mustEqual monthlyReturn
      wireMockServer.verify(
        putRequestedFor(urlEqualTo(updateNilReturnPath)).withRequestBody(equalToJson(updateRequestJson))
      )
    }

    Seq(NOT_FOUND, INTERNAL_SERVER_ERROR).foreach { status =>
      s"must fail when updating nilReturn returns status $status" in {
        stubPut(updateNilReturnPath, aResponse().withStatus(status))

        upstreamStatusOf(connector.updateNilReturn(true, testZReference, testTaxYear, testMonth)) mustBe status
      }
    }

    "must create a file upload" in {
      stubPost(createFileUploadPath, created().withHeader("Location", s"$createFileUploadPath/$testReference"))

      connector.createFileUpload(testZReference, testTaxYear, testMonth, testReference).futureValue

      wireMockServer.verify(
        postRequestedFor(urlEqualTo(createFileUploadPath)).withRequestBody(equalToJson(createFileUploadRequestJson))
      )
    }

    "must fail when creating a file upload returns an error status" in {
      stubPost(createFileUploadPath, notFound())

      upstreamStatusOf(
        connector.createFileUpload(testZReference, testTaxYear, testMonth, testReference)
      ) mustBe NOT_FOUND
    }

    "must fail when creating a file upload returns an unexpected success status" in {
      stubPost(createFileUploadPath, ok())

      upstreamStatusOf(connector.createFileUpload(testZReference, testTaxYear, testMonth, testReference)) mustBe OK
    }

    "must declare a monthly return" in {
      stubPost(declarationPath, noContent())

      connector.declareMonthlyReturn(testZReference, testTaxYear, testMonth).futureValue

      wireMockServer.verify(postRequestedFor(urlEqualTo(declarationPath)))
    }

    "must fail when declaring a monthly return returns an error status" in {
      stubPost(declarationPath, aResponse().withStatus(CONFLICT))

      upstreamStatusOf(connector.declareMonthlyReturn(testZReference, testTaxYear, testMonth)) mustBe CONFLICT
    }

    "must fail when declaring a monthly return returns an unexpected success status" in {
      stubPost(declarationPath, ok())

      upstreamStatusOf(connector.declareMonthlyReturn(testZReference, testTaxYear, testMonth)) mustBe OK
    }

    "must retrieve a file upload with its row-level validation details" in {
      stubGet(fileUploadPath, okJson(validatedFileUploadJson))

      val result = connector.getFileUpload(testZReference, testTaxYear, testMonth, testReference).futureValue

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
      stubGet(fileUploadPath, notFound())

      connector.getFileUpload(testZReference, testTaxYear, testMonth, testReference).futureValue mustBe None
    }

    "must fail when retrieving a file upload returns a server error" in {
      stubGet(fileUploadPath, serverError())

      upstreamStatusOf(
        connector.getFileUpload(testZReference, testTaxYear, testMonth, testReference)
      ) mustBe INTERNAL_SERVER_ERROR
    }

    "must delete a file upload" in {
      stubDelete(fileUploadPath, noContent())

      connector.deleteFileUpload(testZReference, testTaxYear, testMonth, testReference).futureValue

      wireMockServer.verify(deleteRequestedFor(urlEqualTo(fileUploadPath)))
    }

    "must fail when deleting a file upload returns an error status" in {
      stubDelete(fileUploadPath, notFound())

      upstreamStatusOf(
        connector.deleteFileUpload(testZReference, testTaxYear, testMonth, testReference)
      ) mustBe NOT_FOUND
    }
  }
}
