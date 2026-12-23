package com.masarif.tracker.domain.parser

import com.masarif.tracker.domain.model.BankTransaction
import com.masarif.tracker.domain.model.MerchantRule
import com.masarif.tracker.domain.model.SpendingCategory
import com.masarif.tracker.domain.model.TransactionType
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.roundToLong

/**
 * Bilingual (English & Arabic) Bank SMS Parser tailored for Saudi Arabia & GCC banks
 * and licensed digital wallets. Strictly filters out OTPs, declined transactions,
 * bill due reminders, and third-party biller confirmation SMS to prevent duplicates.
 */
object BankSmsParser {

    val currencyRatesToSar: Map<String, Double> = mapOf(
        "SAR" to 1.0,
        "USD" to 3.75,
        "AED" to 1.021,
        "EUR" to 4.05,
        "GBP" to 4.75,
        "KWD" to 12.22,
        "BHD" to 9.95,
        "QAR" to 1.03,
        "OMR" to 9.74,
        "EGP" to 0.078,
        "JOD" to 5.29,
        "TRY" to 0.11,
        "JPY" to 0.025
    )

    private data class BankSignature(val name: String, val patterns: List<Regex>)

    // Patterns are matched against Arabic-normalized text (أإآ->ا, ة->ه, ى->ي)
    private val knownBanks = listOf(
        BankSignature("Al Rajhi Bank", listOf(Regex("al\\s*rajhi|rajhi", RegexOption.IGNORE_CASE), Regex("الراجحي"))),
        BankSignature("SNB (AlAhli)", listOf(Regex("\\bsnb\\b|alahli|al\\s*ahli|\\bncb\\b", RegexOption.IGNORE_CASE), Regex("الاهلي"))),
        BankSignature("Alinma Bank", listOf(Regex("alinma", RegexOption.IGNORE_CASE), Regex("الانماء"))),
        BankSignature("Riyad Bank", listOf(Regex("riyad\\s*bank|\\briyad\\b", RegexOption.IGNORE_CASE), Regex("بنك\\s*الرياض"))),
        BankSignature("SAB (SABB)", listOf(Regex("\\bsabb?\\b|alawwal", RegexOption.IGNORE_CASE), Regex("بنك\\s*الاول|البنك\\s*الاول|ساب"))),
        BankSignature("STC Bank", listOf(Regex("stc\\s*bank|stcbank", RegexOption.IGNORE_CASE), Regex("بنك\\s*اس\\s*تي\\s*سي"))),
        BankSignature("stc pay", listOf(Regex("stc[-\\s]*pay|stcpay", RegexOption.IGNORE_CASE), Regex("اس\\s*تي\\s*سي\\s*باي"))),
        BankSignature("urpay", listOf(Regex("urpay", RegexOption.IGNORE_CASE), Regex("يورباي"))),
        BankSignature("Barq", listOf(Regex("\\bbarq\\b", RegexOption.IGNORE_CASE), Regex("محفظه\\s*برق|\\bبرق\\b"))),
        BankSignature("Tiqmo", listOf(Regex("tiqmo", RegexOption.IGNORE_CASE), Regex("تيكمو"))),
        BankSignature("Mobily Pay", listOf(Regex("mobily\\s*pay|mobilypay", RegexOption.IGNORE_CASE), Regex("موبايلي\\s*باي"))),
        BankSignature("AlinmaPay", listOf(Regex("alinma\\s*pay|alinmapay", RegexOption.IGNORE_CASE), Regex("الانماء\\s*باي"))),
        BankSignature("Enjaz", listOf(Regex("\\benjaz\\b", RegexOption.IGNORE_CASE), Regex("انجاز"))),
        BankSignature("Bank Albilad", listOf(Regex("albilad", RegexOption.IGNORE_CASE), Regex("البلاد"))),
        BankSignature("ANB", listOf(Regex("\\banb\\b|arab\\s*national", RegexOption.IGNORE_CASE), Regex("العربي\\s*الوطني"))),
        BankSignature("BSF", listOf(Regex("\\bbsf\\b|fransi", RegexOption.IGNORE_CASE), Regex("السعودي\\s*الفرنسي"))),
        BankSignature("Bank AlJazira", listOf(Regex("aljazira|\\bbaj\\b", RegexOption.IGNORE_CASE), Regex("الجزيره"))),
        BankSignature("SAIB", listOf(Regex("\\bsaib\\b|saudi\\s*investment", RegexOption.IGNORE_CASE), Regex("الاستثمار"))),
        BankSignature("meem (GIB)", listOf(Regex("\\bmeem\\b|\\bgib\\b", RegexOption.IGNORE_CASE), Regex("مصرفيه\\s*ميم"))),
        BankSignature("D360 Bank", listOf(Regex("d360", RegexOption.IGNORE_CASE))),
        BankSignature("Vision Bank", listOf(Regex("vision\\s*bank", RegexOption.IGNORE_CASE), Regex("بنك\\s*فيجن"))),
        BankSignature("Emirates NBD", listOf(Regex("emirates\\s*nbd|\\benbd\\b", RegexOption.IGNORE_CASE), Regex("الامارات\\s*دبي"))),
        BankSignature("FAB", listOf(Regex("\\bfab\\b|first\\s*abu\\s*dhabi", RegexOption.IGNORE_CASE))),
        BankSignature("ADCB", listOf(Regex("\\badcb\\b", RegexOption.IGNORE_CASE))),
        BankSignature("QNB", listOf(Regex("\\bqnb\\b", RegexOption.IGNORE_CASE))),
        BankSignature("KFH", listOf(Regex("\\bkfh\\b", RegexOption.IGNORE_CASE), Regex("بيت\\s*التمويل"))),
        BankSignature("NBK", listOf(Regex("\\bnbk\\b", RegexOption.IGNORE_CASE)))
    )

    // Non-bank senders (telecoms, utilities, billers, BNPL, delivery, couriers, gov, retail)
    // whose confirmation/invoice SMS must NEVER be recorded as duplicate bank spending.
    // Note: stc pay / stc bank / mobily pay are matched BEFORE this via knownBanks!
    private val blockedNonBankSenderRegex = Regex(
        "^(?:stc|mystc|mobily|zain|zainksa|salam|jawwy|virgin|virginmobile|lebara|redbull|" +
            "sec|alkahraba|secksa|nwc|mywater|sadad|ejar|absher|qiwa|gosi|muroor|najm|balady|momrah|efaa|tawuniya|bupa|medgulf|malath|tameeni|bcare|" +
            "tamara|tabby|mispay|madfu|amazon|noon|shein|namshi|extra|jarir|ikea|panda|othaim|tamimi|danube|nahdi|aldawaa|" +
            "hungerstation|jahez|keeta|toyou|thechefz|chefz|talabat|deliveroo|uber|careem|jeeny|bolt|" +
            "aramex|smsa|spl|dhl|fedex|naqel|aymakan|naqi|berain|saudia|flynas|flyadeal|" +
            "netflix|shahid|spotify|apple|google|microsoft|osn|fitnesstime|" +
            "الكهرباء|السعوديه\\s*للكهرباء|المياه|موبايلي|زين|سلام|ابشر|ايجار|التامينات|المرور|بلدي|ايفاء|تمارا|تابي)$",
        RegexOption.IGNORE_CASE
    )

    // Bank-origin markers used only if a user has a niche bank or numeric short code
    private val bankOriginMarkerRegex = Regex(
        "(\\bmada\\b|\\bvisa\\b|mastercard|apple\\s*pay|pos\\s*purchase|avl\\.?\\s*bal|available\\s+balance|card\\s*(?:ending|\\*+\\d{4})|" +
            "مدي|بطاقه\\s*مدي|نقاط\\s*بيع|الرصيد\\s*المتاح|بطاقه\\s*تنتهي|حساب\\s*رقم|قيد\\s*دائن|قيد\\s*مدين|" +
            "حواله\\s+(?:\\S+\\s+)?(?:وارده|صادره)|حواله\\s*بين\\s*حساب|سداد\\s*فاتوره\\s*لمره\\s*واحده|شراء\\s*(?:انترنت|نقاط\\s*بيع|عبر)|عبر\\s*\\d{4}\\s*;|مفوتر\\s*:)",
        RegexOption.IGNORE_CASE
    )

