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

import models.ReportingState
import base.SpecBase
import controllers.actions.{DataRetrievalAction, FakeDataRetrievalAction, IdentifierAction}
import forms.MonthlyReportSubmissionFormProvider
import models.{MonthlyReturn, MonthlyReturnSaveResult}
import models.YesNoAnswer.{No, Yes}
import models.requests.{IdentifierRequest, OptionalDataRequest}
import navigation.{FakeNavigator, Navigator}
import org.mockito.ArgumentMatchers.{any, eq => eqTo}
import org.mockito.Mockito.{never, verify, when}
import org.scalatestplus.mockito.MockitoSugar
import play.api.inject.bind
import play.api.inject.guice.GuiceApplicationBuilder
import play.api.mvc.{AnyContent, BodyParser, Call, Request, Result}
import play.api.test.FakeRequest
import play.api.test.Helpers._
import services.{AuditService, StorageService}
import uk.gov.hmrc.http.{HeaderCarrier, UpstreamErrorResponse}
import views.html.MonthlyReportSubmissionView

import java.time.{Instant, LocalDate}
import java.util.UUID
import scala.concurrent.{ExecutionContext, Future}

class MonthlyReportSubmissionControllerSpec extends SpecBase with MockitoSugar {

  private val onwardRoute          = Call("GET", "/foo")
  private val existingSubmissionId = testSubmissionId

  private val formProvider = new MonthlyReportSubmissionFormProvider()
  private val form         = formProvider()

  private def applicationWith(
    monthlyReturn: Option[MonthlyReturn] = None,
    storageService: StorageService = mockStorageService(),
    auditService: AuditService = mockAuditService()
  ) =
    new GuiceApplicationBuilder()
      .overrides(
        bind[DataRetrievalAction].toInstance(new FakeDataRetrievalAction(monthlyReturn)),
        bind[IdentifierAction].toInstance(new TestIdentifierAction),
        bind[java.time.Clock].toInstance(testReportingWindowClock),
        bind[StorageService].toInstance(storageService),
        bind[AuditService].toInstance(auditService),
        bind[Navigator].toInstance(new FakeNavigator(onwardRoute))
      )
      .build()

  private class TestIdentifierAction extends IdentifierAction {

    override def parser: BodyParser[AnyContent] =
      stubControllerComponents().parsers.defaultBodyParser

    override protected def executionContext: ExecutionContext =
      scala.concurrent.ExecutionContext.Implicits.global

    override def invokeBlock[A](request: Request[A], block: IdentifierRequest[A] => Future[Result]): Future[Result] =
      block(
        IdentifierRequest(
          request,
          testZReference,
          testUserDetails,
          LocalDate.now(testReportingWindowClock),
          reportingState = ReportingState.Open
        )
      )
  }

  private def mockStorageService(
    saveResult: MonthlyReturnSaveResult = MonthlyReturnSaveResult(
      uploadReportMonthlyReturn(),
      created = false
    )
  ): StorageService = {
    val storageService = mock[StorageService]
    when(
      storageService.saveForThisPeriod(
        any[String],
        any[Option[MonthlyReturn]],
        any[Boolean],
        any[LocalDate]
      )(any[HeaderCarrier])
    )
      .thenReturn(Future.successful(saveResult))
    storageService
  }

  private def mockAuditService(): AuditService = {
    val auditService = mock[AuditService]
    when(
      auditService.auditFileUploadStarted(
        any[OptionalDataRequest[AnyContent]],
        any[MonthlyReturn]
      )(any[HeaderCarrier])
    )
      .thenReturn(Future.successful(()))
    auditService
  }

  private def nilReturnMonthlyReturn(submissionId: UUID = existingSubmissionId): MonthlyReturn =
    MonthlyReturn(submissionId = submissionId, nilReturn = true)

  private def uploadReportMonthlyReturn(submissionId: UUID = existingSubmissionId): MonthlyReturn =
    MonthlyReturn(submissionId = submissionId, nilReturn = false)

