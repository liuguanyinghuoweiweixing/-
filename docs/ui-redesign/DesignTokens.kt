// 由 gen-tokens.js 从 tokens.css 自动生成，请勿手改。
package com.family.tutor.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/* ========== 1. 语义色（全局固定，不随主题变） ========== */
object Tone {
    val successBg = Color(0xFFD9F1E4)
    val successBorder = Color(0xFFB6E0CA)
    val successInk = Color(0xFF185C3A)
    val successBar = Color(0xFF288A5B)
    val urgentBg = Color(0xFFFBEED7)
    val urgentBorder = Color(0xFFEDD3A8)
    val urgentInk = Color(0xFF7A480D)
    val urgentBar = Color(0xFFD08222)
    val urgentDot = Color(0xFFD08222)
    val dangerBg = Color(0xFFFCE4E8)
    val dangerBorder = Color(0xFFF3C4CD)
    val dangerInk = Color(0xFF8F2237)
    val dangerBar = Color(0xFFCF4C65)
}

object ToneDark {
    val successBg = Color(0xFF1A3327)
    val successBorder = Color(0x388FD9B3)
    val successInk = Color(0xFF94DFB8)
    val successBar = Color(0xFF5EB88C)
    val urgentBg = Color(0xFF362B1C)
    val urgentBorder = Color(0x38EBC691)
    val urgentInk = Color(0xFFEBC691)
    val urgentBar = Color(0xFFD69D52)
    val urgentDot = Color(0xFFD69D52)
    val dangerBg = Color(0xFF3A2228)
    val dangerBorder = Color(0x38F0ADB9)
    val dangerInk = Color(0xFFF2B1BD)
    val dangerBar = Color(0xFFDF778A)
}

/* ========== 2. 分类色调（入口卡 / 学科域，全局固定） ========== */
object Tonal {
    val mistBg = Color(0xFFDCEAFF)
    val mistInk = Color(0xFF153975)
    val mistMuted = Color(0xFF4668A4)
    val mistBar = Color(0xFF2E6BE6)
    val sageBg = Color(0xFFD7F0E3)
    val sageInk = Color(0xFF14472E)
    val sageMuted = Color(0xFF40755B)
    val sageBar = Color(0xFF288A5B)
    val mauveBg = Color(0xFFE9E0FC)
    val mauveInk = Color(0xFF3C2578)
    val mauveMuted = Color(0xFF6B55A8)
    val mauveBar = Color(0xFF7352CF)
    val sandBg = Color(0xFFFCEBD4)
    val sandInk = Color(0xFF643B0C)
    val sandMuted = Color(0xFF926634)
    val sandBar = Color(0xFFCC7D22)
    val clayBg = Color(0xFFFCDFE4)
    val clayInk = Color(0xFF752535)
    val clayMuted = Color(0xFFA35262)
    val clayBar = Color(0xFFCF4C65)
    val slateBg = Color(0xFFE9E7E8)
    val slateInk = Color(0xFF4A444B)
    val slateMuted = Color(0xFF7B737B)
    val slateBar = Color(0xFF8B838B)
}

object TonalDark {
    val mistBg = Color(0xFF1E2E4A)
    val mistInk = Color(0xFFB6D0FF)
    val mistMuted = Color(0xFF7F9FD4)
    val mistBar = Color(0xFF759FF0)
    val sageBg = Color(0xFF193328)
    val sageInk = Color(0xFFA2E0C0)
    val sageMuted = Color(0xFF6EA88B)
    val sageBar = Color(0xFF5EB88C)
    val mauveBg = Color(0xFF2A2240)
    val mauveInk = Color(0xFFCDBCF5)
    val mauveMuted = Color(0xFF9886C4)
    val mauveBar = Color(0xFF9B82DB)
    val sandBg = Color(0xFF362B1C)
    val sandInk = Color(0xFFECC896)
    val sandMuted = Color(0xFFB39062)
    val sandBar = Color(0xFFD49A52)
    val clayBg = Color(0xFF3A2228)
    val clayInk = Color(0xFFF0B2BE)
    val clayMuted = Color(0xFFB87B87)
    val clayBar = Color(0xFFD9778A)
    val slateBg = Color(0xFF2A2A2E)
    val slateInk = Color(0xFFC9C6CC)
    val slateMuted = Color(0xFF9A969D)
    val slateBar = Color(0xFFA9A5AC)
}

