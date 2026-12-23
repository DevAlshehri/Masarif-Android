package com.masarif.tracker.data.sms

object SampleSmsSeeder {
    val defaultBudgets: Map<String, Double> = mapOf(
        "overall" to 5000.0,
        "food" to 850.0,
        "groceries" to 1000.0,
        "housing" to 2500.0,
        "fuel" to 350.0,
        "bills" to 800.0,
        "shopping" to 800.0,
        "entertainment" to 500.0,
        "subscriptions" to 600.0,
        "health" to 300.0
    )

    val sampleSaudiMessages: List<Pair<String, String>> = listOf(
        "AlRajhiBank" to "مصرف الراجحي\nإيداع راتب\nمبلغ: 15,800.00 ريال\nمن: شركة الحلول الرقمية\nفي: 2026-12-01 01:10",
        "AlRajhiBank" to "AlRajhiBank\nOnline Purchase\nCard:4521\nAmount:SAR 49.00\nAt:NETFLIX.COM\nOn:2026-12-01 08:05",
        "AlRajhiBank" to "AlRajhiBank\nOnline Purchase. Visa card *4521 charged USD 20.00 (SAR 75.00) at OPENAI *CHATGPT on 2026-12-02 10:12",
        "AlRajhiBank" to "مصرف الراجحي\nسداد فاتورة\nمبلغ: 365.40 SAR\nإلى: الشركة السعودية للكهرباء SEC\nفي: 2026-12-03 09:40",
        "SNB" to "SNB: SADAD Bill Payment of SAR 287.50 to STC Postpaid on 04/12/2026 11:20.",
        "AlRajhiBank" to "AlRajhiBank\nPoS Purchase\nBy:1234;mada(Apple Pay)\nAmount:SAR 350.00\nAt:FITNESS TIME\nOn:2026-12-04 17:30",
        "AlRajhiBank" to "مصرف الراجحي\nحوالة صادرة\nمبلغ: 1,500.00 SAR\nإلى: الوالدة - مصروف شهري\nفي: 2026-12-05 12:15",
        "SNB" to "SNB: Purchase of SAR 342.80 at TAMIMI MARKETS using Mada Card ending 8821 on 06/12/2026 18:45. Balance: SAR 12,180.20",
        "Alinma" to "Alinma: POS Purchase\nAmount: 118.00 SAR\nMerchant: SASCO FUEL STATION\nCard: **7744\nDate: 2026-12-07 08:15",
        "Alinma" to "مصرف الإنماء: شراء نقاط بيع\nالمبلغ: 24.00 ريال\nالتاجر: بارنز كافيه BARNS CAFE\nالبطاقة: 7744\nالتاريخ: 2026-12-08 07:50",
        "SAB" to "SAB: Purchase of SAR 74.00 at HUNGERSTATION on card ending 3309 on 08 Dec 2026.",
        "AlRajhiBank" to "AlRajhiBank\nOnline Purchase\nCard:4521\nAmount:SAR 39.99\nAt:APPLE.COM/BILL ICLOUD\nOn:2026-12-09 06:00",
        "RiyadBank" to "Riyad Bank: Purchase SAR 429.00 at AMAZON.SA via Apple Pay card *9012 on 10-12-2026 21:14. Avl Bal: SAR 6,840.00",
        "stcpay" to "stc pay: You paid SAR 52.00 to JAHEZ on 2026-12-11 20:30. Remaining balance: SAR 788.00",
        "SNB" to "الأهلي: عملية شراء بمبلغ 215.50 ريال لدى بنده PANDA ببطاقة مدى تنتهي بـ 8821 في 2026/12/12 17:20",
        "RiyadBank" to "بنك الرياض: شراء بمبلغ 138.00 ر.س لدى النهدي NAHDI بطاقة *9012 تاريخ 13-12-2026",
        "urpay" to "urpay: Purchase of SAR 29.00 at HALF MILLION on 14/12/2026 10:15",
        "AlRajhiBank" to "AlRajhiBank\nPoS Purchase\nBy:1234;mada(Apple Pay)\nAmount:SAR 268.00\nAt:THE ROMANSIAH RESTAURANT\nOn:2026-12-15 21:05",
        "Alinma" to "Alinma: POS Purchase\nAmount: 105.00 SAR\nMerchant: ALDREES FUEL\nCard: **7744\nDate: 2026-12-16 14:10",
        "SNB" to "SNB: Purchase of SAR 294.00 at DANUBE CO using Mada Card ending 8821 on 17/12/2026 19:25. Balance: SAR 11,670.70",
        "AlRajhiBank" to "AlRajhiBank\nPoS Purchase\nBy:1234;mada(Apple Pay)\nAmount:SAR 46.50\nAt:STARBUCKS COFFEE\nOn:2026-12-18 09:15",
        "AlRajhiBank" to "مصرف الراجحي\nشراء نقاط بيع\nبطاقة: 1234 مدى (Apple Pay)\nمبلغ: 84.00 SAR\nلدى: البيك ALBAIK\nفي: 2026-12-19 20:10",
        "SAB" to "SAB: Purchase of SAR 195.00 at NOON.COM on card ending 3309 on 19 Dec 2026.",
        "stcpay" to "stc pay: You paid SAR 92.00 to HUNGERSTATION on 2026-12-20 21:45. Remaining balance: SAR 696.00",
        "AlRajhiBank" to "AlRajhiBank\nPoS Purchase\nBy:1234;mada(Apple Pay)\nAmount:SAR 162.00\nAt:SHAWARMER\nOn:2026-12-21 19:30",
        "AlRajhiBank" to "مصرف الراجحي\nشراء نقاط بيع\nبطاقة: 1234\nمبلغ: 310.00 ريال\nلدى: مكتبة جرير JARIR\nفي: 2026-12-21 16:40",

        // Previous month (November 2026) for monthly comparison & recurring detection
        "AlRajhiBank" to "مصرف الراجحي\nإيداع راتب\nمبلغ: 15,800.00 ريال\nمن: شركة الحلول الرقمية\nفي: 2026-11-01 01:05",
        "AlRajhiBank" to "AlRajhiBank\nOnline Purchase\nCard:4521\nAmount:SAR 49.00\nAt:NETFLIX.COM\nOn:2026-11-01 08:05",
        "AlRajhiBank" to "AlRajhiBank\nOnline Purchase. Visa card *4521 charged USD 20.00 (SAR 75.00) at OPENAI *CHATGPT on 2026-11-02 10:12",
        "AlRajhiBank" to "مصرف الراجحي\nسداد فاتورة\nمبلغ: 412.00 SAR\nإلى: الشركة السعودية للكهرباء SEC\nفي: 2026-11-03 09:40",
        "SNB" to "SNB: SADAD Bill Payment of SAR 287.50 to STC Postpaid on 04/11/2026 11:20.",
        "AlRajhiBank" to "AlRajhiBank\nPoS Purchase\nBy:1234;mada(Apple Pay)\nAmount:SAR 350.00\nAt:FITNESS TIME\nOn:2026-11-04 17:30",
        "AlRajhiBank" to "مصرف الراجحي\nحوالة صادرة\nمبلغ: 1,500.00 SAR\nإلى: الوالدة - مصروف شهري\nفي: 2026-11-05 12:15",
        "SNB" to "SNB: Purchase of SAR 495.00 at TAMIMI MARKETS using Mada Card ending 8821 on 08/11/2026 18:15.",
        "AlRajhiBank" to "AlRajhiBank\nOnline Purchase\nCard:4521\nAmount:SAR 39.99\nAt:APPLE.COM/BILL ICLOUD\nOn:2026-11-09 06:00",
        "RiyadBank" to "Riyad Bank: Purchase SAR 680.00 at EXTRA STORES via Apple Pay card *9012 on 15-11-2026 20:10."
    )
}