  "MonthlyReportSubmissionController" - {

    "must return OK and the empty view for a GET when there is no existing answer" in {
      val app = applicationWith()

      running(app) {
        val request = FakeRequest(GET, routes.MonthlyReportSubmissionController.onPageLoad().url)

        val result = route(app, request).value

        val view = app.injector.instanceOf[MonthlyReportSubmissionView]

        status(result) mustEqual OK
        contentAsString(result) mustEqual
          view(form, LocalDate.now(testReportingWindowClock))(request, messages(app)).toString
      }
    }

    "must prepopulate No for a GET when backend storage has a nil report" in {
      val app = applicationWith(monthlyReturn = Some(nilReturnMonthlyReturn()))

      running(app) {
        val request = FakeRequest(GET, routes.MonthlyReportSubmissionController.onPageLoad().url)

        val result = route(app, request).value

        val view = app.injector.instanceOf[MonthlyReportSubmissionView]

        status(result) mustEqual OK
        contentAsString(result) mustEqual
          view(form.fill(No), LocalDate.now(testReportingWindowClock))(request, messages(app)).toString
      }
    }

    "must prepopulate Yes for a GET when backend storage has an upload report" in {
      val app = applicationWith(monthlyReturn = Some(uploadReportMonthlyReturn()))

      running(app) {
        val request = FakeRequest(GET, routes.MonthlyReportSubmissionController.onPageLoad().url)

        val result = route(app, request).value

        val view = app.injector.instanceOf[MonthlyReportSubmissionView]

        status(result) mustEqual OK
        contentAsString(result) mustEqual
          view(form.fill(Yes), LocalDate.now(testReportingWindowClock))(request, messages(app)).toString
      }
    }

    "must return BadRequest and errors when no option is selected" in {
      val storageService = mockStorageService()
      val app            = applicationWith(storageService = storageService)

      running(app) {
        val request = FakeRequest(POST, routes.MonthlyReportSubmissionController.onSubmit().url)

        val boundForm = form.bind(Map.empty[String, String])
        val view      = app.injector.instanceOf[MonthlyReportSubmissionView]

        val result = route(app, request).value

        status(result) mustEqual BAD_REQUEST
        contentAsString(result) mustEqual
          view(boundForm, LocalDate.now(testReportingWindowClock))(request, messages(app)).toString
        verify(storageService, never()).saveForThisPeriod(
          any[String],
          any[Option[MonthlyReturn]],
          any[Boolean],
          any[LocalDate]
        )(
          any[HeaderCarrier]
        )
      }
    }

    "must save a new nil return and redirect to the next page" in {
      val storageService = mockStorageService()
      val auditService   = mockAuditService()
      val app            = applicationWith(storageService = storageService, auditService = auditService)

      running(app) {
        val request =
          FakeRequest(POST, routes.MonthlyReportSubmissionController.onSubmit().url)
            .withFormUrlEncodedBody("value" -> No.toString)

        val result = route(app, request).value

        status(result) mustEqual SEE_OTHER

        verify(storageService).saveForThisPeriod(
          eqTo(testZReference),
          eqTo(None),
          eqTo(true),
          eqTo(LocalDate.now(testReportingWindowClock))
        )(any[HeaderCarrier])
        verify(auditService, never()).auditFileUploadStarted(
          any[OptionalDataRequest[AnyContent]],
          any[MonthlyReturn]
        )(any[HeaderCarrier])
        redirectLocation(result).value mustEqual onwardRoute.url
      }
    }

    "must save an updated answer against the existing monthly return and redirect to the next page" in {
      val storageService = mockStorageService()
      val auditService   = mockAuditService()
      val existing       = nilReturnMonthlyReturn()
      val app            = applicationWith(
        monthlyReturn = Some(existing),
        storageService = storageService,
        auditService = auditService
      )

      running(app) {
        val request =
          FakeRequest(POST, routes.MonthlyReportSubmissionController.onSubmit().url)
            .withFormUrlEncodedBody("value" -> Yes.toString)

        val result = route(app, request).value

        status(result) mustEqual SEE_OTHER

        verify(storageService).saveForThisPeriod(
          eqTo(testZReference),
          eqTo(Some(existing)),
          eqTo(false),
          eqTo(LocalDate.now(testReportingWindowClock))
        )(any[HeaderCarrier])
        verify(auditService, never()).auditFileUploadStarted(
          any[OptionalDataRequest[AnyContent]],
          any[MonthlyReturn]
        )(any[HeaderCarrier])
        redirectLocation(result).value mustEqual onwardRoute.url
      }
    }

    "must audit FileUploadStarted when the save creates a monthly return" in {
      val savedMonthlyReturn = uploadReportMonthlyReturn()
      val storageService     = mockStorageService(MonthlyReturnSaveResult(savedMonthlyReturn, created = true))
      val auditService       = mockAuditService()
      val app                = applicationWith(storageService = storageService, auditService = auditService)

      running(app) {
        val request =
          FakeRequest(POST, routes.MonthlyReportSubmissionController.onSubmit().url)
            .withFormUrlEncodedBody("value" -> Yes.toString)

        val result = route(app, request).value

        status(result) mustEqual SEE_OTHER
        verify(auditService).auditFileUploadStarted(
          any[OptionalDataRequest[AnyContent]],
          eqTo(savedMonthlyReturn)
        )(any[HeaderCarrier])
      }
    }

    "must audit FileUploadStarted when the save creates a nil monthly return" in {
      val savedMonthlyReturn = nilReturnMonthlyReturn()
      val storageService     = mockStorageService(MonthlyReturnSaveResult(savedMonthlyReturn, created = true))
      val auditService       = mockAuditService()
      val app                = applicationWith(storageService = storageService, auditService = auditService)

      running(app) {
        val request =
          FakeRequest(POST, routes.MonthlyReportSubmissionController.onSubmit().url)
            .withFormUrlEncodedBody("value" -> No.toString)

        val result = route(app, request).value

        status(result) mustEqual SEE_OTHER
        verify(auditService).auditFileUploadStarted(
          any[OptionalDataRequest[AnyContent]],
          eqTo(savedMonthlyReturn)
        )(any[HeaderCarrier])
      }
    }

    "must redirect normally when the FileUploadStarted audit fails" in {
      val savedMonthlyReturn = uploadReportMonthlyReturn()
      val storageService     = mockStorageService(MonthlyReturnSaveResult(savedMonthlyReturn, created = true))
      val auditService       = mock[AuditService]
      when(
        auditService.auditFileUploadStarted(
          any[OptionalDataRequest[AnyContent]],
          any[MonthlyReturn]
        )(any[HeaderCarrier])
      )
        .thenReturn(Future.failed(new RuntimeException("audit failed")))
      val app                = applicationWith(storageService = storageService, auditService = auditService)

      running(app) {
        val request =
          FakeRequest(POST, routes.MonthlyReportSubmissionController.onSubmit().url)
            .withFormUrlEncodedBody("value" -> Yes.toString)

        val result = route(app, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual onwardRoute.url
      }
    }

    "must return InternalServerError when the backend save fails" in {
      val storageService = mock[StorageService]
      when(
        storageService.saveForThisPeriod(
          any[String],
          any[Option[MonthlyReturn]],
          any[Boolean],
          any[LocalDate]
        )(any[HeaderCarrier])
      )
        .thenReturn(Future.failed(new RuntimeException("boom")))

      val app = applicationWith(storageService = storageService)

      running(app) {
        val request =
          FakeRequest(POST, routes.MonthlyReportSubmissionController.onSubmit().url)
            .withFormUrlEncodedBody("value" -> No.toString)

        val result = route(app, request).value

        status(result) mustEqual INTERNAL_SERVER_ERROR
      }
    }

    "must redirect to Manage ISAs when the backend says the reporting window is closed" in {
      val storageService = mock[StorageService]
      when(
        storageService.saveForThisPeriod(
          any[String],
          any[Option[MonthlyReturn]],
          any[Boolean],
          any[LocalDate]
        )(any[HeaderCarrier])
      ).thenReturn(Future.failed(UpstreamErrorResponse("closed", UNPROCESSABLE_ENTITY, UNPROCESSABLE_ENTITY)))
      val app            = applicationWith(storageService = storageService)

      running(app) {
        val request = FakeRequest(POST, routes.MonthlyReportSubmissionController.onSubmit().url)
          .withFormUrlEncodedBody("value" -> No.toString)
        val result  = route(app, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual manageIsasUrl(app)
      }
    }

    "must redirect an already-declared journey to Manage ISAs on GET and POST" in {
      val declaredReturn = nilReturnMonthlyReturn().copy(declaredOn = Some(Instant.parse("2026-03-15T12:03:00Z")))
      val app            = applicationWith(monthlyReturn = Some(declaredReturn))

      running(app) {
        Seq(GET, POST).foreach { method =>
          val result = route(
            app,
            FakeRequest(method, routes.MonthlyReportSubmissionController.onPageLoad().url)
              .withFormUrlEncodedBody("value" -> No.toString)
          ).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual manageIsasUrl(app)
        }
      }
    }
  }
}