/* ========== 3. 难度星专用色 ========== */
val StarLight = Color(0xFFBD9851)
val StarDark = Color(0xFFCDA661)

/* ========== 4. 主题铬色（7 套 × 浅色 / 夜间） ========== */
data class Chrome(
    val accent: Color,
    val accentHover: Color,
    val accentInk: Color,
    val accentSoft: Color,
    val accentSoftStrong: Color,
    val onAccent: Color,
    val surfaceApp: Color,
    val surfaceCard: Color,
    val surfaceCanvas: Color,
    val surfaceDim: Color,
    val surfaceActive: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val inkMuted: Color,
    val inkFaint: Color,
    val borderSubtle: Color,
    val borderDefault: Color,
    val borderStrong: Color,
    val borderCard: Color
)

enum class AccentTheme(val label: String) {
    Blue("蓝"), Teal("青"), Indigo("靛"), Violet("紫"), Amber("琥珀"), Slate("灰"), Plum("紫褐")
}

val ChromeLight = mapOf(
    AccentTheme.Blue to Chrome(
        accent = Color(0xFF1A56DB),
        accentHover = Color(0xFF1446B8),
        accentInk = Color(0xFF113D9E),
        accentSoft = Color(0xFFD8E6FF),
        accentSoftStrong = Color(0xFFC2D8FF),
        onAccent = Color(0xFFFFFFFF),
        surfaceApp = Color(0xFFF7F5F4),
        surfaceCard = Color(0xFFFFFFFF),
        surfaceCanvas = Color(0xFFFFFFFF),
        surfaceDim = Color(0xFFDDE4F2),
        surfaceActive = Color(0x1A182648),
        inkPrimary = Color(0xFF181C26),
        inkSecondary = Color(0xFF434C60),
        inkMuted = Color(0xFF566075),
        inkFaint = Color(0xFF677185),
        borderSubtle = Color(0x11182648),
        borderDefault = Color(0x1C182648),
        borderStrong = Color(0x38182648),
        borderCard = Color(0x0B182648)
    ),
    AccentTheme.Teal to Chrome(
        accent = Color(0xFF1A6F59),
        accentHover = Color(0xFF145B49),
        accentInk = Color(0xFF0F5240),
        accentSoft = Color(0xFFC9EFE0),
        accentSoftStrong = Color(0xFFB4E5D2),
        onAccent = Color(0xFFFFFFFF),
        surfaceApp = Color(0xFFF7F5F4),
        surfaceCard = Color(0xFFFFFFFF),
        surfaceCanvas = Color(0xFFFFFFFF),
        surfaceDim = Color(0xFFD6E4DF),
        surfaceActive = Color(0x1A12382C),
        inkPrimary = Color(0xFF16211D),
        inkSecondary = Color(0xFF3D4D47),
        inkMuted = Color(0xFF55665F),
        inkFaint = Color(0xFF677185),
        borderSubtle = Color(0x1112382C),
        borderDefault = Color(0x1C12382C),
        borderStrong = Color(0x3812382C),
        borderCard = Color(0x0B12382C)
    ),
    AccentTheme.Indigo to Chrome(
        accent = Color(0xFF4550C2),
        accentHover = Color(0xFF3741AD),
        accentInk = Color(0xFF323C9E),
        accentSoft = Color(0xFFE0E4FF),
        accentSoftStrong = Color(0xFFCFD6FF),
        onAccent = Color(0xFFFFFFFF),
        surfaceApp = Color(0xFFF7F5F4),
        surfaceCard = Color(0xFFFFFFFF),
        surfaceCanvas = Color(0xFFFFFFFF),
        surfaceDim = Color(0xFFDFE1F2),
        surfaceActive = Color(0x1A232A6B),
        inkPrimary = Color(0xFF1B1D2E),
        inkSecondary = Color(0xFF444A63),
        inkMuted = Color(0xFF575D78),
        inkFaint = Color(0xFF687089),
        borderSubtle = Color(0x11232A6B),
        borderDefault = Color(0x1C232A6B),
        borderStrong = Color(0x38232A6B),
        borderCard = Color(0x0B232A6B)
    ),
    AccentTheme.Violet to Chrome(
        accent = Color(0xFF6548C7),
        accentHover = Color(0xFF5337B3),
        accentInk = Color(0xFF472CA3),
        accentSoft = Color(0xFFE6DDFF),
        accentSoftStrong = Color(0xFFD8CAFF),
        onAccent = Color(0xFFFFFFFF),
        surfaceApp = Color(0xFFF7F5F4),
        surfaceCard = Color(0xFFFFFFFF),
        surfaceCanvas = Color(0xFFFFFFFF),
        surfaceDim = Color(0xFFE1DCF0),
        surfaceActive = Color(0x1A2E1E58),
        inkPrimary = Color(0xFF1E1A2C),
        inkSecondary = Color(0xFF4A4460),
        inkMuted = Color(0xFF5F5876),
        inkFaint = Color(0xFF6F6886),
        borderSubtle = Color(0x112E1E58),
        borderDefault = Color(0x1C2E1E58),
        borderStrong = Color(0x382E1E58),
        borderCard = Color(0x0B2E1E58)
    ),
    AccentTheme.Amber to Chrome(
        accent = Color(0xFFB8560B),
        accentHover = Color(0xFF9C4607),
        accentInk = Color(0xFF8A3C04),
        accentSoft = Color(0xFFFFE4C4),
        accentSoftStrong = Color(0xFFFFD4A3),
        onAccent = Color(0xFFFFFFFF),
        surfaceApp = Color(0xFFF7F5F4),
        surfaceCard = Color(0xFFFFFFFF),
        surfaceCanvas = Color(0xFFFFFFFF),
        surfaceDim = Color(0xFFEBE0D4),
        surfaceActive = Color(0x1A4A2C12),
        inkPrimary = Color(0xFF231D17),
        inkSecondary = Color(0xFF51473B),
        inkMuted = Color(0xFF675C4E),
        inkFaint = Color(0xFF776B5C),
        borderSubtle = Color(0x114A2C12),
        borderDefault = Color(0x1D4A2C12),
        borderStrong = Color(0x384A2C12),
        borderCard = Color(0x0C4A2C12)
    ),
    AccentTheme.Slate to Chrome(
        accent = Color(0xFF3B4454),
        accentHover = Color(0xFF29303D),
        accentInk = Color(0xFF252D3B),
        accentSoft = Color(0xFFDFE5F0),
        accentSoftStrong = Color(0xFFCFD8E8),
        onAccent = Color(0xFFFFFFFF),
        surfaceApp = Color(0xFFF7F5F4),
        surfaceCard = Color(0xFFFFFFFF),
        surfaceCanvas = Color(0xFFFFFFFF),
        surfaceDim = Color(0xFFDFE2E8),
        surfaceActive = Color(0x1A222936),
        inkPrimary = Color(0xFF1A1E26),
        inkSecondary = Color(0xFF434C60),
        inkMuted = Color(0xFF566075),
        inkFaint = Color(0xFF677185),
        borderSubtle = Color(0x11222936),
        borderDefault = Color(0x1D222936),
        borderStrong = Color(0x38222936),
        borderCard = Color(0x0C222936)
    ),
    AccentTheme.Plum to Chrome(
        accent = Color(0xFF4E394F),
        accentHover = Color(0xFF3E2C3F),
        accentInk = Color(0xFF3A2A3B),
        accentSoft = Color(0xFFEDE8EE),
        accentSoftStrong = Color(0xFFE0D8E1),
        onAccent = Color(0xFFFFFFFF),
        surfaceApp = Color(0xFFF7F5F4),
        surfaceCard = Color(0xFFFFFFFF),
        surfaceCanvas = Color(0xFFFFFFFF),
        surfaceDim = Color(0xFFE9E5E8),
        surfaceActive = Color(0x1A4E394F),
        inkPrimary = Color(0xFF2B2428),
        inkSecondary = Color(0xFF4E4650),
        inkMuted = Color(0xFF7A7078),
        inkFaint = Color(0xFF8C8390),
        borderSubtle = Color(0x114E394F),
        borderDefault = Color(0x1C4E394F),
        borderStrong = Color(0x384E394F),
        borderCard = Color(0x0B4E394F)
    )
)

