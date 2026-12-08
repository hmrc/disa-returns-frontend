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

package models

import base.SpecBase
import play.api.libs.json.*

import java.time.Instant

class MonthlyReturnSpec extends SpecBase {

  private val inlineError    = InlineError(5, Seq("E001", "E004"))
  private val validationJson = Json.obj(
    "rowsValidated"    -> 8,
    "validationErrors" -> 2,
    "status"           -> "ValidationFailed",
    "inlineErrors"     -> Json.arr(Json.obj("rowNumber" -> 5, "errorCodes" -> Json.arr("E001", "E004")))
  )

  "MonthlyReturn" - {

    "must round-trip through JSON" in {
      val monthlyReturn = MonthlyReturn(
        submissionId = testSubmissionId,
        nilReturn = true
      )

      Json.toJson(monthlyReturn).validate[MonthlyReturn] mustEqual JsSuccess(monthlyReturn)
    }

    "must read the monthly return response returned by the backend" in {
      val json = Json.obj(
        "zReference"   -> testZReference,
        "submissionId" -> testSubmissionId,
        "taxYear"      -> testTaxYear,
        "month"        -> testMonth,
        "nilReturn"    -> true,
        "fileUploads"  -> Json.arr(),
        "createdOn"    -> "2026-03-15T12:00:00Z",
        "lastUpdated"  -> "2026-03-15T12:00:00Z"
      )

      json.validate[MonthlyReturn] mustEqual JsSuccess(
        MonthlyReturn(testSubmissionId, nilReturn = true)
      )
    }

    Seq(JsString("not-a-uuid"), JsNumber(123)).foreach { submissionId =>
      s"must reject an invalid submission ID ($submissionId)" in {
        val json = Json.obj("submissionId" -> submissionId, "nilReturn" -> true)

        json.validate[MonthlyReturn] mustEqual JsError(JsPath \ "submissionId", "error.expected.uuid")
      }
    }

    "must read successful file upload details returned by the backend" in {
      val json = Json.obj(
        "zReference"   -> testZReference,
        "submissionId" -> testSubmissionId,
        "taxYear"      -> testTaxYear,
        "month"        -> testMonth,
        "nilReturn"    -> false,
        "fileUploads"  -> Json.arr(
          Json.obj(
            "reference"         -> "successful-reference",
            "status"            -> FileUploadStatus.UpscanSuccess,
            "createdOn"         -> "2026-03-15T12:00:00Z",
            "fileUploadDetails" -> Json.obj(
              "fileName"          -> "return.csv",
              "fileMimeType"      -> "text/csv",
              "uploadTimestamp"   -> "2026-03-15T12:01:00Z",
              "checksum"          -> "checksum",
              "size"              -> 123,
              "upscanDownloadUrl" -> "https://example.com/file",
              "upscanCompletedOn" -> "2026-03-15T12:02:00Z"
            )
          )
        ),
        "declaredOn"   -> "2026-03-15T12:03:00Z",
        "createdOn"    -> "2026-03-15T12:00:00Z",
        "lastUpdated"  -> "2026-03-15T12:00:00Z"
      )

      json.validate[MonthlyReturn] mustEqual JsSuccess(
        MonthlyReturn(
          testSubmissionId,
          nilReturn = false,
          fileUploads = Seq(
            FileUpload(
              reference = "successful-reference",
              status = FileUploadStatus.UpscanSuccess,
              fileUploadDetails = Some(FileUploadDetails("return.csv"))
            )
          ),
          declaredOn = Some(Instant.parse("2026-03-15T12:03:00Z"))
        )
      )
    }

    "must preserve inline validation errors in a monthly return's JSON" in {
      val json          = Json.obj(
        "submissionId" -> testSubmissionId.toString,
        "nilReturn"    -> false,
        "fileUploads"  -> Json.arr(
          Json.obj(
            "reference"         -> "invalid-upload",
            "status"            -> "VALIDATION_FAILURE",
            "fileUploadDetails" -> Json.obj("fileName" -> "return.csv", "validation" -> validationJson)
          )
        )
      )
      val validation    = ValidationResult(8, 2, FileUploadValidationStatus.ValidationFailed, Seq(inlineError))
      val upload        = FileUpload(
        "invalid-upload",
        FileUploadStatus.ValidationFailure,
        Some(FileUploadDetails("return.csv", Some(validation)))
      )
      val monthlyReturn = emptyMonthlyReturn.copy(fileUploads = Seq(upload))

      json.validate[MonthlyReturn] mustEqual JsSuccess(monthlyReturn)
      Json.toJson(monthlyReturn) mustEqual json
    }
  }

