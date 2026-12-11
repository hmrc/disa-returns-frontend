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
import ch.qos.logback.classic.{Level, Logger}
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import org.slf4j.LoggerFactory
import play.api.i18n.Messages
import play.api.test.Helpers.running

import scala.jdk.CollectionConverters.*

class MonthlyReturnFileValidationErrorCodesSpec extends SpecBase {

  "MonthlyReturnFileValidationErrorCodes" - {

    "genericMessageKey must identify the safe fallback message" in {
      MonthlyReturnFileValidationErrorCodes.genericMessageKey mustEqual "monthlyReturnFileValidationErrors.generic"
    }

    "cellReference" - {

      "must return the column letter and row number for known error codes" in {
        MonthlyReturnFileValidationErrorCodes.cellReference("E010", 3) mustEqual "A3"
        MonthlyReturnFileValidationErrorCodes.cellReference("E020", 1) mustEqual "B1"
        MonthlyReturnFileValidationErrorCodes.cellReference("E030", 5) mustEqual "C5"
        MonthlyReturnFileValidationErrorCodes.cellReference("E040", 2) mustEqual "D2"
        MonthlyReturnFileValidationErrorCodes.cellReference("E050", 4) mustEqual "E4"
        MonthlyReturnFileValidationErrorCodes.cellReference("E060", 1) mustEqual "F1"
        MonthlyReturnFileValidationErrorCodes.cellReference("E070", 2) mustEqual "G2"
        MonthlyReturnFileValidationErrorCodes.cellReference("E080", 3) mustEqual "H3"
        MonthlyReturnFileValidationErrorCodes.cellReference("E090", 1) mustEqual "I1"
        MonthlyReturnFileValidationErrorCodes.cellReference("E100", 2) mustEqual "J2"
        MonthlyReturnFileValidationErrorCodes.cellReference("E110", 1) mustEqual "K1"
        MonthlyReturnFileValidationErrorCodes.cellReference("E120", 3) mustEqual "L3"
        MonthlyReturnFileValidationErrorCodes.cellReference("E130", 4) mustEqual "M4"
        MonthlyReturnFileValidationErrorCodes.cellReference("E140", 1) mustEqual "N1"
        MonthlyReturnFileValidationErrorCodes.cellReference("E150", 2) mustEqual "O2"
        MonthlyReturnFileValidationErrorCodes.cellReference("E160", 5) mustEqual "P5"
        MonthlyReturnFileValidationErrorCodes.cellReference("E170", 1) mustEqual "Q1"
        MonthlyReturnFileValidationErrorCodes.cellReference("E180", 2) mustEqual "R2"
        MonthlyReturnFileValidationErrorCodes.cellReference("E190", 3) mustEqual "S3"
      }

      "must use the row number in the cell reference" in {
        MonthlyReturnFileValidationErrorCodes.cellReference("E010", 1) mustEqual "A1"
        MonthlyReturnFileValidationErrorCodes.cellReference("E010", 10) mustEqual "A10"
      }

      "must return a row-only reference for an unknown error code" in {
        MonthlyReturnFileValidationErrorCodes.cellReference("E999", 4) mustEqual "Row 4"
      }

      "must return a row-only reference for E001 since it is not mapped to a column" in {
        MonthlyReturnFileValidationErrorCodes.cellReference("E001", 2) mustEqual "Row 2"
      }
    }

    "messageKey" - {

      "must return the i18n message key for a known error code" in {
        val application = applicationBuilder().build()

        running(application) {
          implicit val implicitMessages: Messages = messages(application)

          MonthlyReturnFileValidationErrorCodes.messageKey("E001") mustEqual "monthlyReturnFileValidationErrors.E001"
          MonthlyReturnFileValidationErrorCodes.messageKey("E010") mustEqual "monthlyReturnFileValidationErrors.E010"
          MonthlyReturnFileValidationErrorCodes.messageKey("E192") mustEqual "monthlyReturnFileValidationErrors.E192"
        }
      }

      "must return the generic key for an unknown error code" in {
        val application = applicationBuilder().build()

        running(application) {
          implicit val implicitMessages: Messages = messages(application)

          MonthlyReturnFileValidationErrorCodes.messageKey(
            "E999"
          ) mustEqual MonthlyReturnFileValidationErrorCodes.genericMessageKey
        }
      }
    }

    "warnForUnknownCodes" - {

      "must log one warning per distinct unknown code and upload reference" in {
        val application   = applicationBuilder().build()
        val logger        = LoggerFactory
          .getLogger(MonthlyReturnFileValidationErrorCodes.getClass.getName.stripSuffix("$"))
          .asInstanceOf[Logger]
        val originalLevel = logger.getLevel
        val appender      = new ListAppender[ILoggingEvent]()
        val unknownCode   = "E999"
        val otherCode     = "E998"
        val reference     = "test-file-reference"
        appender.start()
        logger.addAppender(appender)
        logger.setLevel(Level.WARN)

        try
          running(application) {
            implicit val implicitMessages: Messages = messages(application)

            MonthlyReturnFileValidationErrorCodes.warnForUnknownCodes(
              Seq(unknownCode, "E010", unknownCode, otherCode, otherCode),
              reference
            )

            val warnings = appender.list.asScala.filter(_.getLevel == Level.WARN)
            warnings.count(_.getFormattedMessage.contains(unknownCode)) mustEqual 1
            warnings.count(_.getFormattedMessage.contains(otherCode)) mustEqual 1
            warnings.count(_.getFormattedMessage.contains(reference)) mustEqual 2
          }
        finally {
          logger.detachAppender(appender)
          logger.setLevel(originalLevel)
          appender.stop()
        }
      }
    }
  }
}