    // Messages that must ALWAYS be ignored (OTPs, declined swipes, bill reminders, biller receipts)
    private val otpRegex = Regex(
        "(otp|verification\\s*code|one[-\\s]*time\\s*pass|security\\s*code|passcode|auth\\s*code|confirmation\\s*code|secret\\s*code|do\\s+not\\s+share|never\\s+share|" +
            "رمز\\s*(?:التحقق|التفعيل|التوثيق|التاكيد|الامان|سري)|الرمز\\s*(?:السري|الموقت|التاكيدي)|كود\\s*(?:التحقق|التفعيل|التاكيد)|" +
            "كلمه\\s*(?:ال)?مرور\\s*(?:الموقته|لمره\\s*واحده)|رقم\\s*(?:التفعيل|سري\\s*موقت)|لا\\s*تشارك)",
        RegexOption.IGNORE_CASE
    )
    private val declinedOrFailedRegex = Regex(
        "(declined|transaction\\s+failed|payment\\s+failed|insufficient\\s+fund|insufficient\\s+bal|unsuccessful|rejected|cannot\\s+be\\s+processed|مرفوضه|مرفوض|رصيد\\s*غير\\s*كاف|عدم\\s*كفايه\\s*الرصيد|لا\\s*يوجد\\s*رصيد|تعذر\\s*تنفيذ|فشلت\\s*العمليه|لم\\s*تتم\\s*العمليه)",
        RegexOption.IGNORE_CASE
    )
    private val billReminderOrStatementRegex = Regex(
        "(bill\\s+is\\s+ready|bill\\s+issued|new\\s+bill|invoice\\s+issued|amount\\s+due|payment\\s+due|due\\s+date|please\\s+pay|minimum\\s+(?:payment|due)|statement\\s+(?:is\\s+ready|balance)|reminder\\s+to\\s+pay|" +
            "صدرت\\s*فاتور|فاتورتك\\s*(?:جاهزه|الصادره|الشهريه|بمبلغ)|يرجي\\s*(?:سداد|السداد|دفع)|المبلغ\\s*المستحق|تاريخ\\s*الاستحقاق|تذكير\\s*بسداد|كشف\\s*حساب|الحد\\s*الادني|بانتظار\\s*السداد|موعد\\s*السداد)",
        RegexOption.IGNORE_CASE
    )
    private val billerConfirmationRegex = Regex(
        "(thank\\s+you\\s+for\\s+(?:your\\s+)?payment|your\\s+payment\\s+(?:of\\s+.{0,24})?(?:has\\s+been\\s+)?received|we\\s+(?:have\\s+)?received\\s+your\\s+payment|your\\s+bill\\s+has\\s+been\\s+paid|invoice\\s+(?:has\\s+been\\s+)?paid|payment\\s+successful|installment\\s+paid|order\\s+confirmed|subscription\\s+renewed|" +
            "شكرا\\s*(?:لك\\s*)?(?:لسداد|علي\\s*سداد|لدفع)|تم\\s*استلام\\s*(?:سداد|مبلغ\\s*السداد|دفعتك|الدفعه)|تم\\s*(?:سداد|دفع)\\s*(?:فاتورتك|الفاتوره|الدفعه|القسط)|تم\\s*تاكيد\\s*طلبك|تم\\s*تجديد\\s*(?:باقتك|اشتراكك)|تم\\s*اعاده\\s*شحن|عزيزي\\s*العميل.{0,25}تم\\s*سداد)",
        RegexOption.IGNORE_CASE
    )

    private val financialActionRegex = Regex(
        "(purchase|pos\\b|paid|charged|debit|credit|credited|\\bcr\\b|deposit|deposited|salary|payroll|withdrawal|sadad|transfer|refund|reversal|cashback|" +
            "شراء|حواله|تحويل|سداد|ايداع|اضافه|اضيف|راتب|رواتب|مرتب|دائن|مدين|قيد|خصم|سحب\\s*نقدي|استرجاع|استرداد|دفع|وارده|صادره)",
        RegexOption.IGNORE_CASE
    )

    // Own-account transfers (BOTH incoming & outgoing legs, e.g. "حوالة واردة بين حساباتك" & "حوالة صادرة بين حساباتك")
    // MUST always be TRANSFER — never Income!
    private val ownAccountTransferRegex = Regex(
        "(between\\s+(?:your\\s+)?accounts|own\\s+account\\s+transfer|بين\\s*حساباتك|بين\\s*حساباتي|بين\\s*الحسابات|حواله\\s*(?:وارده\\s*|صادره\\s*)?بين\\s*حساب)",
        RegexOption.IGNORE_CASE
    )

    // Income / Credit classification (matched against Arabic-normalized text)
    private val salaryRegex = Regex(
        "(\\bsalary\\b|\\bpayroll\\b|راتب|رواتب|الراتب|مرتب|مكافاه)",
        RegexOption.IGNORE_CASE
    )
    private val refundRegex = Regex(
        "(refund|reversal|reversed|cashback|money\\s*back|استرجاع|استرداد|عكس\\s*عمليه|الغاء\\s*عمليه|ارجاع\\s*مبلغ)",
        RegexOption.IGNORE_CASE
    )
    private val creditCardPhraseRegex = Regex(
        "(credit\\s*card|بطاقه\\s*(?:ائتمان|ائتمانيه|الائتمان))",
        RegexOption.IGNORE_CASE
    )
    private val incomeRegex = Regex(
        "(credited|\\bcredit\\b|\\bcr\\.?\\s*[:\\-]|\\bcr\\b|inward|incoming|money\\s+received|you\\s+received|transfer\\s+received|received\\s+(?:sar|from)|deposit|deposited|added\\s+to\\s+your\\s+account|" +
            "ايداع|اضافه|اضيف|تم\\s*قيد|قيد\\s*دائن|عمليه\\s*دائن|\\bدائن\\b|وارده|\\bوارد\\b|حواله\\s*(?:\\S+\\s+)?مستلمه|استلام|مبلغ\\s*مضاف|رصيد\\s*مضاف|الي\\s*حسابك|في\\s*حسابك|بحسابك)",
        RegexOption.IGNORE_CASE
    )
    private val explicitOutflowGuardRegex = Regex(
        "(outgoing|outward|debit\\s+(?:alert|transaction|of)|\\bpurchase\\b|\\bpos\\b|sadad\\s+bill|paid\\s+to|sent\\s+to|transfer\\s+to|" +
            "صادره|\\bصادر\\b|شراء|نقاط\\s*بيع|خصم\\s*مبلغ|سداد\\s*فاتوره|سحب\\s*نقدي|قيد\\s*مدين)",
        RegexOption.IGNORE_CASE
    )
    private val atmRegex = Regex(
        "(atm\\s*withdrawal|cash\\s*withdrawal|سحب\\s*نقدي|صراف\\s*الي)",
        RegexOption.IGNORE_CASE
    )
    private val transferRegex = Regex(
        "(outgoing\\s+transfer|outward\\s+transfer|internal\\s+transfer|own\\s+account\\s+transfer|between\\s+(?:your\\s+)?accounts|transfer\\s+to|money\\s+sent|sent\\s+to|sarie\\s+transfer|local\\s+transfer|international\\s+transfer|credit\\s*card\\s*payment|card\\s*settlement|alrajhi\\s*capital|snb\\s*capital|derayah|" +
            "صادره|\\bصادر\\b|بين\\s*حساباتك|بين\\s*حساباتي|بين\\s*الحسابات|حواله\\s*بين|تحويل\\s*(?:داخلي|صادر|محلي|سريع|دولي|الي|بين\\s*الحسابات)|حواله\\s*(?:محليه|داخليه|دوليه|سريعه|فوريه)\\s*(?!وارده)|حواله\\s*الي|شحن\\s*محفظه|" +
            "سداد\\s*(?:ال)?بطاقه|دفع\\s*(?:ال)?بطاقه|الراجحي\\s*الماليه|الاهلي\\s*كابيتال|درايه|حساب\\s*الادخار|محفظه\\s*استثماريه)",
        RegexOption.IGNORE_CASE
    )

