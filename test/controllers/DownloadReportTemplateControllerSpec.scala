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

package controllers

import base.SpecBase
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import views.html.DownloadReportTemplateView

class DownloadReportTemplateControllerSpec extends SpecBase {

  "DownloadReportTemplateController" - {

    "must return OK and the correct view for a GET" in {

      val application = applicationBuilder().build()

      running(application) {
        val request = FakeRequest(GET, routes.DownloadReportTemplateController.onPageLoad().url)

        val result = route(application, request).value

        val view = application.injector.instanceOf[DownloadReportTemplateView]

        status(result) mustEqual OK

        contentAsString(result) mustEqual view()(request, messages(application)).toString
        contentAsString(result) must include(routes.DownloadReportTemplateController.download().url)
        contentAsString(result) must include(manageIsasUrl(application))
      }
    }

    "must download the configured Excel resource with attachment headers" in {
      val application = applicationBuilder().build()

      running(application) {
        val request = FakeRequest(GET, routes.DownloadReportTemplateController.download().url)
        val result  = route(application, request).value

        status(result) mustEqual OK
        contentType(result).value mustEqual "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        header(CONTENT_DISPOSITION, result).value mustEqual
          "attachment; filename=\"test-monthly-report-template.xlsx\""
        contentAsBytes(result).take(2).utf8String mustEqual "PK"
      }
    }

    Seq(
      ("the configured resource is missing", "monthlyReportTemplate.resourcePath", "missing-template.xlsx"),
      ("the configured filename is not an Excel filename", "monthlyReportTemplate.filename", "template.csv")
    ).foreach { case (reason, setting, value) =>
      s"must return ServiceUnavailable when $reason" in {
        val application = applicationBuilder().configure(setting -> value).build()

        running(application) {
          val request = FakeRequest(GET, routes.DownloadReportTemplateController.download().url)
          val result  = route(application, request).value

          status(result) mustEqual SERVICE_UNAVAILABLE
          header(CONTENT_DISPOSITION, result) mustBe None
        }
      }
    }
  }
}
