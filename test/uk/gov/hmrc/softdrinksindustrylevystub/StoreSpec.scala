/*
 * Copyright 2024 HM Revenue & Customs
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

package uk.gov.hmrc.softdrinksindustrylevystub

import java.time.LocalDate
import org.scalacheck._
import uk.gov.hmrc.softdrinksindustrylevystub.services._
import uk.gov.hmrc.softdrinksindustrylevystub.services.SdilNumberTransformer._
import uk.gov.hmrc.softdrinksindustrylevystub.models.internal._
import org.scalatest.matchers.should.Matchers._
import org.scalatestplus.scalacheck.ScalaCheckPropertyChecks._
import org.scalatest.flatspec.AnyFlatSpec

class StoreSpec extends AnyFlatSpec {
  implicit def noShrink[T]: Shrink[T] = Shrink.shrinkAny

  "The Store" should "return records against a UTR or SDIL ref" in {
    forAll(SdilNumberTransformer.sdilRefEnum.arbitrary.arbitrary) { sdil =>
      SdilNumberTransformer.sdilToUtr(sdil).map { utr =>
        whenever("12345".toList.contains(utr.last)) {
          Store.fromUtr(utr) shouldBe defined
          Store.fromUtr(utr) shouldBe Store.fromSdilRef(sdil)
        }
      }
    }
  }

  it should "allow overriding of records" in {
    implicit val g = Arbitrary(SubscriptionGenerator.genSubscription)
    forAll { (subscription: Subscription) =>
      Store.add(subscription)
      Store.fromUtr(subscription.utr) shouldBe Some(subscription)
      Store.fromSdilRef(subscription.sdilRef) shouldBe Some(subscription)
    }
  }

  it should "provide a stable small producer fixture for performance tests" in {
    val subscription = Store.fromSdilRef("XASDIL000000431").get

    subscription.activity.isSmallProducer shouldBe true
    subscription.liabilityDate shouldBe LocalDate.of(2018, 1, 1)
  }

  it should "provide a stable small producer contract packer fixture for returns acceptance tests" in {
    val subscription = Store.fromUtr("0000001721").get

    subscription.sdilRef shouldBe "XLSDIL000001721"
    subscription.activity.isSmallProducer shouldBe true
    subscription.activity.isLarge shouldBe false
    subscription.activity.isImporter shouldBe false
    subscription.activity.isContractPacker shouldBe true
    subscription.activity.isVoluntaryRegistration shouldBe false
  }

  it should "provide a stable small producer fixture for acceptance tests" in {
    val subscription = Store.fromSdilRef("XLSDIL000000101").get

    subscription.activity.isSmallProducer shouldBe true
    subscription.liabilityDate shouldBe LocalDate.of(2018, 1, 1)
  }

  it should "keep six completed return periods available across year and quarter boundaries" in {
    SubscriptionGenerator.firstPendingPeriodStart(LocalDate.of(2026, 12, 31), 6) shouldBe LocalDate.of(2025, 4, 1)
    SubscriptionGenerator.firstPendingPeriodStart(LocalDate.of(2027, 1, 1), 6) shouldBe LocalDate.of(2025, 7, 1)
    SubscriptionGenerator.firstPendingPeriodStart(LocalDate.of(2027, 4, 1), 6) shouldBe LocalDate.of(2025, 10, 1)
  }

  it should "keep the deregistered fixture in the most recently completed return period" in {
    SubscriptionGenerator.firstPendingPeriodStart(LocalDate.of(2026, 12, 31), 1) shouldBe LocalDate.of(2026, 7, 1)
    SubscriptionGenerator.firstPendingPeriodStart(LocalDate.of(2027, 1, 1), 1) shouldBe LocalDate.of(2026, 10, 1)
  }

  it should "apply the rolling liability date to generated return fixtures" in {
    Store.clear()
    val today = LocalDate.now()
    Store.fromUtr("0000000331").get.liabilityDate shouldBe SubscriptionGenerator.firstPendingPeriodStart(today, 6)
  }

  it should "apply one completed period to deregistered return fixtures" in {
    Store.clear()
    val today = LocalDate.now()
    val subscription = Store.fromUtr("0000000316").get

    subscription.liabilityDate shouldBe SubscriptionGenerator.firstPendingPeriodStart(today, 1)
    subscription.deregDate shouldBe Some(today.minusMonths(3))
  }

}