  "ValidationResult" - {
    "must default omitted inline errors to an empty list while preserving an invalid-file reason" in {
      val json     = Json.obj(
        "rowsValidated"     -> 0,
        "validationErrors"  -> 0,
        "status"            -> "InvalidFile",
        "invalidFileReason" -> "InvalidHeader"
      )
      val expected = ValidationResult(
        rowsValidated = 0,
        validationErrors = 0,
        status = FileUploadValidationStatus.InvalidFile,
        invalidFileReason = Some(InvalidFileReason.InvalidHeader)
      )

      MonthlyReturn.validationResultFormat.reads(json) mustEqual JsSuccess(expected)
      MonthlyReturn.validationResultFormat.writes(expected) mustEqual
        json + ("inlineErrors" -> Json.arr())
    }

    "must report the field path when an inline error has a non-numeric row number" in {
      val json = validationJson +
        ("inlineErrors" -> Json.arr(Json.obj("rowNumber" -> "fifth", "errorCodes" -> Json.arr("E001"))))

      val errors = MonthlyReturn.validationResultFormat.reads(json).asEither.left.value
      errors.map(_._1) must contain(JsPath \ "inlineErrors" \ 0 \ "rowNumber")
    }
  }

  "FileUpload" - {
    "must preserve the quarantine reason when the backend has no file details" in {
      val json   = Json.obj(
        "reference"      -> "quarantined-upload",
        "status"         -> "UPSCAN_QUARANTINE",
        "failureMessage" -> "EncryptedDoc"
      )
      val upload = FileUpload(
        "quarantined-upload",
        FileUploadStatus.UpscanQuarantine,
        failureMessage = Some("EncryptedDoc")
      )

      MonthlyReturn.fileUploadFormat.reads(json) mustEqual JsSuccess(upload)
      MonthlyReturn.fileUploadFormat.writes(upload) mustEqual json
    }

    Seq(
      Json.obj("fileUploadDetails" -> Json.obj("fileName" -> 42)) ->
        (JsPath \ "fileUploadDetails" \ "fileName"),
      Json.obj(
        "fileUploadDetails" -> Json.obj(
          "fileName"   -> "return.csv",
          "validation" -> (validationJson + ("rowsValidated" -> JsString("eight")))
        )
      )                                                           -> (JsPath \ "fileUploadDetails" \ "validation" \ "rowsValidated"),
      Json.obj("failureMessage" -> false)                         -> (JsPath \ "failureMessage")
    ).foreach { case (invalidFields, errorPath) =>
      s"must report invalid backend upload data at $errorPath" in {
        val json = Json.obj("reference" -> "ref", "status" -> "VALIDATION_FAILURE") ++ invalidFields

        val errors = MonthlyReturn.fileUploadFormat.reads(json).asEither.left.value
        errors.map(_._1) must contain(errorPath)
      }
    }
  }

  "FileUpload.isSuccessful" - {

    "must be true when status is VALIDATION_SUCCESS" in {
      FileUpload("ref", FileUploadStatus.ValidationSuccess).isSuccessful mustEqual true
    }

    "must be false for any other status" in {
      FileUpload("ref", FileUploadStatus.Created).isSuccessful mustEqual false
      FileUpload("ref", FileUploadStatus.UpscanSuccess).isSuccessful mustEqual false
      FileUpload("ref", FileUploadStatus.ValidationFailure).isSuccessful mustEqual false
      FileUpload("ref", FileUploadStatus.UpscanQuarantine).isSuccessful mustEqual false
    }
  }

  "FileUpload.isPasswordProtected" - {

    "must be true when the failure message is a ClamAV encrypted-document PUA signature" in {
      FileUpload(
        reference = "ref",
        status = FileUploadStatus.UpscanQuarantine,
        failureMessage = Some("PUA.Doc.Packed.EncryptedDoc-6563700-0")
      ).isPasswordProtected mustEqual true
    }

    "must be true when the failure message is just the bare signature name" in {
      FileUpload(
        reference = "ref",
        status = FileUploadStatus.UpscanQuarantine,
        failureMessage = Some("EncryptedDoc")
      ).isPasswordProtected mustEqual true
    }

    "must be false when there is no failure message" in {
      FileUpload("ref", FileUploadStatus.UpscanQuarantine).isPasswordProtected mustEqual false
    }

    "must be false for a genuine virus signature" in {
      FileUpload(
        reference = "ref",
        status = FileUploadStatus.UpscanQuarantine,
        failureMessage = Some("Win.Test.EICAR_HDB-1")
      ).isPasswordProtected mustEqual false
    }

    "must be false when the message matches but the status is not UPSCAN_QUARANTINE" in {
      FileUpload(
        reference = "ref",
        status = "UPSCAN_REJECTED",
        failureMessage = Some("EncryptedDoc")
      ).isPasswordProtected mustEqual false
    }
  }

  "CreateMonthlyReturnResponse" - {

    "must read and write the backend submission ID as a UUID string" in {
      val json     = Json.obj("submissionId" -> testSubmissionId.toString)
      val response = CreateMonthlyReturnResponse(testSubmissionId)

      json.validate[CreateMonthlyReturnResponse] mustEqual JsSuccess(response)
      Json.toJson(response) mustEqual json
    }

    "must reject a create response with an invalid submission ID" in {
      val json = Json.obj("submissionId" -> "invalid-uuid")

      json.validate[CreateMonthlyReturnResponse] mustEqual JsError(JsPath \ "submissionId", "error.expected.uuid")
    }
  }
}