    private val categoryKeywords: Map<SpendingCategory, List<String>> = mapOf(
        SpendingCategory.SUBSCRIPTIONS to listOf(
            "netflix", "نتفلكس", "shahid", "شاهد", "spotify", "سبوتيفاي", "apple.com/bill",
            "apple com bill", "apple.com", "itunes", "icloud", "google one", "google *", "google play",
            "youtube", "يوتيوب", "openai", "chatgpt", "claude", "anthropic", "cursor", "github",
            "amazon prime", "prime video", "osn", "starzplay", "anghami", "انغامي",
            "stc tv", "fitness time", "وقت اللياقه", "puregym", "body masters", "بودي ماسترز",
            "gym", "fitness", "نادي", "لياقه", "جيم", "عضويه",
            "adobe", "microsoft 365", "microsoft*", "canva", "notion", "dropbox", "disney+",
            "crunchyroll", "snapchat", "telegram", "discord", "linkedin", "zoom", "subscription", "اشتراك"
        ),
        SpendingCategory.FOOD to listOf(
            // Coffee & Cafes (merged into Food & Coffee)
            "starbucks", "ستاربكس", "dunkin", "دانكن", "barns", "barn's", "بارنز",
            "half million", "halfmillion", "1/2m", "هاف مليون", "tim hortons", "timhortons",
            "تيم هورتنز", "costa", "كوستا", "caribou", "كاريبو", "dr cafe", "dr. cafe", "drcafe",
            "دكتور كيف", "camel step", "خطوه جمل", "elixir bunn", "اكسير البن",
            "over dose", "overdose", "اوفردوز", "brew92", "kayan", "كيان", "arabica", "ارابيكا",
            "black stamp", "black sip", "joffrey", "جوفريز", "address cafe", "عنوان القهوه",
            "cinnabon", "سينابون", "krispy kreme", "كرسبي كريم", "paul", "bateel", "بتيل",
            "coffee", "cafe", "roast", "roastery", "roasters", "espresso", "latte", "matcha",
            "barista", "bean", "beans", "brew", "bakery", "croissant", "tea", "karak", "boba",
            "قهوه", "كافيه", "كافي", "مقهي", "كوفي", "محمصه", "اسبريسو", "لاتيه",
            "ماتشا", "شاي", "شاهي", "كرك", "مخبز", "افران", "الحطب", "كرواسون",
            // Food, Restaurants & Delivery
            "albaik", "al-baik", "al baik", "البيك", "herfy", "هرفي", "kudu", "كودو",
            "shawarmer", "شاورمر", "hungerstation", "hunger station", "هنقرستيشن",
            "jahez", "جاهز", "toyou", "keeta", "كيتا", "the chefz", "chefz", "ذا شفز",
            "mcdonald", "mcd", "mcdo", "ماكدونالدز", "kfc", "كنتاكي",
            "domino", "دومينوز", "maestro", "مايسترو", "pizza", "بيتزا", "burger", "برجر",
            "hardee", "هارديز", "five guys", "فايف قايز", "raising cane", "shake shack", "شيك شاك",
            "talabat", "طلبات", "deliveroo", "subway", "صب واي", "popeyes", "بوبايز",
            "al tazaj", "tazaj", "الطازج", "romansiah", "alromansiah", "الرومانسيه",
            "mama noura", "ماما نوره", "jan burger", "جان برجر", "shawaya", "شوايه", "الشوايه",
            "saadeddin", "سعد الدين", "سعدالدين", "patchi", "باتشي", "ani & dani", "اني وداني",
            "chilis", "chili's", "applebee", "p.f. chang", "texas roadhouse", "amo hamza", "عمو حمزه",
            "firegrill", "shrimpy", "buffalo", "بافلو", "baskin", "باسكن",
            "restaurant", "kitchen", "grill", "shawarma", "broast", "broasted",
            "mandi", "kabsa", "bukhari", "madghout", "falafel", "foul", "buffet", "cafeteria",
            "catering", "food", "dine", "dining", "bistro", "lounge", "steak", "sushi",
            "taco", "donut", "sweet", "sweets", "chocolate", "pastry", "juice", "ice cream", "gelato",
            "مطعم", "مطاعم", "شاورما", "بروستد", "مندي", "بخاري", "مضغوط", "مظبي", "حنيذ",
            "كبسه", "مطبخ", "كباب", "مشويات", "فوال", "فول", "فلافل", "طعميه", "تميس",
            "بوفيه", "كفتيريا", "كافتيريا", "معجنات", "فطائر", "فطاير", "مخبوزات", "حلويات",
            "كيك", "شوكولاته", "ايسكريم", "عصائر", "عصير", "سندوتش", "ساندوتش", "وجبات",
            "ماكولات", "دجاج", "سمك", "اسماك", "سوشي", "كنافه", "بقلاوه", "دونات", "وافل", "كريب"
        ),
        SpendingCategory.GROCERIES to listOf(
            "panda", "hyperpanda", "بنده", "هايبر بنده", "tamimi", "التميمي", "danube", "الدانوب",
            "othaim", "العثيم", "lulu", "لولو", "carrefour", "كارفور", "bindawood", "بن داود",
            "manuel", "مانويل", "farm superstore", "اسواق المزرعه", "المزرعه",
            "nesto", "نستو", "ninja", "نينجا", "nana", "نعناع", "sadhan", "السدحان",
            "alraya", "الرايه", "spar", "spinneys", "naqi", "نقي", "berain", "بيرين",
            "nova water", "نوفا", "arwa", "اروي", "hana water",
            "supermarket", "hypermarket", "minimarket", "mini market", "mart", "grocery", "groceries",
            "market", "baqala", "bakala", "tamwinat", "fresh", "produce", "butcher", "meat", "dates",
            "تموينات", "بقاله", "اسواق", "سوبرماركت", "سوبر ماركت", "هايبرماركت", "هايبر",
            "ميني ماركت", "مواد غذائيه", "غذائيه", "خضار", "فواكه", "فاكهه", "ملحمه", "لحوم",
            "تمور", "عسل", "البان", "مخابز", "ثلاجه"
        ),
        SpendingCategory.HOUSING to listOf(
            "ejar", "ايجار", "rent", "housing", "real estate", "property", "apartment", "villa",
            "ikea", "ايكيا", "abyat", "ابيات", "saco", "ساكو", "home box", "هوم بوكس",
            "home centre", "هوم سنتر", "al saif", "السيف غاليري", "السيف", "furniture", "decor",
            "سكن", "عقار", "عقارات", "شقه", "فيلا", "اثاث", "مفروشات", "ديكور",
            "مواعين", "اواني", "سباكه", "دهانات", "مقاولات", "صيانه منزل"
        ),
        SpendingCategory.ENTERTAINMENT to listOf(
            "saudia", "الخطوط السعوديه", "flynas", "طيران ناس", "flyadeal", "طيران اديل",
            "qatar airways", "emirates", "etihad", "almosafer", "المسافر", "booking.com", "booking",
            "agoda", "airbnb", "expedia", "airline", "airways", "flight", "hotel", "hotels", "resort", "travel",
            "vox", "vox cinemas", "muvi", "amc", "cinema", "سينما", "boulevard", "بوليفارد",
            "webook", "ويبوك", "ticket", "tickets", "تذاكر", "ملاهي", "ترفيه", "سفر", "سياحه",
            "فندق", "فنادق", "منتجع", "شاليه", "استراحه", "حجز", "طيران",
            "playstation", "psn", "xbox", "steam", "nintendo", "epic games", "roblox", "riot",
            "bowling", "بولينج", "padel", "بادل", "ملعب", "العاب"
        ),
        SpendingCategory.FUEL to listOf(
            "sasco", "ساسكو", "aldrees", "al drees", "الدريس", "aramco", "ارامكو",
            "petromin", "بترومين", "adnoc", "ادنوك", "enoc", "emarat", "naft", "نفط",
            "tashilat", "التسهيلات", "sahl", "سهل",
            "uber", "اوبر", "careem", "كريم", "jeeny", "جيني", "bolt", "بولت", "saptco", "سابتكو",
            "sar railway", "قطار", "riyadh metro", "مترو الرياض", "parking", "مواقف", "mawaqif",
            "key car", "theeb", "ذيب", "lumi", "لومي", "budget rent", "hertz", "avis", "sixt",
            "fuel", "petrol", "station", "gas", "oil", "tire", "tires", "auto", "car wash",
            "garage", "workshop", "motor", "motors", "taxi",
            "بنزين", "ديزل", "محطه", "محطات", "وقود", "غسيل سيارات", "مغسله سيارات", "بنشر",
            "اطارات", "كفرات", "زيت", "زيوت", "قطع غيار", "صيانه سيارات", "ورشه", "سيارات", "تاكسي", "اجره"
        ),
        SpendingCategory.HEALTH to listOf(
            "nahdi", "النهدي", "aldawaa", "al dawaa", "الدواء", "whites", "وايتس",
            "boots", "بوتس", "al habib", "habib", "سليمان الحبيب", "الحبيب", "mouwasat",
            "المواساه", "dallah", "دله", "kingdom hospital", "المملكه", "care hospital", "رعايه",
            "saudi german", "السعودي الالماني", "fakeeh", "فقيه", "tadawi", "تداوي",
            "bupa", "بوبا", "tawuniya", "التعاونيه", "medgulf", "ميدغلف", "alborg", "البرج",
            "takaful", "تكافل", "malath", "ملاذ", "magrabi", "مغربي", "almujtamaa", "المجتمع",
            "kunooz", "كنوز", "ghayah", "غايه", "adam pharmacy",
            "pharmacy", "pharm", "hospital", "hosp", "clinic", "medical", "medic", "dental",
            "dentist", "doctor", "lab", "optics", "optical", "health", "therapy",
            "صيدليه", "صيدليات", "دواء", "مستشفي", "مستوصف", "مجمع طبي", "مركز طبي",
            "عياده", "عيادات", "اسنان", "بصريات", "مختبر", "مختبرات", "اشعه", "تحاليل", "طبي", "طبيب"
        ),
        SpendingCategory.BILLS to listOf(
            "sec", "saudi electricity", "الشركه السعوديه للكهرباء", "الكهرباء", "كهرباء",
            "nwc", "national water", "المياه الوطنيه", "مياه", "stc postpaid", "stc bill",
            "stc fiber", "stc", "اس تي سي", "الاتصالات السعوديه", "mobily", "موبايلي", "zain", "زين",
            "salam", "سلام", "virgin mobile", "jawwy", "جوي", "lebara", "ليبارا",
            "sadad", "سداد", "gosi", "التامينات", "absher", "ابشر",
            "muroor", "المرور", "efaa", "ايفاء", "balady", "بلدي", "qiwa", "قوي", "najm", "نجم",
            "tameeni", "تاميني", "bcare", "بي كير", "najiz", "ناجز", "muqeem", "مقيم",
            "ministry", "municipality", "gov", "tuition", "school", "university",
            "وزاره", "امانه", "بلديه", "مخالفات", "مخالفه", "جوازات", "الزكاه", "ضريبه",
            "تامين", "رسوم", "حكوميه", "مدرسه", "جامعه", "روضه", "حضانه", "تعليم", "معهد",
            "فاتوره", "فواتير", "مفوتر", "electricity", "water bill", "internet", "fiber", "الياف"
        ),
        SpendingCategory.SHOPPING to listOf(
            "amazon", "امازون", "noon", "نون", "extra", "اكسترا", "tamara", "تمارا",
            "tabby", "تابي", "mispay", "madfu", "jarir", "جرير", "shein", "شي ان",
            "namshi", "نمشي", "nice one", "niceone", "نايس ون", "zara", "زارا", "h&m",
            "centrepoint", "سنتربوينت", "max fashion", "city max", "سيتي ماكس", "ماكس",
            "apple store", "sephora", "سيفورا", "nike", "adidas", "skechers", "crocs", "foot locker",
            "sun & sand", "decathlon", "trendyol", "ترينديول", "temu", "تيمو", "aliexpress",
            "ounass", "اناس", "farfetch", "redtag", "red tag", "رد تاغ", "lc waikiki",
            "mango", "bershka", "pull&bear", "splash", "daiso", "miniso", "bath & body",
            "arabian oud", "العربيه للعود", "عبدالصمد القرشي", "الماجد للعود", "ابراهيم القرشي",
            "دخون", "الرصاصي", "اجمل", "الرميزان", "لازوردي", "الهرم", "الشامل",
            "عالم التوفير", "التوفير", "تخفيضات",
            "store", "mall", "shop", "boutique", "gallery", "plaza", "outlet", "fashion", "cloth",
            "wear", "shoes", "perfume", "oud", "watch", "jewelry", "gold", "gift", "flower",
            "toys", "toy", "tech", "mobile", "electronics", "computer", "hardware",
            "laundry", "barber", "salon", "spa", "beauty", "cosmetics", "book", "stationery", "sport", "sports",
            "متجر", "مول", "سوق", "معرض", "مكتبه", "قرطاسيه", "ملابس", "ازياء", "ثياب",
            "خياط", "خياطه", "احذيه", "شنط", "عطور", "عود", "بخور", "ساعات", "نظارات",
            "ذهب", "مجوهرات", "هدايا", "زهور", "ورد", "الكترونيات", "جوالات", "جوال",
            "كمبيوتر", "اجهزه", "مغسله", "دراي كلين", "حلاق", "حلاقه", "صالون", "تجميل", "عنايه", "للتجاره", "تجاره"
        ),
        SpendingCategory.TRANSFERS to listOf(
            "stcpay", "stc pay", "اس تي سي باي", "urpay", "يورباي", "barq", "برق",
            "tiqmo", "تيكمو", "mobily pay", "موبايلي باي", "alinmapay", "الانماء باي",
            "enjaz", "انجاز", "d360", "wallet", "محفظه", "شحن محفظه", "حواله", "تحويل"
        ),
        SpendingCategory.CASH to listOf(
            "atm", "cash withdrawal", "سحب نقدي", "صراف الي", "صراف", "withdrawal"
        )
    )

