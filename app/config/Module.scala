/*
 * Copyright 2025 HM Revenue & Customs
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

package config

import controllers.actions._
import play.api.{Configuration, Environment}
import play.api.inject.{Binding, Module => AppModule, bind => binding}
import services.{ReportingContextSource, SystemReportingContextSource}
import testOnly.TestOnlyBackendReportingContextSource

import java.time.Clock

class Module extends AppModule {

  override def bindings(environment: Environment, configuration: Configuration): Seq[Binding[_]] = {
    val reportingContextBinding =
      if (configuration.getOptional[String]("application.router").contains("testOnlyDoNotUseInAppConf.Routes")) {
        binding[ReportingContextSource].to[TestOnlyBackendReportingContextSource]
      } else {
        binding[ReportingContextSource].to[SystemReportingContextSource]
      }

    val internalAuthTokenInitialiserBinding =
      if (configuration.getOptional[Boolean]("create-internal-auth-token-on-start").getOrElse(false)) {
        binding[InternalAuthTokenInitialiser].to[InternalAuthTokenInitialiserImpl]
      } else {
        binding[InternalAuthTokenInitialiser].to[NoOpInternalAuthTokenInitialiser]
      }

    Seq(
      binding[DataRetrievalAction].to[DataRetrievalActionImpl].eagerly(),
      binding[IdentifierAction].to[AuthenticatedIdentifierAction].eagerly(),
      binding[Clock].to(Clock.systemUTC()),
      reportingContextBinding,
      internalAuthTokenInitialiserBinding,
      binding[AppInitialiser].toSelf.eagerly()
    )
  }
}
