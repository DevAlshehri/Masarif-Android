package com.masarif.tracker.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.masarif.tracker.domain.model.AppLanguage
import com.masarif.tracker.ui.theme.BrandFontFamily
import com.masarif.tracker.ui.theme.LocalAppLanguage
import com.masarif.tracker.ui.theme.SuccessGreen
import com.masarif.tracker.ui.theme.stringsFor

private data class TutorialStep(
    val icon: ImageVector,
    val accent: Color,
    val titleEn: String,
    val titleAr: String,
    val bodyEn: String,
    val bodyAr: String,
    val tipEn: String,
    val tipAr: String
)

private val tutorialSteps = listOf(
    TutorialStep(
        icon = Icons.Default.Lock,
        accent = Color(0xFF10B981),
        titleEn = "100% Offline & Your Banks Only",
        titleAr = "خصوصية 100% بدون إنترنت",
        bodyEn = "Masarif reads bank SMS directly on your phone with ZERO internet permission — nothing ever leaves your device.",
        bodyAr = "يقرأ مصاريف رسائل البنك داخل جهازك فقط وبدون أي صلاحية إنترنت — بياناتك لا تغادر هاتفك أبداً.",
        tipEn = "Tip: Open Settings → SMS Providers to pick only your real banks.",
        tipAr = "نصيحة: من الإعدادات ← مصادر الرسائل، اختر بنوكك فقط وتجاهل الإعلانات."
    ),
    TutorialStep(
        icon = Icons.Default.Payments,
        accent = Color(0xFF0D9488),
        titleEn = "Salary & Income Sources",
        titleAr = "الراتب ومصادر الدخل",
        bodyEn = "Mark your Salary SMS once so every payday is auto-detected — or add your business, store, and client income transfers.",
        bodyAr = "حدد رسالة راتبك مرة واحدة ليتعرف عليها التطبيق تلقائياً كل شهر — أو أضف مصادر دخلك كمتاجر وعملاء.",
        tipEn = "Tip: Salary Cycle is optional — use Calendar Month anytime if you have no fixed salary.",
        tipAr = "نصيحة: دورة الراتب اختيارية — يمكنك استخدام الشهر الميلادي (1–30) في أي وقت."
    ),
    TutorialStep(
        icon = Icons.Default.Category,
        accent = Color(0xFFD97706),
        titleEn = "Teach Merchants in 1 Tap",
        titleAr = "صنّف المتاجر بضغطة واحدة",
        bodyEn = "Use Quick-Sort on Overview or tap any transaction to choose its category. Masarif learns it forever.",
        bodyAr = "استخدم «فرز سريع» أو اضغط على أي عملية لتصنيفها — سيحفظ مصاريف المتجر للأبد.",
        tipEn = "Tip: Every past and future SMS from that merchant updates automatically.",
        tipAr = "نصيحة: تتحدث كل رسائل المتجر السابقة والمستقبلية تلقائياً."
    ),
    TutorialStep(
        icon = Icons.Default.PieChart,
        accent = Color(0xFF2563EB),
        titleEn = "Real Spending & Smart Budgets",
        titleAr = "صافي مصروفك الحقيقي",
        bodyEn = "Moves between your own accounts (⇄) are separated from spending and external transfers, and duplicate bank alerts are merged.",
        bodyAr = "التحويلات بين حساباتك (⇄) مفصولة عن المصروفات ولا تُحسم منك، والرسائل المكررة تُدمج تلقائياً.",
        tipEn = "Tip: Set monthly caps in Settings → Monthly Budgets to get 80% & 100% alerts.",
        tipAr = "نصيحة: حدد سقف ميزانيتك من الإعدادات ← الميزانية الشهرية للتنبيه عند 80% و100%."
    ),
    TutorialStep(
        icon = Icons.Default.Backup,
        accent = Color(0xFF7C3AED),
        titleEn = "Backup & Restore Anytime",
        titleAr = "نسخ احتياطي واستعادة بسهولة",
        bodyEn = "Save all your sorted merchants, rules, salary patterns, and settings into one JSON file whenever you want.",
        bodyAr = "احفظ كل متاجرك المصنفة وقواعدك وإعداداتك في ملف JSON واحد واستعدها على أي جهاز بضغطة واحدة.",
        tipEn = "Tip: Replay this guide anytime from Settings → Quick Guide.",
        tipAr = "نصيحة: يمكنك إعادة فتح هذا الدليل بأي وقت من الإعدادات ← دليل الاستخدام السريع."
    )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickTutorialSheet(
    onDismiss: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val s = stringsFor(lang)
    val isAr = lang == AppLanguage.ARABIC
    var stepIndex by remember { mutableIntStateOf(0) }
    val step = tutorialSteps[stepIndex]
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 22.dp)
                .padding(bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top bar: Step counter + Skip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = step.accent.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = "${stepIndex + 1} / ${tutorialSteps.size}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = step.accent,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
                TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 44.dp)) {
                    Text(s.skipBtn)
                }
            }

            // Progress bar pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                tutorialSteps.indices.forEach { i ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(5.dp)
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (i <= stepIndex) step.accent
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                    )
                }
            }

            Spacer(Modifier.height(4.dp))

            // Hero icon badge
            Box(
                modifier = Modifier
                    .size(74.dp)
                    .clip(CircleShape)
                    .background(step.accent.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = step.icon,
                    contentDescription = null,
                    tint = step.accent,
                    modifier = Modifier.size(36.dp)
                )
            }

            // Title & concise body
            Text(
                text = if (isAr) step.titleAr else step.titleEn,
                style = MaterialTheme.typography.titleLarge.copy(fontFamily = BrandFontFamily),
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )

            Text(
                text = if (isAr) step.bodyAr else step.bodyEn,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            // Tip card
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (isAr) step.tipAr else step.tipEn,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp)
                )
            }

            Spacer(Modifier.height(4.dp))

            // Navigation buttons (spacious for large fonts)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (stepIndex > 0) {
                    OutlinedButton(
                        onClick = { stepIndex-- },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Text(s.backBtn)
                    }
                }
                Button(
                    onClick = {
                        if (stepIndex < tutorialSteps.lastIndex) {
                            stepIndex++
                        } else {
                            onDismiss()
                        }
                    },
                    modifier = Modifier.weight(if (stepIndex > 0) 1.3f else 1f).heightIn(min = 48.dp)
                ) {
                    Text(if (stepIndex < tutorialSteps.lastIndex) s.nextBtn else s.getStartedBtn)
                }
            }
        }
    }
}