val ChromeDark = mapOf(
    AccentTheme.Blue to Chrome(
        accent = Color(0xFF8CB2FF),
        accentHover = Color(0xFFA6C4FF),
        accentInk = Color(0xFFBFD6FF),
        accentSoft = Color(0x2E8CB2FF),
        accentSoftStrong = Color(0x478CB2FF),
        onAccent = Color(0xFF0B1F47),
        surfaceApp = Color(0xFF11151E),
        surfaceCard = Color(0xFF1B202D),
        surfaceCanvas = Color(0xFF1B202D),
        surfaceDim = Color(0xFF0C0F15),
        surfaceActive = Color(0x1CDCE8FF),
        inkPrimary = Color(0xFFF2F5FB),
        inkSecondary = Color(0xFFB7C0D4),
        inkMuted = Color(0xFF95A0B6),
        inkFaint = Color(0xFF7D889E),
        borderSubtle = Color(0x12DCE8FF),
        borderDefault = Color(0x1FDCE8FF),
        borderStrong = Color(0x3DDCE8FF),
        borderCard = Color(0x0EDCE8FF)
    ),
    AccentTheme.Teal to Chrome(
        accent = Color(0xFF68CFB0),
        accentHover = Color(0xFF82DBC0),
        accentInk = Color(0xFFA2EBD4),
        accentSoft = Color(0x2E68CFB0),
        accentSoftStrong = Color(0x4768CFB0),
        onAccent = Color(0xFF07291F),
        surfaceApp = Color(0xFF101715),
        surfaceCard = Color(0xFF1A2522),
        surfaceCanvas = Color(0xFF1A2522),
        surfaceDim = Color(0xFF0B110F),
        surfaceActive = Color(0x1CD0F5E8),
        inkPrimary = Color(0xFFF0F5F3),
        inkSecondary = Color(0xFFB5C7C0),
        inkMuted = Color(0xFF92A8A0),
        inkFaint = Color(0xFF789087),
        borderSubtle = Color(0x12D0F5E8),
        borderDefault = Color(0x1FD0F5E8),
        borderStrong = Color(0x3DD0F5E8),
        borderCard = Color(0x0ED0F5E8)
    ),
    AccentTheme.Indigo to Chrome(
        accent = Color(0xFF959FF2),
        accentHover = Color(0xFFAAB2F7),
        accentInk = Color(0xFFC5CBFF),
        accentSoft = Color(0x2E959FF2),
        accentSoftStrong = Color(0x47959FF2),
        onAccent = Color(0xFF13184A),
        surfaceApp = Color(0xFF12131E),
        surfaceCard = Color(0xFF1C1E2E),
        surfaceCanvas = Color(0xFF1C1E2E),
        surfaceDim = Color(0xFF0D0E15),
        surfaceActive = Color(0x1CE2E5FF),
        inkPrimary = Color(0xFFF2F3FB),
        inkSecondary = Color(0xFFBCBFD8),
        inkMuted = Color(0xFF989BB8),
        inkFaint = Color(0xFF7F829E),
        borderSubtle = Color(0x12E2E5FF),
        borderDefault = Color(0x1FE2E5FF),
        borderStrong = Color(0x3DE2E5FF),
        borderCard = Color(0x0EE2E5FF)
    ),
    AccentTheme.Violet to Chrome(
        accent = Color(0xFFB39EFF),
        accentHover = Color(0xFFC5B5FF),
        accentInk = Color(0xFFD6C9FF),
        accentSoft = Color(0x2EB39EFF),
        accentSoftStrong = Color(0x47B39EFF),
        onAccent = Color(0xFF21104D),
        surfaceApp = Color(0xFF13111C),
        surfaceCard = Color(0xFF201C2F),
        surfaceCanvas = Color(0xFF201C2F),
        surfaceDim = Color(0xFF0D0C14),
        surfaceActive = Color(0x1CE4DCFF),
        inkPrimary = Color(0xFFF3F1FB),
        inkSecondary = Color(0xFFBEB8D4),
        inkMuted = Color(0xFF9C95B5),
        inkFaint = Color(0xFF847D9E),
        borderSubtle = Color(0x13E4DCFF),
        borderDefault = Color(0x20E4DCFF),
        borderStrong = Color(0x3DE4DCFF),
        borderCard = Color(0x0EE4DCFF)
    ),
    AccentTheme.Amber to Chrome(
        accent = Color(0xFFF2A65A),
        accentHover = Color(0xFFF7BA7C),
        accentInk = Color(0xFFFFD1A1),
        accentSoft = Color(0x2EF2A65A),
        accentSoftStrong = Color(0x47F2A65A),
        onAccent = Color(0xFF361A03),
        surfaceApp = Color(0xFF171411),
        surfaceCard = Color(0xFF25201B),
        surfaceCanvas = Color(0xFF25201B),
        surfaceDim = Color(0xFF110E0B),
        surfaceActive = Color(0x1CFFE8CE),
        inkPrimary = Color(0xFFF7F3EE),
        inkSecondary = Color(0xFFCDC0B2),
        inkMuted = Color(0xFFAB9D8E),
        inkFaint = Color(0xFF918475),
        borderSubtle = Color(0x13FFE8CE),
        borderDefault = Color(0x20FFE8CE),
        borderStrong = Color(0x3DFFE8CE),
        borderCard = Color(0x0EFFE8CE)
    ),
    AccentTheme.Slate to Chrome(
        accent = Color(0xFFA6B2C7),
        accentHover = Color(0xFFBEC8DA),
        accentInk = Color(0xFFD8E0ED),
        accentSoft = Color(0x2EA6B2C7),
        accentSoftStrong = Color(0x47A6B2C7),
        onAccent = Color(0xFF141A24),
        surfaceApp = Color(0xFF121418),
        surfaceCard = Color(0xFF1E2129),
        surfaceCanvas = Color(0xFF1E2129),
        surfaceDim = Color(0xFF0D0E12),
        surfaceActive = Color(0x1CE2E7F0),
        inkPrimary = Color(0xFFF2F4F8),
        inkSecondary = Color(0xFFB9C0CE),
        inkMuted = Color(0xFF969EAE),
        inkFaint = Color(0xFF7C8494),
        borderSubtle = Color(0x12E2E7F0),
        borderDefault = Color(0x1FE2E7F0),
        borderStrong = Color(0x3DE2E7F0),
        borderCard = Color(0x0EE2E7F0)
    ),
    AccentTheme.Plum to Chrome(
        accent = Color(0xFFB79BB5),
        accentHover = Color(0xFFC8B0C6),
        accentInk = Color(0xFFD6C3D5),
        accentSoft = Color(0x2EB79BB5),
        accentSoftStrong = Color(0x47B79BB5),
        onAccent = Color(0xFF2A1B2C),
        surfaceApp = Color(0xFF161318),
        surfaceCard = Color(0xFF211C22),
        surfaceCanvas = Color(0xFF211C22),
        surfaceDim = Color(0xFF0E0C0F),
        surfaceActive = Color(0x1CEADFEE),
        inkPrimary = Color(0xFFF0EBEE),
        inkSecondary = Color(0xFFC4BAC4),
        inkMuted = Color(0xFF9C929C),
        inkFaint = Color(0xFF857C85),
        borderSubtle = Color(0x12EADFEE),
        borderDefault = Color(0x1FEADFEE),
        borderStrong = Color(0x3DEADFEE),
        borderCard = Color(0x0EEADFEE)
    )
)

/* ========== 5. 圆角 / 间距 / 字号 / 触控目标 ========== */
object Radius {
    val xs = 6.dp
    val sm = 10.dp
    val md = 14.dp
    val lg = 20.dp
    val xl = 28.dp
    val Pill = 9999.dp
}

object Space {
    val S1 = 4.dp
    val S2 = 8.dp
    val S3 = 12.dp
    val S4 = 16.dp
    val S5 = 20.dp
    val S6 = 24.dp
    val S8 = 32.dp
}

object TypeSize {
    val display = 26.sp
    val title = 20.sp
    val hint = 20.sp
    val lead = 17.sp
    val body = 16.sp
    val btn = 16.sp
    val label = 14.sp
    val meta = 13.sp
    val cap = 12.sp
}

val TapTarget = 48.dp
val TapTargetMin = 44.dp