    private val categorizationOrder = listOf(
        SpendingCategory.SUBSCRIPTIONS,
        SpendingCategory.FOOD,
        SpendingCategory.GROCERIES,
        SpendingCategory.HOUSING,
        SpendingCategory.ENTERTAINMENT,
        SpendingCategory.FUEL,
        SpendingCategory.HEALTH,
        SpendingCategory.BILLS,
        SpendingCategory.SHOPPING,
        SpendingCategory.TRANSFERS,
        SpendingCategory.CASH
    )

    val knownSubscriptionKeywords = listOf(
        "netflix", "shahid", "spotify", "apple.com/bill", "icloud", "google one",
        "youtube", "openai", "chatgpt", "claude", "anthropic", "amazon prime",
        "osn", "anghami", "stc tv", "fitness time", "puregym", "adobe",
        "microsoft 365", "canva", "notion", "disney+",
        "stc postpaid", "stc fiber", "mobily", "zain", "salam", "jawwy",
        "نتفلكس", "شاهد", "سبوتيفاي", "وقت اللياقه"
    )

    private val balanceClauseRegex = Regex(
        "(?:avl\\.?\\s*bal(?:ance)?|available\\s+balance|remaining\\s+balance|curr(?:ent)?\\s*bal(?:ance)?|balance|bal|الرصيد\\s*المتاح|الرصيد\\s*الحالي|الرصيد\\s*المتبقي|الرصيد|رصيد)\\s*[:\\-]?\\s*(?:SAR|SR|USD|AED|EUR|GBP|KWD|BHD|QAR|OMR|ريال|ر\\.س)?\\s*([\\d,]+(?:\\.\\d{1,3})?)\\s*(?:SAR|SR|USD|AED|EUR|GBP|KWD|BHD|QAR|OMR|ريال|ر\\.س)?",
        RegexOption.IGNORE_CASE
    )
    private val currencyTokenPattern = "(SAR|USD|AED|EUR|GBP|KWD|BHD|QAR|OMR|EGP|JOD|TRY|JPY|SR|ريال\\s*سعودي|ريال|ر\\.س\\.?|درهم|دولار|\\$|€|£)"
    private val amountBeforeRegex = Regex("$currencyTokenPattern\\s*([\\d,]+(?:\\.\\d{1,3})?)", RegexOption.IGNORE_CASE)
    private val amountAfterRegex = Regex("([\\d,]+(?:\\.\\d{1,3})?)\\s*$currencyTokenPattern", RegexOption.IGNORE_CASE)
    private val amountLabelRegex = Regex("(?:amount|مبلغ|المبلغ|بمبلغ|قيمه)\\s*[:\\-]?\\s*([\\d,]+(?:\\.\\d{1,3})?)", RegexOption.IGNORE_CASE)

    private val cardPatterns = listOf(
        Regex("عبر\\s*(\\d{4})\\b"),
        Regex("(?:card|بطاقه|البطاقه|by|account|حساب)\\s*(?:ending|no\\.?|number|تنتهي\\s*ب|رقم)?\\s*[:\\-]?\\s*[*xX•]*\\s*(\\d{4})\\b", RegexOption.IGNORE_CASE),
        Regex("(?:\\*{1,4}|x{2,4})(\\d{4})\\b", RegexOption.IGNORE_CASE),
        Regex("تنتهي\\s*ب\\s*(\\d{4})\\b"),
        Regex("(?:^|\\n)\\s*(?:ل|من)\\s*[:\\-]?\\s*(\\d{4})\\b")
    )

    private val isoDateRegex = Regex("\\b(20\\d{2})[-/](\\d{1,2})[-/](\\d{1,2})(?:[T\\s]+(\\d{1,2}):(\\d{2}))?")
    private val dmyDateRegex = Regex("\\b(\\d{1,2})[-/](\\d{1,2})[-/](20\\d{2})(?:[T\\s]+(\\d{1,2}):(\\d{2}))?")
    private val shortDateRegex = Regex("(?:(?:on|date|في|تاريخ|التاريخ)\\s*[:\\-]?\\s*|(?:^|\\n)\\s*)(\\d{1,2})[-/](\\d{1,2})[-/](\\d{2})(?:[T\\s]+(\\d{1,2}):(\\d{2}))?", RegexOption.IGNORE_CASE)
    private val dayMonYearRegex = Regex("\\b(\\d{1,2})\\s+(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*[\\s,]+(20\\d{2})", RegexOption.IGNORE_CASE)
    private val monDayYearRegex = Regex("\\b(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*\\s+(\\d{1,2})[\\s,]+(20\\d{2})", RegexOption.IGNORE_CASE)

    private val monthNameMap = mapOf(
        "jan" to 1, "feb" to 2, "mar" to 3, "apr" to 4, "may" to 5, "jun" to 6,
        "jul" to 7, "aug" to 8, "sep" to 9, "oct" to 10, "nov" to 11, "dec" to 12
    )

    private val labeledMerchantPatterns = listOf(
        Regex("(?:^|\\n|\\s)(?:الخدمة|الخدمه|service)\\s*[:\\-]\\s*([^\\n]+)", RegexOption.IGNORE_CASE),
        Regex("(?:^|\\n|\\s)(?:at|merchant|pos\\s+merchant|biller|beneficiary|store)\\s*[:\\-]\\s*([^\\n]+)", RegexOption.IGNORE_CASE),
        Regex("(?:^|\\n|\\s)(?:لدى|لدي|التاجر|المتجر|الجهة|الجهه|المفوتر|المستفيد)\\s*[:\\-]\\s*([^\\n]+)"),
        Regex("(?:^|\\n)\\s*(?:لدى|لدي|التاجر|المتجر|الجهة|الجهه|المفوتر|المستفيد)\\s+([^\\n]+)"),
        // Al Rajhi merchant line: "لـTamara" or "لـSTARBUCKS" (numeric "لـ1234" is filtered out by invalidCandidate)
        Regex("(?:^|\\n)\\s*لـ\\s*([^\\n]+)"),
        // Al Rajhi transfer sender line: "من;Employer" or "من9876;Recipient Name"
        Regex("(?:^|\\n)\\s*من\\s*\\d*\\s*;\\s*([^\\n]+)"),
        Regex("(?:^|\\n|\\s)(?:to|from|إلى|الى|من)\\s*[:\\-]\\s*([^\\n]+)", RegexOption.IGNORE_CASE)
    )

    private val inlineMerchantPatterns = listOf(
        Regex("\\b(?:at|@)\\s+([^\\n;,]+?)(?=\\s+(?:using|via|with|on\\b|card\\b|date\\b|for\\b|avl|bal)|[\\n;]|$)", RegexOption.IGNORE_CASE),
        Regex("(?:لدى|لدي|في\\s+متجر)\\s+([^\\n;,]+?)(?=\\s+(?:ببطاقة|ببطاقه|بطاقة|بطاقه|عبر|في\\s+\\d|بتاريخ|تاريخ|الرصيد)|[\\n;]|$)"),
        Regex("(?:paid|payment|bill\\s+payment|transfer|sent)\\s+(?:of\\s+)?(?:(?:SAR|USD|AED|EUR|GBP|ريال|ر\\.س)\\s*[\\d,.]+|[\\d,.]+\\s*(?:SAR|USD|AED|EUR|GBP|ريال|ر\\.س))?\\s*(?:to|إلى|الى)\\s+([^\\n;,]+?)(?=\\s+(?:on\\b|via|using|from|في\\s+\\d|بتاريخ|تاريخ)|[\\n;]|$)", RegexOption.IGNORE_CASE),
        Regex("(?:إلى|الى)\\s+([^\\n;,]+?)(?=\\s+(?:ببطاقة|ببطاقه|بطاقة|بطاقه|في\\s+\\d|بتاريخ|تاريخ|الرصيد|بمبلغ)|[\\n;]|$)"),
        Regex("(?:received|credit|credited|إيداع|ايداع|حوالة\\s*واردة|حواله\\s*وارده)[\\s\\S]{0,40}?(?:from|من)\\s+([^\\n;,]+?)(?=\\s+(?:on\\b|to\\b|في\\s+\\d|بتاريخ|تاريخ|الرصيد)|[\\n;]|$)", RegexOption.IGNORE_CASE)
    )

