package com.masarif.tracker

import com.masarif.tracker.domain.model.MerchantRule
import com.masarif.tracker.domain.model.SpendingCategory
import com.masarif.tracker.domain.model.TransactionType
import com.masarif.tracker.domain.parser.AnalyticsEngine
import com.masarif.tracker.domain.parser.BankSmsParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BankSmsParserTest {

    @Test
    fun parsesAlRajhiEnglishPosPurchase() {
        val sms = """
            AlRajhiBank
            PoS Purchase
            By:1234;mada(Apple Pay)
            Amount:SAR 45.50
            At:STARBUCKS COFFEE
            On:2026-12-18 09:15
        """.trimIndent()

        val tx = BankSmsParser.parseSingleSms(sms, sender = "AlRajhiBank", requireFinancialContext = true)
        assertNotNull(tx)
        assertEquals("Al Rajhi Bank", tx!!.bank)
        assertEquals(TransactionType.EXPENSE, tx.type)
        assertEquals(45.50, tx.amountSar, 0.001)
        assertEquals("1234", tx.cardLast4)
        assertEquals("STARBUCKS COFFEE", tx.merchant)
        assertEquals(SpendingCategory.FOOD, tx.category)
    }

    @Test
    fun parsesAlRajhiArabicPurchaseAndSalary() {
        val arabicPurchase = """
            مصرف الراجحي
            شراء نقاط بيع
            بطاقة: 1234 مدى (Apple Pay)
            مبلغ: 68.50 SAR
            لدى: البيك ALBAIK
            في: 2026-12-19 20:10
        """.trimIndent()

        val tx1 = BankSmsParser.parseSingleSms(arabicPurchase, requireFinancialContext = true)
        assertNotNull(tx1)
        assertEquals("Al Rajhi Bank", tx1!!.bank)
        assertEquals(68.50, tx1.amountSar, 0.001)
        assertEquals(SpendingCategory.FOOD, tx1.category)

        val arabicSalary = """
            مصرف الراجحي
            إيداع راتب
            مبلغ: 15,800.00 ريال
            من: شركة الحلول الرقمية
            في: 2026-12-01 01:10
        """.trimIndent()

        val tx2 = BankSmsParser.parseSingleSms(arabicSalary, requireFinancialContext = true)
        assertNotNull(tx2)
        assertEquals(TransactionType.INCOME, tx2!!.type)
        assertEquals(15800.0, tx2.amountSar, 0.001)
        assertEquals(SpendingCategory.INCOME, tx2.category)
    }

    @Test
    fun parsesSnbWithBalanceAndEasternArabicDigits() {
        val snbEn = "SNB: Purchase of SAR 185.00 at DANUBE CO using Mada Card ending 8821 on 17/12/2026 19:25. Balance: SAR 8,420.50"
        val txEn = BankSmsParser.parseSingleSms(snbEn, sender = "SNB", requireFinancialContext = true)
        assertNotNull(txEn)
        assertEquals("SNB (AlAhli)", txEn!!.bank)
        assertEquals(185.0, txEn.amountSar, 0.001)
        assertEquals(8420.50, txEn.balanceSar!!, 0.001)
        assertEquals("8821", txEn.cardLast4)
        assertEquals(SpendingCategory.GROCERIES, txEn.category)

        val snbAr = "الأهلي: عملية شراء بمبلغ ٥٤.٠٠ ريال لدى بنده PANDA ببطاقة مدى تنتهي بـ ٨٨٢١ في ٢٠٢٦/١٢/١٦ ١٧:١٢"
        val txAr = BankSmsParser.parseSingleSms(snbAr, requireFinancialContext = true)
        assertNotNull(txAr)
        assertEquals(54.0, txAr!!.amountSar, 0.001)
        assertEquals("8821", txAr.cardLast4)
        assertEquals(SpendingCategory.GROCERIES, txAr.category)
    }

    @Test
    fun parsesForeignCurrencyWithSarEquivalentAndStandaloneUsd() {
        val dual = "AlRajhi: Online Purchase. Visa card *6612 charged USD 20.00 (SAR 75.00) at OPENAI *CHATGPT on 2026-12-02"
        val txDual = BankSmsParser.parseSingleSms(dual, requireFinancialContext = true)
        assertNotNull(txDual)
        assertEquals(75.0, txDual!!.amountSar, 0.001)
        assertEquals(20.0, txDual.originalAmount, 0.001)
        assertEquals("USD", txDual.currency)
        assertEquals(SpendingCategory.SUBSCRIPTIONS, txDual.category)

        val usdOnly = "SNB: Online Purchase USD 10.00 at CLAUDE.AI on 2026-12-05 Card *1111"
        val txUsd = BankSmsParser.parseSingleSms(usdOnly, requireFinancialContext = true)
        assertNotNull(txUsd)
        assertEquals(37.5, txUsd!!.amountSar, 0.001)
        assertEquals("USD", txUsd.currency)
    }

    @Test
    fun ignoresOtpAndPersonalMessages() {
        val otpEn = "AlRajhiBank: Your OTP verification code is 482910. Do not share it."
        val otpAr = "الأهلي: رمز التحقق الخاص بك هو 992104 لا تشارك الرمز مع أحد"
        val personal = "Hey bro, let's meet at 8pm near Riyadh Park!"

        assertNull(BankSmsParser.parseSingleSms(otpEn, sender = "AlRajhiBank", requireFinancialContext = true))
        assertNull(BankSmsParser.parseSingleSms(otpAr, sender = "SNB", requireFinancialContext = true))
        assertNull(BankSmsParser.parseSingleSms(personal, sender = "+966501234567", requireFinancialContext = true))
    }

    @Test
    fun appliesCustomMerchantRulesWithPriority() {
        val rules = listOf(MerchantRule(id = 1, pattern = "acme club", category = SpendingCategory.HEALTH))
        val sms = "SNB: Purchase of SAR 320.00 at ACME CLUB RIYADH on 12/12/2026"
        val tx = BankSmsParser.parseSingleSms(sms, customRules = rules)
        assertNotNull(tx)
        assertEquals(SpendingCategory.HEALTH, tx!!.category)
    }

    @Test
    fun detectsTrueRecurringSubscriptionsWithoutGroceryFalsePositives() {
        val messages = listOf(
            "AlRajhi: Online Purchase Amount: SAR 49.00 At: NETFLIX.COM On: 2026-10-01",
            "AlRajhi: Online Purchase Amount: SAR 49.00 At: NETFLIX.COM On: 2026-11-01",
            "AlRajhi: Online Purchase Amount: SAR 49.00 At: NETFLIX.COM On: 2026-12-01",
            "SNB: SADAD Bill Payment of SAR 287.50 to STC Postpaid on 04/10/2026",
            "SNB: SADAD Bill Payment of SAR 287.50 to STC Postpaid on 04/11/2026",
            "SNB: Purchase of SAR 310.00 at TAMIMI MARKETS on 10/11/2026",
            "SNB: Purchase of SAR 340.00 at TAMIMI MARKETS on 10/12/2026"
        )
        val txs = messages.mapNotNull { BankSmsParser.parseSingleSms(it) }
        val recurring = AnalyticsEngine.detectRecurringCharges(txs)

        assertEquals(2, recurring.size)
        assertTrue(recurring.any { it.merchant.contains("NETFLIX", ignoreCase = true) })
        assertTrue(recurring.any { it.merchant.contains("STC Postpaid", ignoreCase = true) })
        assertTrue(recurring.none { it.merchant.contains("TAMIMI", ignoreCase = true) })
    }

    @Test
    fun computesBudgetAlertsAt80And100Percent() {
        val txs = listOf(
            BankSmsParser.parseSingleSms("AlRajhi: Purchase SAR 450.00 at ALBAIK on 2026-12-10")!!,
            BankSmsParser.parseSingleSms("AlRajhi: Purchase SAR 250.00 at HUNGERSTATION on 2026-12-15")!!
        )
        val alerts = AnalyticsEngine.computeBudgetAlerts(
            periodTransactions = txs,
            budgets = mapOf("food" to 650.0, "overall" to 800.0)
        )
        assertEquals(2, alerts.size)
        val foodAlert = alerts.first { it.id == "food" }
        assertTrue(foodAlert.isOverBudget)
        assertEquals(107, foodAlert.percentUsed)
    }

    @Test
    fun neverParsesDay30AsYear2030AndPrefersAndroidSmsTimestamp() {
        val smsWithDay30 = "AlRajhi: SADAD Bill Payment SAR 132.25 to STC on 30/07/26"
        val parsedTextOnly = BankSmsParser.parseSingleSms(smsWithDay30)
        assertNotNull(parsedTextOnly)
        assertEquals(2026, parsedTextOnly!!.yearMonth().year)
        assertEquals(7, parsedTextOnly.yearMonth().monthValue)

        // When Android provides Telephony.Sms.DATE (e.g. Dec 20, 2026), it must be preferred
        val dec2026Millis = java.time.LocalDateTime.of(2026, 12, 20, 14, 30)
            .atZone(java.time.ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        val parsedFromInbox = BankSmsParser.parseSingleSms(
            rawBody = "AlRajhi: Purchase SAR 132.25 at SEC on 30/07/26",
            sender = "AlRajhiBank",
            smsTimestampMillis = dec2026Millis,
            requireFinancialContext = true
        )
        assertNotNull(parsedFromInbox)
        assertEquals(dec2026Millis, parsedFromInbox!!.timestampMillis)
        assertEquals(2026, parsedFromInbox.yearMonth().year)
        assertEquals(12, parsedFromInbox.yearMonth().monthValue)
    }

    @Test
    fun detectsAllSaudiSalaryAndCreditFormatsAsIncome() {
        val salarySamples = listOf(
            "AlRajhiBank" to "تم اضافة راتب بمبلغ 14,500.00 ريال الى حسابك 1234",
            "AlRajhiBank" to "تحويل رواتب\nمبلغ: 12,000.00 SAR\nحساب: *4421",
            "SNB" to "SNB: Credit Transfer of SAR 16,200.00 to Account **3310 on 27/11/2026",
            "Alinma" to "مصرف الإنماء: قيد دائن بمبلغ 11,300.00 ريال في حسابك",
            "RiyadBank" to "Riyad Bank: Cr. SAR 13,000.00 Salary Transfer Acct *8810",
            "SAB" to "SAB: Your account *9910 has been credited with SAR 18,000.00 Payroll"
        )
        for ((sender, body) in salarySamples) {
            val tx = BankSmsParser.parseSingleSms(body, sender = sender, requireFinancialContext = true)
            assertNotNull("Failed to parse salary SMS: $body", tx)
            assertEquals("Expected INCOME for: $body", TransactionType.INCOME, tx!!.type)
            assertEquals(SpendingCategory.INCOME, tx.category)
        }

        // Credit Card purchase must still be EXPENSE, not INCOME!
        val ccPurchase = "SNB: Purchase of SAR 150.00 using Credit Card ending 5544 at AMAZON.SA"
        val ccTx = BankSmsParser.parseSingleSms(ccPurchase, sender = "SNB", requireFinancialContext = true)
        assertNotNull(ccTx)
        assertEquals(TransactionType.EXPENSE, ccTx!!.type)
    }

    @Test
    fun blocksBillerConfirmationsRemindersAndDeclinedSmsWhileAllowingStcPay() {
        // Telecom & utility confirmation SMS MUST be rejected so bills aren't doubled
        assertNull(
            BankSmsParser.parseSingleSms(
                "عزيزي العميل، تم سداد فاتورتك بمبلغ 287.50 ريال بنجاح. شكراً لك",
                sender = "STC",
                requireFinancialContext = true
            )
        )
        assertNull(
            BankSmsParser.parseSingleSms(
                "Dear customer, thank you for your payment of SAR 342.15. Your bill has been paid.",
                sender = "SEC",
                requireFinancialContext = true
            )
        )
        assertNull(
            BankSmsParser.parseSingleSms(
                "تم استلام سداد فاتورة المياه بمبلغ 132.25 ريال",
                sender = "NWC",
                requireFinancialContext = true
            )
        )
        // Unknown biller receipt without bank signature should also be ignored
        assertNull(
            BankSmsParser.parseSingleSms(
                "Thank you for your payment of SAR 250.00. Your invoice has been paid.",
                sender = "SomeGymKSA",
                requireFinancialContext = true
            )
        )
        // Bill issued / due reminder must NOT be counted as spending
        assertNull(
            BankSmsParser.parseSingleSms(
                "AlRajhiBank: تذكير بسداد فاتورتك بمبلغ 340.00 ريال قبل تاريخ الاستحقاق",
                sender = "AlRajhiBank",
                requireFinancialContext = true
            )
        )
        // Declined swipe must NOT be counted as spending
        assertNull(
            BankSmsParser.parseSingleSms(
                "AlRajhiBank: Declined Purchase SAR 500.00 at EXTRA STORES due to insufficient funds",
                sender = "AlRajhiBank",
                requireFinancialContext = true
            )
        )
        // stc pay wallet MUST still be accepted (distinct from STC telecom!)
        val stcPayTx = BankSmsParser.parseSingleSms(
            "stc pay: You paid SAR 42.00 to ALBAIK on 2026-12-20",
            sender = "stcpay",
            requireFinancialContext = true
        )
        assertNotNull(stcPayTx)
        assertEquals("stc pay", stcPayTx!!.bank)
        assertEquals(TransactionType.EXPENSE, stcPayTx.type)
    }

    @Test
    fun parsesSaudiAlRajhiArabicTemplatesAccurately() {
        // 1. Incoming local transfer (monthly salary)
        val sms1 = """
            حوالة محلية واردة بـSR 15420.50
            لـ1234
            من;شركة التقنية
            26/11/26 14:16
        """.trimIndent()
        val tx1 = BankSmsParser.parseSingleSms(sms1, sender = "AlRajhiBank", requireFinancialContext = true)
        assertNotNull(tx1)
        assertEquals(TransactionType.INCOME, tx1!!.type)
        assertEquals(SpendingCategory.INCOME, tx1.category)
        assertEquals(15420.50, tx1.amountSar, 0.001)
        assertEquals("شركة التقنية", tx1.merchant)
        assertEquals("1234", tx1.cardLast4)

        // 2. Incoming internal transfer
        val sms2 = """
            حوالة داخلية واردة بـSR 1250
            لـ1234
            من9876;مستخدم تجريبي
            26/11/30 00:12
        """.trimIndent()
        val tx2 = BankSmsParser.parseSingleSms(sms2, sender = "AlRajhiBank", requireFinancialContext = true)
        assertNotNull(tx2)
        assertEquals(TransactionType.INCOME, tx2!!.type)
        assertEquals(SpendingCategory.INCOME, tx2.category)
        assertEquals(1250.0, tx2.amountSar, 0.001)
        assertEquals("مستخدم تجريبي", tx2.merchant)
        assertEquals("1234", tx2.cardLast4)

        // 3. One-time SADAD bill payment
        val sms3 = """
            سداد فاتورة لمرة واحدة
            من:1234
            مبلغ:420.50 SAR
            مفوتر:177
            الخدمة:وزارة الشؤون البلدية والقروية 
            الفاتورة:110022003344 
            21/12/26 12:03
        """.trimIndent()
        val tx3 = BankSmsParser.parseSingleSms(sms3, sender = "AlRajhiBank", requireFinancialContext = true)
        assertNotNull(tx3)
        assertEquals(TransactionType.EXPENSE, tx3!!.type)
        assertEquals(SpendingCategory.BILLS, tx3.category)
        assertEquals(420.50, tx3.amountSar, 0.001)
        assertEquals("وزارة الشؤون البلدية والقروية", tx3.merchant)
        assertEquals("1234", tx3.cardLast4)

        // 4. Online mada purchase at Tamara
        val sms4 = """
            شراء انترنت بـSR 349.00 
            عبر4321;مدى
            من1234
            لـTamara
            22/12/26 11:23
        """.trimIndent()
        val tx4 = BankSmsParser.parseSingleSms(sms4, sender = "AlRajhiBank", requireFinancialContext = true)
        assertNotNull(tx4)
        assertEquals(TransactionType.EXPENSE, tx4!!.type)
        assertEquals(SpendingCategory.SHOPPING, tx4.category)
        assertEquals(349.00, tx4.amountSar, 0.001)
        assertEquals("Tamara", tx4.merchant)
        assertEquals("4321", tx4.cardLast4)

        // 5. Outgoing local transfer mirror MUST be TRANSFER (not INCOME!)
        val sms5 = """
            حوالة محلية صادرة بـSR 500
            من:1234
            لـخالد العتيبي
            22/12/26 15:00
        """.trimIndent()
        val tx5 = BankSmsParser.parseSingleSms(sms5, sender = "AlRajhiBank", requireFinancialContext = true)
        assertNotNull(tx5)
        assertEquals(TransactionType.TRANSFER, tx5!!.type)
        assertEquals(SpendingCategory.TRANSFERS, tx5.category)
        assertEquals("خالد العتيبي", tx5.merchant)

        // 6. Follow-up Balady / Tamara confirmation SMS MUST be ignored!
        assertNull(
            BankSmsParser.parseSingleSms(
                "تم سداد الفاتورة رقم 110022003344 بمبلغ 420.50 ريال بنجاح",
                sender = "Balady",
                requireFinancialContext = true
            )
        )
        assertNull(
            BankSmsParser.parseSingleSms(
                "تم سداد الدفعة بمبلغ 349.00 ريال بنجاح",
                sender = "Tamara",
                requireFinancialContext = true
            )
        )
    }

    @Test
    fun trustedCustomProviderParsesTransactionsButIgnoresPromosAndOtps() {
        // User manually enables a custom wallet/bank sender not in hardcoded list
        val customTx = BankSmsParser.parseSingleSms(
            rawBody = "Purchase SAR 88.00 at ALBAIK on 2026-12-22",
            sender = "MyCustomWallet",
            requireFinancialContext = true,
            trustedSender = true
        )
        assertNotNull(customTx)
        assertEquals("MyCustomWallet", customTx!!.bank)
        assertEquals(88.0, customTx.amountSar, 0.001)

        // Promo SMS from even a trusted bank must NOT be parsed as spending
        val promo = BankSmsParser.parseSingleSms(
            rawBody = "Win SAR 10,000 this Ramadan with our rewards campaign!",
            sender = "AlRajhiBank",
            requireFinancialContext = true,
            trustedSender = true
        )
        assertNull(promo)
    }

    @Test
    fun categorizesExpandedSaudiPosMerchantsAndWalletTopUps() {
        val cases = listOf(
            "شراء نقاط بيع بـSR 18.00\nعبر4321;مدى\nلـبوفيه النور" to SpendingCategory.FOOD,
            "شراء نقاط بيع بـSR 22.00\nعبر4321;مدى\nلـمحمصة خطوة" to SpendingCategory.FOOD,
            "شراء نقاط بيع بـSR 64.00\nعبر4321;مدى\nلـتموينات الخير" to SpendingCategory.GROCERIES,
            "شراء نقاط بيع بـSR 450.00\nعبر4321;مدى\nلـIKEA" to SpendingCategory.HOUSING,
            "شراء انترنت بـSR 120.00\nعبر4321;مدى\nلـVOX CINEMAS" to SpendingCategory.ENTERTAINMENT,
            "شراء نقاط بيع بـSR 45.00\nعبر4321;مدى\nلـمغسلة النجوم" to SpendingCategory.SHOPPING,
            "شراء نقاط بيع بـSR 80.00\nعبر4321;مدى\nلـحلاق الأناقة" to SpendingCategory.SHOPPING,
            "شراء نقاط بيع بـSR 95.00\nعبر4321;مدى\nلـمحطة التسهيلات" to SpendingCategory.FUEL,
            "شراء انترنت بـSR 1000.00\nعبر4321;مدى\nلـurpay" to SpendingCategory.TRANSFERS
        )
        for ((sms, expected) in cases) {
            val tx = BankSmsParser.parseSingleSms(sms, sender = "AlRajhiBank", requireFinancialContext = true)
            assertNotNull("Failed to parse: $sms", tx)
            assertEquals("Wrong category for: $sms", expected, tx!!.category)
        }

        // Purchase made VIA stc pay to an unknown shop must stay OTHER (not TRANSFERS or BILLS)
        val unknownViaStcPay = BankSmsParser.parseSingleSms(
            "stc pay: You paid SAR 50.00 to XYZ_UNIQUE_NAME on 2026-12-22",
            sender = "stcpay",
            requireFinancialContext = true
        )
        assertNotNull(unknownViaStcPay)
        assertEquals(SpendingCategory.OTHER, unknownViaStcPay!!.category)
    }

    @Test
    fun internalTransferAlTatbeeqIsTransferNeverHealthAndShortKeywordsUseBoundaries() {
        val internalTransfer = """
            تحويل داخلي - التطبيق
            مبلغ: 500.00 SAR
            من:1234
            19/12/26 16:07
        """.trimIndent()
        val tx = BankSmsParser.parseSingleSms(internalTransfer, sender = "AlRajhiBank", requireFinancialContext = true)
        assertNotNull(tx)
        assertEquals(TransactionType.TRANSFER, tx!!.type)
        assertEquals(SpendingCategory.TRANSFERS, tx.category)

        // Word-boundary check: "التطبيق" in a regular purchase must NOT trigger "طبي" (Health)
        val appPurchase = "شراء انترنت بـSR 50.00\nعبر4321;مدى\nلـشركة التطبيقات الذكية"
        val txApp = BankSmsParser.parseSingleSms(appPurchase, sender = "AlRajhiBank", requireFinancialContext = true)
        assertNotNull(txApp)
        assertEquals(SpendingCategory.OTHER, txApp!!.category)
    }

    @Test
    fun paydayCycleSnapsToSalaryDepositBetween25thAnd30th() {
        val txs = listOf(
            // Nov salary arrives early on Nov 26 (weekend shift!)
            BankSmsParser.parseSingleSms("حوالة محلية واردة بـSR 16000\nلـ1234\nمن;Employer\n26/11/26 10:00", sender = "AlRajhiBank")!!,
            BankSmsParser.parseSingleSms("شراء انترنت بـSR 300\nعبر4321;مدى\nلـTamara\n10/12/26 12:00", sender = "AlRajhiBank")!!,
            // Dec salary arrives on Dec 27
            BankSmsParser.parseSingleSms("حوالة محلية واردة بـSR 16000\nلـ1234\nمن;Employer\n27/12/26 10:00", sender = "AlRajhiBank")!!,
            BankSmsParser.parseSingleSms("شراء نقاط بيع بـSR 80\nعبر4321;مدى\nلـALBAIK\n28/12/26 18:00", sender = "AlRajhiBank")!!
        )
        val config = com.masarif.tracker.domain.model.PaydayCycleConfig(
            enabled = true,
            startDay = 27,
            snapToSalaryWindow = true
        )
        val periods = AnalyticsEngine.buildCyclePeriods(txs, config)
        assertTrue("Expected at least 2 salary cycles", periods.size >= 2)
        // Newest cycle starts on Dec 27 (exact salary date)
        assertEquals(java.time.LocalDate.of(2026, 12, 27), periods[0].startDate)
        // Previous cycle starts on Nov 26 (snapped to actual Nov 26 salary deposit!) and ends Dec 26
        assertEquals(java.time.LocalDate.of(2026, 11, 26), periods[1].startDate)
        assertEquals(java.time.LocalDate.of(2026, 12, 26), periods[1].endDate)
    }

    @Test
    fun parsesBetweenOwnAccountsTransferSms() {
        val sms = """
            حوالة بين حساباتك
            مبلغ: SR 1800
            من:1234
            الى:5678
            26/11/30 22:25
        """.trimIndent()
        val tx = BankSmsParser.parseSingleSms(sms, sender = "AlRajhiBank", requireFinancialContext = true)
        assertNotNull(tx)
        assertEquals(TransactionType.TRANSFER, tx!!.type)
        assertEquals(SpendingCategory.TRANSFERS, tx.category)
        assertEquals(1800.0, tx.amountSar, 0.001)
        assertEquals("Own Transfer (••1234 → ••5678)", tx.merchant)
    }

    @Test
    fun creditCardPaymentIsTransferAndPeriodNetExcludesTransfers() {
        val ccPay = BankSmsParser.parseSingleSms(
            "سداد البطاقة الائتمانية بمبلغ 3,200.00 ريال من حساب 1234",
            sender = "AlRajhiBank",
            requireFinancialContext = true
        )
        assertNotNull(ccPay)
        assertEquals(TransactionType.TRANSFER, ccPay!!.type)
        assertEquals(SpendingCategory.TRANSFERS, ccPay.category)

        val salary = BankSmsParser.parseSingleSms("حوالة محلية واردة بـSR 16000\nلـ1234\nمن;Employer\n26/11/26 10:00", sender = "AlRajhiBank")!!
        val ownMove = BankSmsParser.parseSingleSms("حوالة بين حساباتك\nمبلغ: SR 11000\nمن:1234\nالى:5678\n28/11/26 10:00", sender = "AlRajhiBank")!!
        val externalTransfer = BankSmsParser.parseSingleSms("حوالة داخلية صادرة بـSR 1200\nمن:1234\nلـ3344;سعد الحربي\n29/11/26 10:00", sender = "AlRajhiBank")!!
        val spend = BankSmsParser.parseSingleSms("شراء انترنت بـSR 4000\nعبر4321;مدى\nلـTamara\n10/12/26 10:00", sender = "AlRajhiBank")!!
        val txs = listOf(salary, ownMove, externalTransfer, spend)
        val periods = AnalyticsEngine.buildCyclePeriods(txs, com.masarif.tracker.domain.model.PaydayCycleConfig(enabled = true, startDay = 26, snapToSalaryWindow = true))
        val summaries = AnalyticsEngine.computePeriodSummaries(txs, periods)
        val dec = summaries.first()
        assertEquals(16000.0, dec.incomeSar, 0.01)
        assertEquals(4000.0, dec.spentSar, 0.01)
        // Own-account moves (11,000) MUST NOT inflate external outgoing transfers (1,200)!
        assertEquals(1200.0, dec.transfersSar, 0.01)
        assertEquals(11000.0, dec.internalMovesSar, 0.01)
        assertTrue(BankSmsParser.isInternalOwnAccountTransfer(ownMove))
        assertTrue(BankSmsParser.isExternalOutgoingTransfer(externalTransfer))
        // Net saved must be Income - Real Spending (12,000), NOT negative from internal transfer!
        assertEquals(12000.0, dec.netSavedSar, 0.01)
    }

    @Test
    fun earlySalaryOn24thNeverBundlesTwoSalariesIntoOneCycle() {
        val txs = listOf(
            BankSmsParser.parseSingleSms("حوالة محلية واردة بـSR 16000\nلـ1234\nمن;Employer\n27/10/26 10:00", sender = "AlRajhiBank")!!,
            BankSmsParser.parseSingleSms("حوالة محلية واردة بـSR 16000\nلـ1234\nمن;Employer\n24/11/26 10:00", sender = "AlRajhiBank")!!,
            BankSmsParser.parseSingleSms("حوالة محلية واردة بـSR 16000\nلـ1234\nمن;Employer\n27/12/26 10:00", sender = "AlRajhiBank")!!
        )
        val periods = AnalyticsEngine.buildCyclePeriods(
            txs,
            com.masarif.tracker.domain.model.PaydayCycleConfig(enabled = true, startDay = 27, snapToSalaryWindow = true)
        )
        val summaries = AnalyticsEngine.computePeriodSummaries(txs, periods)
        // Every single salary cycle must contain exactly ONE salary (16,000), NEVER 32,000!
        for (s in summaries) {
            assertEquals("Cycle ${s.period.labelEn} bundled multiple salaries!", 16000.0, s.incomeSar, 0.01)
        }
    }

    @Test
    fun userDefinedSalarySmsAnchorsAnyPaydayAndIgnoresOtherLargeTransfers() {
        val salOct = BankSmsParser.parseSingleSms(
            "حوالة محلية واردة بـSR 18500\nلـ1234\nمن;شركة المستقبل\n05/10/26 09:00",
            sender = "AlRajhiBank"
        )!!
        val randomBigTransfer = BankSmsParser.parseSingleSms(
            "حوالة محلية واردة بـSR 25000\nلـ1234\nمن;خالد السبيعي\n28/10/26 14:00",
            sender = "AlRajhiBank"
        )!!
        val salNov = BankSmsParser.parseSingleSms(
            "حوالة محلية واردة بـSR 18500\nلـ1234\nمن;شركة المستقبل\n04/11/26 09:00",
            sender = "AlRajhiBank"
        )!!
        val salDec = BankSmsParser.parseSingleSms(
            "حوالة محلية واردة بـSR 18500\nلـ1234\nمن;شركة المستقبل\n06/12/26 09:00",
            sender = "AlRajhiBank"
        )!!

        val sig = BankSmsParser.extractSalarySignature(salOct)
        assertEquals("شركة المستقبل", sig)

        val patterns = listOf(sig)
        assertTrue(BankSmsParser.matchesSalaryPattern(salOct, patterns))
        assertTrue(BankSmsParser.matchesSalaryPattern(salNov, patterns))
        assertTrue(!BankSmsParser.matchesSalaryPattern(randomBigTransfer, patterns))

        val txs = listOf(salOct, randomBigTransfer, salNov, salDec)
        // 1. Optional Salary Cycle ON -> anchored strictly to exact user Salary SMS dates (Oct 5, Nov 4, Dec 6),
        //    ignoring the larger 25,000 SAR non-salary transfer on Oct 28!
        val salaryConfig = com.masarif.tracker.domain.model.PaydayCycleConfig(
            enabled = true,
            startDay = 5,
            salaryPatterns = patterns
        )
        val salaryPeriods = AnalyticsEngine.buildCyclePeriods(txs, salaryConfig)
        assertEquals(3, salaryPeriods.size)
        assertEquals(java.time.LocalDate.of(2026, 12, 6), salaryPeriods[0].startDate)
        assertEquals(java.time.LocalDate.of(2026, 11, 4), salaryPeriods[1].startDate)
        assertEquals(java.time.LocalDate.of(2026, 12, 5), salaryPeriods[1].endDate)
        assertEquals(java.time.LocalDate.of(2026, 10, 5), salaryPeriods[2].startDate)
        assertEquals(java.time.LocalDate.of(2026, 11, 3), salaryPeriods[2].endDate)

        // 2. Optional Salary Cycle OFF -> pure Calendar Months (1..end of month) for business owners / freelancers
        val calendarConfig = com.masarif.tracker.domain.model.PaydayCycleConfig(
            enabled = false,
            startDay = 5,
            salaryPatterns = patterns
        )
        val calPeriods = AnalyticsEngine.buildCyclePeriods(txs, calendarConfig)
        assertEquals(3, calPeriods.size)
        assertEquals(java.time.LocalDate.of(2026, 12, 1), calPeriods[0].startDate)
        assertEquals(java.time.LocalDate.of(2026, 12, 31), calPeriods[0].endDate)
    }

    @Test
    fun customIncomeAndTransferRulesOverrideTransactionTypeWhileProtectingRefunds() {
        val rules = listOf(
            MerchantRule(id = 1, pattern = "متجر سلة", category = SpendingCategory.INCOME),
            MerchantRule(id = 2, pattern = "حسابي الادخاري", category = SpendingCategory.TRANSFERS),
            MerchantRule(id = 3, pattern = "Tamara", category = SpendingCategory.SHOPPING)
        )

        // Business/merchant settlement whose phrasing wasn't detected as INCOME is promoted to INCOME by custom rule
        val businessTx = BankSmsParser.parseSingleSms(
            rawBody = "AlRajhiBank: تسوية نقاط بيع بمبلغ 4,250.00 ريال متجر سلة 15/12/26",
            sender = "AlRajhiBank",
            customRules = rules
        )
        assertNotNull(businessTx)
        assertEquals(TransactionType.INCOME, businessTx!!.type)
        assertEquals(SpendingCategory.INCOME, businessTx.category)

        // Incoming transfer from user's own savings account marked as TRANSFER stays excluded from Income
        val ownIncomingTx = BankSmsParser.parseSingleSms(
            rawBody = "حوالة داخلية واردة بـSR 3000\nلـ1234\nمن;حسابي الادخاري\n18/12/26 10:00",
            sender = "AlRajhiBank",
            customRules = rules
        )
        assertNotNull(ownIncomingTx)
        assertEquals(TransactionType.TRANSFER, ownIncomingTx!!.type)
        assertEquals(SpendingCategory.TRANSFERS, ownIncomingTx.category)

        // Refund from a Shopping merchant must stay INCOME even though Tamara has a Shopping rule
        val refundTx = BankSmsParser.parseSingleSms(
            rawBody = "AlRajhiBank: استرجاع مبلغ 250.00 SAR من Tamara 20/12/26",
            sender = "AlRajhiBank",
            customRules = rules
        )
        assertNotNull(refundTx)
        assertEquals(TransactionType.INCOME, refundTx!!.type)
        assertEquals(SpendingCategory.INCOME, refundTx.category)
    }

    @Test
    fun rejectsTransferOtpAndDeduplicatesPairedOwnAccountAndInternalTransfers() {
        // 1. OTP SMS that mentions a transfer/amount MUST be rejected unconditionally
        val transferOtp = "AlRajhiBank: رمز التحقق 4921 لتنفيذ تحويل داخلي - التطبيق بمبلغ 35.00 ريال. لا تشارك الرمز"
        assertNull(BankSmsParser.parseSingleSms(transferOtp, sender = "AlRajhiBank", requireFinancialContext = true))

        // 2. Paired own-account SMS ("حوالة واردة بين حساباتك" + "حوالة صادرة بين حساباتك")
        val ownIncoming = """
            حوالة واردة بين حساباتك
            ب:SR 5000
            ل:5678
            من:1234
            20/12/26 10:55
        """.trimIndent()
        val ownOutgoing = """
            حوالة صادرة بين حساباتك
            ب:SR 5000
            من:1234
            ل:5678
            20/12/26 10:55
        """.trimIndent()
        val txIn = BankSmsParser.parseSingleSms(ownIncoming, sender = "AlRajhiBank", requireFinancialContext = true)
        val txOut = BankSmsParser.parseSingleSms(ownOutgoing, sender = "AlRajhiBank", requireFinancialContext = true)
        assertNotNull(txIn)
        assertNotNull(txOut)
        // NEITHER leg may be counted as Income — both are TRANSFER!
        assertEquals(TransactionType.TRANSFER, txIn!!.type)
        assertEquals(TransactionType.TRANSFER, txOut!!.type)
        assertTrue("Paired own-account SMS must deduplicate", BankSmsParser.isDuplicateOf(txIn, txOut))
        assertTrue(BankSmsParser.transactionRichnessScore(txOut) > BankSmsParser.transactionRichnessScore(txIn))

        // 3. Duplicate internal transfer alert: named recipient + generic "تحويل داخلي - التطبيق" at same minute
        val namedTransfer = BankSmsParser.parseSingleSms(
            "حوالة داخلية صادرة بـSR 35.00\nمن:1234\nلـ3344;سعد الحربي\n08/12/26 14:44",
            sender = "AlRajhiBank",
            requireFinancialContext = true
        )!!
        val genericAppAlert = BankSmsParser.parseSingleSms(
            "تحويل داخلي - التطبيق\nمبلغ: 35.00 SAR\n08/12/26 14:44",
            sender = "AlRajhiBank",
            requireFinancialContext = true
        )!!
        assertEquals(TransactionType.TRANSFER, namedTransfer.type)
        assertEquals(TransactionType.TRANSFER, genericAppAlert.type)
        assertTrue("Generic app alert must deduplicate against named transfer", BankSmsParser.isDuplicateOf(genericAppAlert, namedTransfer))
        assertTrue(
            "Richness score must keep named recipient over generic app alert",
            BankSmsParser.transactionRichnessScore(namedTransfer) > BankSmsParser.transactionRichnessScore(genericAppAlert)
        )

        // 4. Two transfers to DIFFERENT named people at the same minute must NOT be merged!
        val otherRecipient = BankSmsParser.parseSingleSms(
            "حوالة داخلية صادرة بـSR 35.00\nمن:1234\nلـ8811;أحمد العتيبي\n08/12/26 14:45",
            sender = "AlRajhiBank",
            requireFinancialContext = true
        )!!
        assertTrue(
            "Distinct recipients must NOT be deduplicated",
            !BankSmsParser.isDuplicateOf(otherRecipient, namedTransfer)
        )
    }

    @Test
    fun backupCodecRoundTripsArabicRulesOverridesSalaryPatternsAndSettings() {
        val original = com.masarif.tracker.domain.parser.MasarifBackupData(
            schemaVersion = 1,
            exportedAtMillis = 1_766_500_000_000L,
            language = com.masarif.tracker.domain.model.AppLanguage.ARABIC,
            paydayConfig = com.masarif.tracker.domain.model.PaydayCycleConfig(
                enabled = true,
                startDay = 26,
                snapToSalaryWindow = true,
                salaryPatterns = listOf("شركة الحلول الرقمية", "Employer \"HQ\"")
            ),
            merchantRules = listOf(
                MerchantRule(pattern = "مقهى \"الرياض\"", category = SpendingCategory.FOOD),
                MerchantRule(pattern = "متجر سلة", category = SpendingCategory.INCOME),
                MerchantRule(pattern = "حسابي الادخاري", category = SpendingCategory.TRANSFERS)
            ),
            budgets = mapOf("overall" to 6500.0, "food" to 1200.5),
            smsSenders = listOf(
                com.masarif.tracker.domain.parser.BackupSmsSender("AlRajhiBank", "Al Rajhi Bank", true),
                com.masarif.tracker.domain.parser.BackupSmsSender("STC", null, false)
            ),
            manualOverrides = listOf(
                com.masarif.tracker.domain.parser.BackupManualOverride(
                    fingerprint = "2026-12-10|45.50|EXPENSE|starbucks|al rajhi",
                    merchant = "Starbucks Coffee",
                    categoryId = "food",
                    type = "EXPENSE",
                    note = "Morning coffee\nwith friend"
                )
            )
        )

        val json = com.masarif.tracker.domain.parser.BackupCodec.encode(original)
        val decoded = com.masarif.tracker.domain.parser.BackupCodec.decode(json)

        assertEquals(original.language, decoded.language)
        assertEquals(original.paydayConfig, decoded.paydayConfig)
        assertEquals(original.merchantRules.size, decoded.merchantRules.size)
        assertEquals("مقهى \"الرياض\"", decoded.merchantRules[0].pattern)
        assertEquals(SpendingCategory.FOOD, decoded.merchantRules[0].category)
        assertEquals(SpendingCategory.INCOME, decoded.merchantRules[1].category)
        assertEquals(6500.0, decoded.budgets["overall"]!!, 0.001)
        assertEquals(1200.5, decoded.budgets["food"]!!, 0.001)
        assertEquals(2, decoded.smsSenders.size)
        assertEquals(true, decoded.smsSenders[0].isEnabled)
        assertEquals(false, decoded.smsSenders[1].isEnabled)
        assertEquals(1, decoded.manualOverrides.size)
        assertEquals("Morning coffee\nwith friend", decoded.manualOverrides[0].note)
    }
}
