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

package base

import com.github.tomakehurst.wiremock.WireMockServer
import com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig
import org.scalatest.concurrent.{IntegrationPatience, ScalaFutures}
import org.scalatest.freespec.AnyFreeSpec
import org.scalatest.matchers.must.Matchers
import org.scalatest.{TestData as _, *}
import org.scalatestplus.mockito.MockitoSugar
import org.scalatestplus.play.guice.GuiceOneAppPerSuite
import play.api.Application
import play.api.inject.guice.GuiceApplicationBuilder
import utils.InjectorSupport

trait ISpecBase
    extends AnyFreeSpec
    with Matchers
    with TryValues
    with OptionValues
    with ScalaFutures
    with IntegrationPatience
    with MockitoSugar
    with TestData
    with GuiceOneAppPerSuite
    with InjectorSupport
    with BeforeAndAfterAll
    with BeforeAndAfterEach {

  protected val wireMockServer: WireMockServer = new WireMockServer(wireMockConfig().dynamicPort())

  override lazy val app: Application = applicationBuilder.build()

  protected def applicationBuilder: GuiceApplicationBuilder = {
    val port = wireMockServer.port()

    new GuiceApplicationBuilder().configure(
      "microservice.services.auth.protocol"                    -> "http",
      "microservice.services.auth.host"                        -> "localhost",
      "microservice.services.auth.port"                        -> port,
      "microservice.services.disa-account.protocol"            -> "http",
      "microservice.services.disa-account.host"                -> "localhost",
      "microservice.services.disa-account.port"                -> port,
      "microservice.services.disa-returns-backend.protocol"    -> "http",
      "microservice.services.disa-returns-backend.host"        -> "localhost",
      "microservice.services.disa-returns-backend.port"        -> port,
      "microservice.services.disa-returns-submission.protocol" -> "http",
      "microservice.services.disa-returns-submission.host"     -> "localhost",
      "microservice.services.disa-returns-submission.port"     -> port,
      "microservice.services.upscan-initiate.protocol"         -> "http",
      "microservice.services.upscan-initiate.host"             -> "localhost",
      "microservice.services.upscan-initiate.port"             -> port
    )
  }

  override protected def beforeAll(): Unit = {
    super.beforeAll()
    wireMockServer.start()
  }

  override protected def afterAll(): Unit = {
    wireMockServer.stop()
    super.afterAll()
  }

  override protected def beforeEach(): Unit = {
    wireMockServer.resetAll()
    super.beforeEach()
  }
}