    private val merchantTrailTrimRegex = Regex(
        "\\s+(?:using|via|with|on\\s*[:\\d]|on\\s+card|card\\b|date\\b|avl\\b|bal\\b|balance\\b|ref\\b|amount\\b|ببطاقة|ببطاقه|بطاقة|بطاقه|في\\s*[:\\d]|في\\s+تاريخ|تاريخ|بتاريخ|الرصيد|من\\s+حساب|على\\s+بطاقة|علي\\s+بطاقه).*$",
        RegexOption.IGNORE_CASE
    )
    private val merchantCityTrimRegex = Regex("\\b(?:SAU|SA|RIYADH|JEDDAH|DAMMAM|KHOBAR|KSA)\\s*$", RegexOption.IGNORE_CASE)

    fun normalizeArabicDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                in '\u0660'..'\u0669' -> sb.append(('0'.code + (ch.code - '\u0660'.code)).toChar())
                in '\u06F0'..'\u06F9' -> sb.append(('0'.code + (ch.code - '\u06F0'.code)).toChar())
                '\u066B' -> sb.append('.')
                '\u066C' -> sb.append(',')
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    /**
     * Normalizes Arabic orthographic variations (أإآ->ا, ة->ه, ى->ي, strips tashkeel & tatweel)
     * plus Eastern Arabic numerals so matching works reliably across all Saudi bank templates.
     */
    fun normalizeForMatching(input: String): String {
        val digits = normalizeArabicDigits(input)
        val sb = StringBuilder(digits.length)
        for (ch in digits) {
            when (ch) {
                'أ', 'إ', 'آ', 'ٱ' -> sb.append('ا')
                'ة' -> sb.append('ه')
                'ى' -> sb.append('ي')
                'ـ' -> { /* strip tatweel */ }
                in '\u064B'..'\u065F', '\u0670' -> { /* strip tashkeel */ }
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun isBlockedNonBankSender(sender: String): Boolean {
        val cleaned = normalizeForMatching(sender).trim()
        if (cleaned.isEmpty()) return false
        // Known banks & digital wallets (e.g. stc pay, STC Bank, Mobily Pay) are NEVER blocked
        if (detectKnownBank("", cleaned) != null) return false
        val compact = cleaned.replace(Regex("[\\s\\-_]+"), "")
        return blockedNonBankSenderRegex.matches(cleaned) || blockedNonBankSenderRegex.matches(compact)
    }

    /**
     * Strict gate used when scanning the full Android SMS inbox or live SMS_RECEIVED broadcasts.
     * Prevents telecoms, utilities, bill reminders, declined swipes, and merchant confirmations
     * from creating duplicate or bogus spending entries.
     */
    fun looksLikeFinancialSms(body: String, sender: String = ""): Boolean {
        val norm = normalizeForMatching(body)
        if (norm.length < 10) return false

        // 1. Block known non-bank biller / telecom / utility / delivery senders
        if (isBlockedNonBankSender(sender)) return false

        // 2. Always reject OTPs, declined/failed attempts, bill reminders, and biller thank-you receipts
        if (otpRegex.containsMatchIn(norm) && !financialActionRegex.containsMatchIn(norm)) return false
        if (declinedOrFailedRegex.containsMatchIn(norm)) return false
        if (billReminderOrStatementRegex.containsMatchIn(norm)) return false

        val hasKnownBank = detectKnownBank(norm, sender) != null
        // Reject biller confirmation messages ("Thank you for your payment", "تم سداد فاتورتك")
        // unless the sender itself is explicitly a known bank/wallet
        if (billerConfirmationRegex.containsMatchIn(norm) && !hasKnownBank) return false
        if (billerConfirmationRegex.containsMatchIn(norm) && !bankOriginMarkerRegex.containsMatchIn(norm)) return false

        val hasCurrency = amountBeforeRegex.containsMatchIn(norm) ||
            amountAfterRegex.containsMatchIn(norm) ||
            amountLabelRegex.containsMatchIn(norm)
        if (!hasCurrency) return false

        // 3. Require either a recognized bank/wallet OR explicit bank-card/account markers
        val hasAction = financialActionRegex.containsMatchIn(norm)
        val hasBankMarker = bankOriginMarkerRegex.containsMatchIn(norm)
        return (hasKnownBank && (hasAction || hasBankMarker)) || (hasBankMarker && hasAction)
    }

    fun containsCurrencyAmount(body: String): Boolean {
        val norm = normalizeForMatching(body)
        return amountBeforeRegex.containsMatchIn(norm) ||
            amountAfterRegex.containsMatchIn(norm) ||
            amountLabelRegex.containsMatchIn(norm)
    }

    fun detectKnownBankName(sender: String, body: String = ""): String? {
        return detectKnownBank(normalizeForMatching(body), sender)
    }

    fun parseSingleSms(
        rawBody: String,
        sender: String = "",
        smsTimestampMillis: Long? = null,
        smsId: Long? = null,
        customRules: List<MerchantRule> = emptyList(),
        requireFinancialContext: Boolean = false,
        trustedSender: Boolean = false
    ): BankTransaction? {
        val text = rawBody.trim()
        if (text.length < 6) return null

        val norm = normalizeForMatching(text)
        if (otpRegex.containsMatchIn(norm)) return null
        if (declinedOrFailedRegex.containsMatchIn(norm)) return null
        if (billReminderOrStatementRegex.containsMatchIn(norm)) return null

        if (requireFinancialContext) {
            if (trustedSender) {
                // User explicitly chose this SMS provider: still require a currency amount + action/marker
                // so promotional messages from the bank (e.g. "Win SAR 10,000!") aren't counted as spend.
                val hasCurrency = containsCurrencyAmount(norm)
                val hasSignal = financialActionRegex.containsMatchIn(norm) || bankOriginMarkerRegex.containsMatchIn(norm)
                if (!hasCurrency || !hasSignal) return null
            } else if (!looksLikeFinancialSms(text, sender)) {
                return null
            }
        }

        val amountInfo = extractAmounts(norm)
        if (amountInfo.amountSar == null || amountInfo.amountSar <= 0.0) return null

        val bank = detectBank(norm, sender)
        val detectedType = detectType(norm)
        val card = extractCard(norm)
        val timestampMillis = extractTimestampMillis(norm, smsTimestampMillis)
        val merchant = extractMerchant(normalizeArabicDigits(text), detectedType)
        val matchedRule = findMatchingRule(merchant, norm, customRules)
        val isRefund = refundRegex.containsMatchIn(norm)
        val type = when {
            matchedRule?.category == SpendingCategory.INCOME -> TransactionType.INCOME
            matchedRule?.category == SpendingCategory.TRANSFERS -> TransactionType.TRANSFER
            matchedRule != null && !isRefund -> TransactionType.EXPENSE
            else -> detectedType
        }
        val category = when {
            isRefund && matchedRule?.category != SpendingCategory.INCOME && matchedRule?.category != SpendingCategory.TRANSFERS -> SpendingCategory.INCOME
            matchedRule != null -> matchedRule.category
            else -> categorize(merchant, norm, type, emptyList())
        }

        val tx = BankTransaction(
            fingerprint = "",
            smsId = smsId,
            timestampMillis = timestampMillis,
            amountSar = amountInfo.amountSar,
            originalAmount = amountInfo.originalAmount ?: amountInfo.amountSar,
            currency = amountInfo.currency,
            type = type,
            merchant = merchant,
            category = category,
            bank = bank,
            cardLast4 = card,
            balanceSar = amountInfo.balanceSar,
            rawSms = text,
            sender = sender
        )
        return tx.copy(fingerprint = computeFingerprint(tx))
    }

    fun parseBulkText(
        rawInput: String,
        customRules: List<MerchantRule> = emptyList()
    ): List<BankTransaction> {
        val blocks = splitBulkMessages(rawInput)
        return blocks.mapNotNull { block ->
            parseSingleSms(rawBody = block, customRules = customRules, requireFinancialContext = false)
        }
    }

    fun splitBulkMessages(rawInput: String): List<String> {
        val cleaned = rawInput.replace("\r\n", "\n").trim()
        if (cleaned.isEmpty()) return emptyList()

        val roughBlocks = cleaned.split(Regex("\\n\\s*(?:---+|\\*\\*\\*+|===+)\\s*\\n|\\n{2,}"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val result = mutableListOf<String>()
        for (block in roughBlocks) {
            val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
            if (lines.size > 1) {
                val linesWithAmount = lines.count { line ->
                    val n = normalizeForMatching(line)
                    amountBeforeRegex.containsMatchIn(n) || amountAfterRegex.containsMatchIn(n)
                }
                if (linesWithAmount >= 2 && linesWithAmount >= (lines.size * 0.6).toInt()) {
                    result.addAll(lines)
                    continue
                }
            }
            result.add(block)
        }
        return result
    }

    private fun detectKnownBank(normalizedText: String, sender: String): String? {
        val normSender = normalizeForMatching(sender)
        // Check sender first (more reliable than body, which might mention STC as biller inside an Al Rajhi SMS!)
        if (normSender.isNotBlank()) {
            for (bank in knownBanks) {
                if (bank.patterns.any { it.containsMatchIn(normSender) }) {
                    return bank.name
                }
            }
        }
        if (normalizedText.isNotBlank()) {
            for (bank in knownBanks) {
                if (bank.patterns.any { it.containsMatchIn(normalizedText) }) {
                    return bank.name
                }
            }
        }
        return null
    }

    fun detectBank(normalizedText: String, sender: String = ""): String {
        detectKnownBank(normalizedText, sender)?.let { return it }
        val trimmedSender = sender.trim()
        if (trimmedSender.length in 2..28 && !trimmedSender.all { it.isDigit() || it == '+' || it == ' ' }) {
            return trimmedSender
        }
        val firstLine = normalizedText.lineSequence().firstOrNull()?.trim().orEmpty()
        val prefix = Regex("^([A-Za-z\\u0600-\\u06FF0-9\\s]{2,22}):\\s+").find(firstLine)?.groupValues?.get(1)?.trim()
        val nonBankWords = Regex("^(pos|online|purchase|amount|at|on|by|card|date|merchant|شراء|مبلغ|المبلغ|بطاقه|لدي|في|التاريخ|التاجر|حواله|سداد|ايداع)$", RegexOption.IGNORE_CASE)
        if (!prefix.isNullOrBlank() && !nonBankWords.matches(prefix)) {
            return prefix
        }
        return "Bank Alert"
    }

    fun detectType(text: String): TransactionType {
        val norm = normalizeForMatching(text)

        // 0. Transfers between user's own accounts (BOTH "حوالة واردة بين حساباتك" and "حوالة صادرة بين حساباتك")
        //    are ALWAYS internal transfers — NEVER new Income!
        if (ownAccountTransferRegex.containsMatchIn(norm)) return TransactionType.TRANSFER

        // 1. Salary / Payroll is ALWAYS Income
        if (salaryRegex.containsMatchIn(norm)) return TransactionType.INCOME

        // 2. Refunds / Reversals / Cashback are ALWAYS Income
        if (refundRegex.containsMatchIn(norm)) return TransactionType.INCOME

        // 3. Credits / Deposits / Incoming transfers (strip "credit card" first so CC purchases stay EXPENSE)
        val withoutCreditCard = creditCardPhraseRegex.replace(norm, " ")
        if (incomeRegex.containsMatchIn(withoutCreditCard) && !explicitOutflowGuardRegex.containsMatchIn(withoutCreditCard)) {
            return TransactionType.INCOME
        }

        // 4. ATM Cash Withdrawal
        if (atmRegex.containsMatchIn(norm)) return TransactionType.EXPENSE

        // 5. Outgoing Transfer
        if (transferRegex.containsMatchIn(norm)) return TransactionType.TRANSFER

        return TransactionType.EXPENSE
    }

    data class AmountResult(
        val amountSar: Double?,
        val originalAmount: Double?,
        val currency: String,
        val balanceSar: Double?
    )

    private data class FoundAmount(val amount: Double, val currency: String, val index: Int)

    fun extractAmounts(normalizedText: String): AmountResult {
        val balanceMatch = balanceClauseRegex.find(normalizedText)
        val balanceSar = balanceMatch?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull()?.let { round2(it) }
        val withoutBalance = balanceClauseRegex.replace(normalizedText, " ")

        val found = mutableListOf<FoundAmount>()
        for (m in amountBeforeRegex.findAll(withoutBalance)) {
            val value = m.groupValues[2].replace(",", "").toDoubleOrNull()
            if (value != null && value > 0.0 && value < 50_000_000.0) {
                found.add(FoundAmount(value, mapCurrencyToken(m.groupValues[1]), m.range.first))
            }
        }
        for (m in amountAfterRegex.findAll(withoutBalance)) {
            val value = m.groupValues[1].replace(",", "").toDoubleOrNull()
            if (value != null && value > 0.0 && value < 50_000_000.0) {
                found.add(FoundAmount(value, mapCurrencyToken(m.groupValues[2]), m.range.first))
            }
        }
        if (found.isEmpty()) {
            val lbl = amountLabelRegex.find(withoutBalance)
            val value = lbl?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull()
            if (value != null && value > 0.0) {
                found.add(FoundAmount(value, "SAR", lbl.range.first))
            }
        }

        if (found.isEmpty()) {
            return AmountResult(null, null, "SAR", balanceSar)
        }

        val sarMatch = found.firstOrNull { it.currency == "SAR" }
        val foreignMatch = found.firstOrNull { it.currency != "SAR" }
        if (sarMatch != null && foreignMatch != null) {
            return AmountResult(
                amountSar = round2(sarMatch.amount),
                originalAmount = round2(foreignMatch.amount),
                currency = foreignMatch.currency,
                balanceSar = balanceSar
            )
        }

        val chosen = found.minBy { it.index }
        val rate = currencyRatesToSar[chosen.currency] ?: 1.0
        return AmountResult(
            amountSar = round2(chosen.amount * rate),
            originalAmount = round2(chosen.amount),
            currency = chosen.currency,
            balanceSar = balanceSar
        )
    }

    private fun mapCurrencyToken(token: String): String {
        val t = token.trim().uppercase()
        return when {
            t == "SR" || t.contains("ريال") || t.startsWith("ر.س") -> "SAR"
            t == "درهم" -> "AED"
            t == "دولار" || t == "$" -> "USD"
            t == "€" -> "EUR"
            t == "£" -> "GBP"
            currencyRatesToSar.containsKey(t) -> t
            else -> "SAR"
        }
    }

    fun extractCard(normalizedText: String): String? {
        for (pattern in cardPatterns) {
            val m = pattern.find(normalizedText)
            if (m != null) return m.groupValues[1]
        }
        return null
    }

    fun extractTimestampMillis(normalizedText: String, fallbackMillis: Long? = null): Long {
        if (fallbackMillis != null && fallbackMillis > 1_262_304_000_000L) {
            return fallbackMillis
        }

        val zone = ZoneId.systemDefault()
        val maxValidYear = LocalDateTime.now(zone).year
        val maxValidShortYear = maxValidYear - 2000

        isoDateRegex.find(normalizedText)?.let { m ->
            val yr = m.groupValues[1].toInt()
            if (yr in 2015..maxValidYear) {
                return toEpochMillis(
                    year = yr,
                    month = m.groupValues[2].toInt(),
                    day = m.groupValues[3].toInt(),
                    hour = m.groupValues[4].toIntOrNull() ?: 12,
                    minute = m.groupValues[5].toIntOrNull() ?: 0,
                    zone = zone
                )
            }
        }

        dmyDateRegex.find(normalizedText)?.let { m ->
            val yr = m.groupValues[3].toInt()
            if (yr in 2015..maxValidYear) {
                val a = m.groupValues[1].toInt()
                val b = m.groupValues[2].toInt()
                val day = if (b > 12) b else a
                val month = if (b > 12) a else b
                return toEpochMillis(
                    year = yr,
                    month = month,
                    day = day,
                    hour = m.groupValues[4].toIntOrNull() ?: 12,
                    minute = m.groupValues[5].toIntOrNull() ?: 0,
                    zone = zone
                )
            }
        }

        shortDateRegex.find(normalizedText)?.let { m ->
            val a = m.groupValues[1].toInt()
            val b = m.groupValues[2].toInt()
            val c = m.groupValues[3].toInt()
            val hour = m.groupValues[4].toIntOrNull() ?: 12
            val minute = m.groupValues[5].toIntOrNull() ?: 0
            if (c in 15..maxValidShortYear && b in 1..12 && a in 1..31) {
                return toEpochMillis(2000 + c, b, a, hour, minute, zone)
            }
            if (a in 15..maxValidShortYear && b in 1..12 && c in 1..31) {
                return toEpochMillis(2000 + a, b, c, hour, minute, zone)
            }
        }

        dayMonYearRegex.find(normalizedText)?.let { m ->
            val yr = m.groupValues[3].toInt()
            if (yr in 2015..maxValidYear) {
                val mon = monthNameMap[m.groupValues[2].lowercase().take(3)] ?: 1
                return toEpochMillis(yr, mon, m.groupValues[1].toInt(), 12, 0, zone)
            }
        }

        monDayYearRegex.find(normalizedText)?.let { m ->
            val yr = m.groupValues[3].toInt()
            if (yr in 2015..maxValidYear) {
                val mon = monthNameMap[m.groupValues[1].lowercase().take(3)] ?: 1
                return toEpochMillis(yr, mon, m.groupValues[2].toInt(), 12, 0, zone)
            }
        }

        return System.currentTimeMillis()
    }

    private fun toEpochMillis(year: Int, month: Int, day: Int, hour: Int, minute: Int, zone: ZoneId): Long {
        val safeMonth = month.coerceIn(1, 12)
        val safeDay = day.coerceIn(1, 28)
        val actualDay = runCatching {
            LocalDateTime.of(year, safeMonth, day.coerceIn(1, 31), hour.coerceIn(0, 23), minute.coerceIn(0, 59))
        }.getOrElse {
            LocalDateTime.of(year, safeMonth, safeDay, hour.coerceIn(0, 23), minute.coerceIn(0, 59))
        }
        return actualDay.atZone(zone).toInstant().toEpochMilli()
    }

    private fun cleanMerchant(raw: String): String {
        var s = raw
            .replace(Regex("\\s+"), " ")
            .replace(Regex("^[\\s:\\-–—]+|[\\s:\\-–—.,;]+$"), "")
            .replace(merchantTrailTrimRegex, "")
            .replace(merchantCityTrimRegex, "")
            .trim()
        if (s.length > 48) s = s.take(48).trim()
        return s
    }

    fun extractMerchant(textWithLatinDigits: String, type: TransactionType): String {
        val invalidExact = Regex("^(?:account|حساب|حسابك|card|بطاقة|بطاقه|\\*+\\d+|\\d{2,10})$", RegexOption.IGNORE_CASE)
        val invalidPrefix = Regex("^(?:account|حساب|حسابك|card|بطاقة|بطاقه|\\*+\\d+)", RegexOption.IGNORE_CASE)

        for (pattern in labeledMerchantPatterns) {
            for (m in pattern.findAll(textWithLatinDigits)) {
                val cleaned = cleanMerchant(m.groupValues[1])
                if (cleaned.length >= 2 && !invalidExact.matches(cleaned) && !invalidPrefix.containsMatchIn(cleaned)) {
                    return cleaned
                }
            }
        }

        for (pattern in inlineMerchantPatterns) {
            for (m in pattern.findAll(textWithLatinDigits)) {
                val cleaned = cleanMerchant(m.groupValues[1])
                if (cleaned.length >= 2 && !invalidExact.matches(cleaned) && !invalidPrefix.containsMatchIn(cleaned)) {
                    return cleaned
                }
            }
        }

        val norm = normalizeForMatching(textWithLatinDigits)
        val isBetweenOwnAccounts = Regex("(بين\\s*حساباتك|بين\\s*حساباتي|بين\\s*الحسابات|between\\s+(?:your\\s+)?accounts|own\\s+account)", RegexOption.IGNORE_CASE)
            .containsMatchIn(norm)
        if (isBetweenOwnAccounts) {
            val fromAcct = Regex("(?:من|from)\\s*[:\\-]?\\s*[*xX]*(\\d{4})\\b", RegexOption.IGNORE_CASE).find(norm)?.groupValues?.get(1)
            val toAcct = Regex("(?:الي|ل|to)\\s*[:\\-]?\\s*[*xX]*(\\d{4})\\b", RegexOption.IGNORE_CASE).find(norm)?.groupValues?.get(1)
            return when {
                fromAcct != null && toAcct != null -> "Own Transfer (••$fromAcct → ••$toAcct)"
                toAcct != null -> "Own Transfer (→ ••$toAcct)"
                else -> "Own Account Transfer"
            }
        }

        return when {
            Regex("(atm|سحب\\s*نقدي|صراف)", RegexOption.IGNORE_CASE).containsMatchIn(norm) -> "ATM Cash Withdrawal"
            salaryRegex.containsMatchIn(norm) -> "Salary Deposit"
            type == TransactionType.TRANSFER -> "Bank Transfer"
            type == TransactionType.INCOME -> "Incoming Deposit"
            else -> "Unknown Merchant"
        }
    }

    fun isRecognizedBank(bankName: String): Boolean =
        knownBanks.any { it.name.equals(bankName, ignoreCase = true) }

    private fun matchesKeyword(text: String, keyword: String): Boolean {
        val kw = keyword.trim()
        if (kw.isEmpty()) return false
        // Longer keywords or multi-word phrases can safely use substring match (supports Arabic prefixes like بـ/لـ/الـ)
        if (kw.length >= 5 || kw.contains(' ')) {
            return text.contains(kw)
        }
        // Short keywords (<= 4 chars, e.g. "طبي", "tea", "spa", "lab", "gas", "stc", "sec", "vox")
        // MUST respect word boundaries so "التطبيق" never matches "طبي" and "steam" never matches "tea".
        var start = text.indexOf(kw)
        while (start >= 0) {
            val end = start + kw.length
            val leftOk = when {
                start == 0 -> true
                !text[start - 1].isLetterOrDigit() -> true
                // Allow Arabic definite article "ال" immediately before an Arabic keyword (e.g. "الطبي")
                start >= 2 && text[start - 2] == 'ا' && text[start - 1] == 'ل' &&
                    (start == 2 || !text[start - 3].isLetterOrDigit()) -> true
                else -> false
            }
            val rightOk = end >= text.length || !text[end].isLetterOrDigit()
            if (leftOk && rightOk) return true
            start = text.indexOf(kw, start + 1)
        }
        return false
    }

    fun isRefundSms(rawText: String): Boolean = refundRegex.containsMatchIn(normalizeForMatching(rawText))

    fun isOtpSms(rawText: String): Boolean = otpRegex.containsMatchIn(normalizeForMatching(rawText))

    fun isOwnAccountTransferSms(rawText: String): Boolean =
        ownAccountTransferRegex.containsMatchIn(normalizeForMatching(rawText))

    private val internalOwnMoveRegex = Regex(
        "(between\\s+(?:your\\s+)?accounts|own\\s+account\\s+transfer|credit\\s*card\\s*payment|card\\s*settlement|alrajhi\\s*capital|snb\\s*capital|derayah|" +
            "بين\\s*حساباتك|بين\\s*حساباتي|بين\\s*الحسابات|حواله\\s*(?:وارده\\s*|صادره\\s*)?بين\\s*حساب|" +
            "سداد\\s*(?:ال)?بطاقه|دفع\\s*(?:ال)?بطاقه|الراجحي\\s*الماليه|الاهلي\\s*كابيتال|درايه|حساب\\s*الادخار|محفظه\\s*استثماريه)",
        RegexOption.IGNORE_CASE
    )

    /**
     * True when a TRANSFER is strictly an internal move between the user's own accounts/cards/investments
     * (never a real deduction or outgoing payment to another person).
     */
    fun isInternalOwnAccountTransfer(tx: BankTransaction): Boolean {
        if (tx.type != TransactionType.TRANSFER) return false
        if (internalOwnMoveRegex.containsMatchIn(normalizeForMatching(tx.rawSms))) return true
        val mLower = normalizeForMatching(tx.merchant).lowercase()
        return mLower.startsWith("own transfer") ||
            mLower.contains("own account") ||
            mLower.contains("بين حساباتك") ||
            mLower.contains("بين حساباتي") ||
            mLower.contains("بين الحسابات") ||
            mLower.contains("حسابي")
    }

    /**
     * True when an incoming transfer SMS was manually classified as TRANSFER (e.g. a friend repaying money
     * or transfer from another bank) so it is excluded from Income AND must NOT display as a "-" deduction.
     */
    fun isIncomingNonIncomeTransfer(tx: BankTransaction): Boolean {
        if (tx.type != TransactionType.TRANSFER || isInternalOwnAccountTransfer(tx)) return false
        val norm = normalizeForMatching(tx.rawSms)
        val withoutCc = creditCardPhraseRegex.replace(norm, " ")
        return incomeRegex.containsMatchIn(withoutCc) && !explicitOutflowGuardRegex.containsMatchIn(withoutCc)
    }

    /**
     * True ONLY for real outgoing transfers sent to other people/external recipients.
     */
    fun isExternalOutgoingTransfer(tx: BankTransaction): Boolean =
        tx.type == TransactionType.TRANSFER &&
            !isInternalOwnAccountTransfer(tx) &&
            !isIncomingNonIncomeTransfer(tx)

    private val genericTransferLabelRegex = Regex(
        "^(?:تحويل\\s*(?:داخلي|محلي|سريع|دولي|فوري)(?:\\s*[-–—]\\s*(?:التطبيق|المباشر|الافراد|الجوال))?|" +
            "حواله\\s*(?:داخليه|محليه|سريعه|دوليه|بين\\s*حساباتك|وارده|صادره).*|" +
            "internal\\s+transfer.*|local\\s+transfer.*|bank\\s+transfer|own\\s+(?:account\\s+)?transfer.*)$",
        RegexOption.IGNORE_CASE
    )

    fun isGenericTransferOrMerchant(name: String): Boolean {
        if (isGenericMerchantName(name)) return true
        val norm = normalizeForMatching(name).trim().lowercase()
        return genericTransferLabelRegex.matches(norm)
    }

    /**
     * Ranks two duplicate transactions so deduplication always keeps the richest, most informative record
     * (e.g., preserves manual edits, keeps "1234;Recipient Name ••9876" over "تحويل داخلي - التطبيق",
     * and prefers recognized bank alerts over third-party biller SMS).
     */
    fun transactionRichnessScore(tx: BankTransaction): Int {
        var score = 0
        if (tx.isManualCategory) score += 100
        if (!isGenericTransferOrMerchant(tx.merchant)) score += 40
        if (isRecognizedBank(tx.bank)) score += 20
        if (!tx.cardLast4.isNullOrBlank()) score += 10
        if (tx.balanceSar != null) score += 5
        if (tx.note.isNotBlank()) score += 5
        // For paired own-account transfers ("حوالة صادرة بين حساباتك" + "حوالة واردة بين حساباتك"), prefer outgoing leg
        if (isOwnAccountTransferSms(tx.rawSms) && normalizeForMatching(tx.rawSms).contains("صادره")) score += 2
        return score
    }

    /**
     * Detects duplicate bank SMS for the same transaction:
     * 1. Exact fingerprint match
     * 2. Same-bank / same-sender tight window (<= 3 minutes) with identical amount:
     *    - Paired own-account transfers ("حوالة واردة بين حساباتك" + "حوالة صادرة بين حساباتك")
     *    - Identical merchant/recipient name (any type: Expense, Income, or Transfer)
     *    - Paired bank transfer alerts where at least one uses a generic channel label (e.g. "تحويل داخلي - التطبيق"
     *      arriving at the same minute as a named recipient alert for the same transfer amount)
     * 3. Cross-sender duplicate (<= 15 minutes) for Expense/Transfer (e.g. bank SMS + STC/Tamara receipt)
     */
    fun isDuplicateOf(candidate: BankTransaction, existing: BankTransaction): Boolean {
        if (candidate.fingerprint.isNotEmpty() && candidate.fingerprint == existing.fingerprint) return true
        if (kotlin.math.abs(candidate.amountSar - existing.amountSar) >= 0.01) return false

        val timeDiffMs = kotlin.math.abs(candidate.timestampMillis - existing.timestampMillis)
        val sameSender = candidate.sender.isNotBlank() && existing.sender.isNotBlank() &&
            candidate.sender.equals(existing.sender, ignoreCase = true)
        val sameBank = candidate.bank.equals(existing.bank, ignoreCase = true)

        // Paired own-account transfer ("حوالة واردة بين حساباتك" + "حوالة صادرة بين حساباتك") within 3 min
        if (timeDiffMs <= 180_000L &&
            isOwnAccountTransferSms(candidate.rawSms) &&
            isOwnAccountTransferSms(existing.rawSms)
        ) {
            return true
        }

        // Same-bank / same-sender tight window (3 minutes)
        if ((sameSender || sameBank) && timeDiffMs <= 180_000L && candidate.type == existing.type) {
            val keyA = normalizeMerchantKey(candidate.merchant)
            val keyB = normalizeMerchantKey(existing.merchant)
            if (keyA.isNotEmpty() && keyA == keyB) return true
            if (candidate.type == TransactionType.TRANSFER &&
                (isGenericTransferOrMerchant(candidate.merchant) || isGenericTransferOrMerchant(existing.merchant))
            ) {
                return true
            }
        }

        // Cross-sender duplicate within 15 minutes (e.g. bank alert + biller confirmation)
        if (!sameSender && !sameBank &&
            candidate.type != TransactionType.INCOME &&
            candidate.type == existing.type &&
            timeDiffMs <= 900_000L
        ) {
            return true
        }

        return false
    }

    fun findMatchingRule(
        merchant: String,
        rawText: String,
        customRules: List<MerchantRule>
    ): MerchantRule? {
        if (customRules.isEmpty()) return null
        val mLower = normalizeForMatching(merchant).lowercase()
        val tLower = normalizeForMatching(rawText).lowercase()
        val mKey = normalizeMerchantKey(merchant)
        // Prefer longest/most specific pattern first so specific rules beat broad ones
        val sortedRules = customRules.sortedByDescending { it.pattern.trim().length }
        for (rule in sortedRules) {
            val pat = normalizeForMatching(rule.pattern).trim().lowercase()
            if (pat.isEmpty()) continue
            val patKey = normalizeMerchantKey(rule.pattern)
            if (mLower.contains(pat) || tLower.contains(pat) || (patKey.length >= 3 && mKey == patKey)) {
                return rule
            }
        }
        return null
    }

    private val genericMerchantNames = setOf(
        "unknown merchant",
        "bank transfer",
        "own account transfer",
        "incoming deposit",
        "salary deposit",
        "atm cash withdrawal"
    )

    fun isGenericMerchantName(name: String): Boolean {
        val lower = name.trim().lowercase()
        return lower.isEmpty() || lower in genericMerchantNames || lower.startsWith("own transfer")
    }

    /**
     * Extracts a stable recurring signature from a user-selected salary SMS (usually the employer/payer name
     * or the fixed non-numeric header phrase of the bank's salary SMS).
     */
    fun extractSalarySignature(tx: BankTransaction): String {
        val cleanedMerchant = tx.merchant.trim()
        if (!isGenericMerchantName(cleanedMerchant) && cleanedMerchant.length >= 2) {
            return cleanedMerchant
        }
        // Fallback: inspect lines of the raw SMS and pick the most stable non-numeric line
        val lines = normalizeArabicDigits(tx.rawSms)
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        // Prefer a "من" / "From" payer line if it contains a real name
        for (line in lines) {
            val m = Regex("^(?:من|from)\\s*[:;\\-]?\\s*\\d*\\s*[:;\\-]?\\s*(.+)$", RegexOption.IGNORE_CASE).find(line)
            val candidate = m?.groupValues?.get(1)?.trim().orEmpty()
            if (candidate.length >= 2 && !candidate.all { it.isDigit() || it == '*' || it == ' ' }) {
                return candidate.take(40)
            }
        }

        // Otherwise strip numbers/currency/dates from the first meaningful descriptive line
        for (line in lines) {
            val stripped = line
                .replace(Regex("(?:بـ\\s*)?(?:SAR|SR|ريال|ر\\.س\\.?)[\\s:]*[\\d,]+(?:\\.\\d+)?", RegexOption.IGNORE_CASE), "")
                .replace(Regex("[\\d,]+(?:\\.\\d+)?\\s*(?:SAR|SR|ريال|ر\\.س\\.?)", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\b\\d{2,4}[/-]\\d{1,2}[/-]\\d{2,4}(?:\\s+\\d{1,2}:\\d{2})?\\b"), "")
                .replace(Regex("\\s+"), " ")
                .trim(' ', ':', '-', ';', '،', '.')
            val isBankOnly = knownBanks.any { b -> b.patterns.any { it.matches(normalizeForMatching(stripped)) } }
            if (stripped.length >= 4 && !isBankOnly) {
                return stripped.take(40)
            }
        }
        return cleanedMerchant.ifEmpty { "راتب" }
    }

    /**
     * Returns true if a transaction matches any of the user's saved salary SMS patterns.
     */
    fun matchesSalaryPattern(tx: BankTransaction, salaryPatterns: List<String>): Boolean {
        if (salaryPatterns.isEmpty() || tx.type != TransactionType.INCOME) return false
        val mLower = normalizeForMatching(tx.merchant).lowercase()
        val tLower = normalizeForMatching(tx.rawSms).lowercase()
        val mKey = normalizeMerchantKey(tx.merchant)
        return salaryPatterns.any { rawPat ->
            val pat = normalizeForMatching(rawPat).trim().lowercase()
            if (pat.isEmpty()) return@any false
            val patKey = normalizeMerchantKey(rawPat)
            mLower.contains(pat) || tLower.contains(pat) || (patKey.length >= 3 && mKey == patKey)
        }
    }

    fun categorize(
        merchant: String,
        rawText: String,
        type: TransactionType,
        customRules: List<MerchantRule> = emptyList()
    ): SpendingCategory {
        findMatchingRule(merchant, rawText, customRules)?.let { return it.category }

        val mLower = normalizeForMatching(merchant).lowercase()
        val tLower = normalizeForMatching(rawText).lowercase()

        if (type == TransactionType.INCOME) return SpendingCategory.INCOME
        if (atmRegex.containsMatchIn(tLower)) return SpendingCategory.CASH
        if (type == TransactionType.TRANSFER) return SpendingCategory.TRANSFERS

        for (cat in categorizationOrder) {
            val kws = categoryKeywords[cat].orEmpty()
            if (kws.any { matchesKeyword(mLower, it) }) return cat
        }

        // Strip wallet/bank channel phrases before full-body fallback so "stc pay",
        // "mobily pay", "apple pay", or "شراء انترنت" never falsely trigger Bills/Subscriptions.
        val bodySanitized = tLower
            .replace(Regex("stc[-\\s]*(?:pay|bank)|stcpay|stcbank|mobily\\s*pay|mobilypay|apple\\s*pay|شراء\\s*(?:عبر\\s*)?(?:ال)?انترنت"), " ")

        for (cat in categorizationOrder) {
            if (cat == SpendingCategory.TRANSFERS) continue
            val kws = categoryKeywords[cat].orEmpty()
            if (kws.any { matchesKeyword(bodySanitized, it) }) return cat
        }
        return SpendingCategory.OTHER
    }

    fun normalizeMerchantKey(merchant: String): String {
        return normalizeForMatching(merchant)
            .lowercase()
            .replace(Regex("[*#\\-_.,/]+"), " ")
            .replace(Regex("\\b(sa|ksa|riyadh|jeddah|dammam|khobar|co|ltd|llc|com|bill|branch|br)\\b"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun computeFingerprint(tx: BankTransaction): String {
        val day = Instant.ofEpochMilli(tx.timestampMillis)
            .atZone(ZoneId.systemDefault())
            .toLocalDate()
            .toString()
        val amt = String.format(java.util.Locale.US, "%.2f", tx.amountSar)
        val merch = normalizeMerchantKey(tx.merchant).take(20)
        val bank = tx.bank.lowercase().take(10)
        return "$day|$amt|${tx.type.name}|$merch|$bank"
    }

    fun round2(value: Double): Double = (value * 100.0).roundToLong() / 100.0
}
