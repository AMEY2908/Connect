package com.example.whatsAppClone.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.whatsAppClone.R

@OptIn(ExperimentalTextApi::class)
private fun jakarta(weight: FontWeight) = Font(R.font.plus_jakarta_sans, weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))

// Bundled so Connect looks the same on every phone, whatever system font is set.
val ConnectFont = FontFamily(
    jakarta(FontWeight.Normal), jakarta(FontWeight.Medium), jakarta(FontWeight.SemiBold), jakarta(FontWeight.Bold)
)

private fun TextStyle.connect(weight: FontWeight = fontWeight ?: FontWeight.Normal) =
    copy(fontFamily = ConnectFont, fontWeight = weight, letterSpacing = 0.sp)

val Typography = Typography().run {
    Typography(
        displayLarge = displayLarge.connect(), displayMedium = displayMedium.connect(), displaySmall = displaySmall.connect(),
        headlineLarge = headlineLarge.connect(FontWeight.Bold), headlineMedium = headlineMedium.connect(FontWeight.Bold),
        headlineSmall = headlineSmall.connect(FontWeight.Bold),
        titleLarge = titleLarge.connect(FontWeight.SemiBold), titleMedium = titleMedium.connect(FontWeight.SemiBold),
        titleSmall = titleSmall.connect(FontWeight.SemiBold),
        bodyLarge = bodyLarge.connect(), bodyMedium = bodyMedium.connect(), bodySmall = bodySmall.connect(),
        labelLarge = labelLarge.connect(FontWeight.SemiBold), labelMedium = labelMedium.connect(FontWeight.Medium),
        labelSmall = labelSmall.connect(FontWeight.Medium)
    )
}
