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

package models

import generators.ModelGenerators
import org.scalacheck.{Gen, Shrink}
import org.scalatestplus.scalacheck.ScalaCheckPropertyChecks
import org.scalatest.OptionValues
import org.scalatest.freespec.AnyFreeSpec
import org.scalatest.matchers.must.Matchers
import play.api.libs.json.*

class RichJsValueSpec
    extends AnyFreeSpec
    with Matchers
    with ScalaCheckPropertyChecks
    with OptionValues
    with ModelGenerators {

  private val reportKey      = "report"
  private val fileKey        = "file"
  private val periodKey      = "period"
  private val reportPeriod   = "February"
  private val newFileName    = "new.csv"
  private val returnFileName = "return.csv"

  private val foo = "foo"
  private val bar = "bar"
  private val baz = "baz"

  private val firstArrayKey   = "key"
  private val secondArrayKey  = "key2"
  private val firstElement    = Json.toJson(1)
  private val secondElement   = Json.toJson(2)
  private val twoElementArray = Json.arr(firstElement, secondElement)

  private val emptyPathTestName          = "must return an error if the path is empty"
  private val emptyPathError             = JsError("path cannot be empty")
  private val nestedRecursiveSearchError = JsError("recursive search is not supported")
  private val missingValueError          = JsError("cannot find value at path")

  implicit def dontShrink[A]: Shrink[A] = Shrink.shrinkAny

  val min                           = 2
  val max                           = 10
  val nonEmptyAlphaStr: Gen[String] = Gen.alphaStr.suchThat(_.nonEmpty)

  def buildJsObj[B](keys: Seq[String], values: Seq[B])(implicit writes: Writes[B]): JsObject =
    keys.zip(values).foldLeft(JsObject.empty) { case (acc, (key, value)) =>
      acc + (key -> Json.toJson[B](value))
    }

  "RichJsObject" - {
    "must set or remove a nested field without changing its siblings" in {
      val value = Json.obj(reportKey -> Json.obj(fileKey -> "old.csv", periodKey -> reportPeriod))
      val path  = JsPath \ reportKey \ fileKey

      value.setObject(path, JsString(newFileName)) mustEqual JsSuccess(
        Json.obj(reportKey -> Json.obj(fileKey -> newFileName, periodKey -> reportPeriod))
      )
      value.removeObject(path) mustEqual JsSuccess(Json.obj(reportKey -> Json.obj(periodKey -> reportPeriod)))
    }
  }

  "set" - {

    emptyPathTestName in {

      val value = Json.obj()

      value.set(JsPath, Json.obj()) mustEqual emptyPathError
    }

    "must reject recursive search as a write path" in {
      Json.obj().set(JsPath \\ fileKey, JsString(returnFileName)) mustEqual JsError("recursive search not supported")
      Json.obj().set(JsPath \ reportKey \\ fileKey, JsString(returnFileName)) mustEqual nestedRecursiveSearchError
    }

    "must set a value on a JsObject" in {

      val gen = for {
        originalKey   <- nonEmptyAlphaStr
        originalValue <- nonEmptyAlphaStr
        pathKey       <- nonEmptyAlphaStr suchThat (_ != originalKey)
        newValue      <- nonEmptyAlphaStr
      } yield (originalKey, originalValue, pathKey, newValue)

      forAll(gen) { case (originalKey, originalValue, pathKey, newValue) =>
        val value = Json.obj(originalKey -> originalValue)

        val path = JsPath \ pathKey

        value.set(path, JsString(newValue)) mustEqual JsSuccess(
          Json.obj(originalKey -> originalValue, pathKey -> newValue)
        )
      }
    }

    "must set a nested value on a JsObject" in {

      val value = Json.obj(
        foo -> Json.obj()
      )

      val path = JsPath \ foo \ bar

      value.set(path, JsString(baz)).asOpt.value mustEqual Json.obj(
        foo -> Json.obj(
          bar -> baz
        )
      )
    }

    "must add a value to an empty JsArray" in {

      forAll(nonEmptyAlphaStr) { newValue =>
        val value = Json.arr()

        val path = JsPath \ 0

        value.set(path, JsString(newValue)) mustEqual JsSuccess(Json.arr(newValue))
      }
    }

    "must add a value to the end of a JsArray" in {

      forAll(nonEmptyAlphaStr, nonEmptyAlphaStr) { (oldValue, newValue) =>
        val value = Json.arr(oldValue)

        val path = JsPath \ 1

        value.set(path, JsString(newValue)) mustEqual JsSuccess(Json.arr(oldValue, newValue))
      }
    }

    "must change a value in an existing JsArray" in {

      forAll(nonEmptyAlphaStr, nonEmptyAlphaStr, nonEmptyAlphaStr) { (firstValue, secondValue, newValue) =>
        val value = Json.arr(firstValue, secondValue)

        val path = JsPath \ 0

        value.set(path, JsString(newValue)) mustEqual JsSuccess(Json.arr(newValue, secondValue))
      }
    }

    "must set a nested value on a JsArray" in {

      val value = Json.arr(Json.arr(foo))

      val path = JsPath \ 0 \ 0

      value.set(path, JsString(bar)).asOpt.value mustEqual Json.arr(Json.arr(bar))
    }

    "must change the value of an existing key" in {

      val gen = for {
        originalKey   <- nonEmptyAlphaStr
        originalValue <- nonEmptyAlphaStr
        newValue      <- nonEmptyAlphaStr
      } yield (originalKey, originalValue, newValue)

      forAll(gen) { case (pathKey, originalValue, newValue) =>
        val value = Json.obj(pathKey -> originalValue)

        val path = JsPath \ pathKey

        value.set(path, JsString(newValue)) mustEqual JsSuccess(Json.obj(pathKey -> newValue))
      }
    }

    "must return an error when trying to set a key on a non-JsObject" in {

      val value = Json.arr()

      val path = JsPath \ foo

      value.set(path, JsString(bar)) mustEqual JsError(s"cannot set a key on $value")
    }

    "must return an error when trying to set an index on a non-JsArray" in {

      val value = Json.obj()

      val path = JsPath \ 0

      value.set(path, JsString(bar)) mustEqual JsError(s"cannot set an index on $value")
    }

    "must return an error when trying to set an index other than zero on an empty array" in {

      val value = Json.arr()

      val path = JsPath \ 1

      value.set(path, JsString(bar)) mustEqual JsError("array index out of bounds: 1, []")
    }

    "must return an error when trying to set an index out of bounds" in {

      val value = Json.arr(bar, baz)

      val path = JsPath \ 3

      value.set(path, JsString("fork")) mustEqual JsError(s"""array index out of bounds: 3, ["$bar","$baz"]""")
    }

    "must set into an array which does not exist" in {

      val value = Json.obj()

      val path = JsPath \ foo \ 0

      value.set(path, JsString(bar)) mustEqual JsSuccess(
        Json.obj(
          foo -> Json.arr(bar)
        )
      )
    }

    "must set into an object which does not exist" in {

      val value = Json.obj()

      val path = JsPath \ foo \ bar

      value.set(path, JsString(baz)) mustEqual JsSuccess(
        Json.obj(
          foo -> Json.obj(
            bar -> baz
          )
        )
      )
    }

    "must set nested objects and arrays" in {

      val value = Json.obj()

      val path = JsPath \ foo \ 0 \ bar \ 0

      value.set(path, JsString(baz)) mustEqual JsSuccess(
        Json.obj(
          foo -> Json.arr(
            Json.obj(
              bar -> Json.arr(
                baz
              )
            )
          )
        )
      )
    }
  }

  "remove" - {
    emptyPathTestName in {

      val value = Json.obj()

      value.remove(JsPath) mustEqual emptyPathError
    }

    "must reject a key on an array" in {
      Json.arr(returnFileName).remove(JsPath \ fileKey) mustEqual
        JsError(s"""cannot remove a key on ["$returnFileName"]""")
    }

    "must reject an index outside the array" in {
      Json.arr(returnFileName).remove(JsPath \ 1) mustEqual
        JsError(s"""array index out of bounds: 1, ["$returnFileName"]""")
    }

    "must report missing nested values without creating a parent object or array" in {
      val value = Json.obj()

      value.remove(JsPath \ reportKey \ fileKey) mustEqual missingValueError
      value.remove(JsPath \ "files" \ 0) mustEqual JsError("array index out of bounds: 0, []")
    }

    "must reject recursive search under a missing parent" in {
      Json.obj().remove(JsPath \ reportKey \\ fileKey) mustEqual nestedRecursiveSearchError
    }

    "must return an error if the path does not contain a value" in {

      val gen = for {
        originalKey   <- nonEmptyAlphaStr
        originalValue <- nonEmptyAlphaStr
        pathKey       <- nonEmptyAlphaStr suchThat (_ != originalKey)
      } yield (originalKey, originalValue, pathKey)

      forAll(gen) { case (originalKey, originalValue, pathKey) =>
        val value = Json.obj(originalKey -> originalValue)

        val path = JsPath \ pathKey

        value.remove(path) mustEqual missingValueError

      }

    }

    "must remove a value given a keyPathNode and return the new object" in {

      val gen = for {
        keys          <- Gen.listOf(nonEmptyAlphaStr)
        values        <- Gen.listOf(nonEmptyAlphaStr)
        keyToRemove   <- nonEmptyAlphaStr
        valueToRemove <- nonEmptyAlphaStr
      } yield (keys, values, keyToRemove, valueToRemove)

      forAll(gen) { case (keys, values, keyToRemove, valueToRemove) =>
        val initialObj: JsObject = keys.zip(values).foldLeft(JsObject.empty) { case (acc, (key, value)) =>
          acc + (key -> JsString(value))
        }

        val testObject: JsObject = initialObj + (keyToRemove -> Json.toJson(valueToRemove))

        val pathToRemove = JsPath \ keyToRemove

        testObject mustNot equal(initialObj)
        testObject.remove(pathToRemove) mustEqual JsSuccess(initialObj)
      }
    }

    "must remove a value given an index node and return the new object for one array" in {

      val gen = for {
        key    <- nonEmptyAlphaStr
        values <- Gen.nonEmptyListOf(nonEmptyAlphaStr)
        index  <- Gen.choose(0, values.size - 1)
      } yield (key, values, index)

      forAll(gen) { case (key: String, values: List[String], indexToRemove: Int) =>
        val valuesInArrays: Seq[JsValue] = values.map(Json.toJson[String])
        val initialObj: JsObject         = buildJsObj(Seq(key), Seq(valuesInArrays))

        val pathToRemove = JsPath \ key \ indexToRemove

        val removed: JsResult[JsValue] = initialObj.remove(pathToRemove)

        val expectedOutcome =
          buildJsObj(
            Seq(key),
            Seq(valuesInArrays.slice(0, indexToRemove) ++ valuesInArrays.slice(indexToRemove + 1, values.length))
          )

        removed mustBe JsSuccess(expectedOutcome)
      }
    }

    "remove a value from one of many arrays" in {

      val input = Json.obj(
        firstArrayKey  -> twoElementArray,
        secondArrayKey -> twoElementArray
      )

      val path = JsPath \ firstArrayKey \ 0

      input.remove(path) mustBe JsSuccess(
        Json.obj(firstArrayKey -> Json.arr(secondElement), secondArrayKey -> twoElementArray)
      )
    }
  }

  "remove a value when there are nested arrays" in {

    val input = Json.obj(
      firstArrayKey  -> Json.arr(twoElementArray, secondElement),
      secondArrayKey -> twoElementArray
    )

    val path = JsPath \ firstArrayKey \ 0 \ 0

    input.remove(path) mustBe JsSuccess(
      Json.obj(
        firstArrayKey  -> Json.arr(Json.arr(secondElement), secondElement),
        secondArrayKey -> twoElementArray
      )
    )
  }

  "remove the value if the last value is deleted from an array" in {
    val input = Json.obj(
      firstArrayKey  -> Json.arr(firstElement),
      secondArrayKey -> twoElementArray
    )

    val path = JsPath \ firstArrayKey \ 0

    input.remove(path) mustBe JsSuccess(
      Json.obj(
        firstArrayKey  -> Json.arr(),
        secondArrayKey -> twoElementArray
      )
    )
  }
}
