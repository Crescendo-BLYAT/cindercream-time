package com.crescendo.cindertime

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size

// Written by tools/radio/pack.py from the render: where each part of the radio sits on its picture, in its pixels.

class Plate(
    val name: String, val size: Size, val dial: Rect, val tube: Rect,
    val keys: List<Rect>, val keyUp: List<Offset>, val keyDown: List<Offset>,
    val hub: Offset, val dots: List<Offset>, val names: List<Offset>,
    val needleAt: Offset, val hubAt: Offset, val capAt: List<Offset>, val capHome: List<Offset>,
    val full: List<Offset>, val none: List<Offset>, val slotTop: List<Offset>, val slotBottom: List<Offset>,
    val title: Offset, val titleSize: Float, val titleWidth: Float, val flask: Offset, val visible: Rect,
    val tabs: List<Rect> = emptyList(), val tabUp: List<Offset> = emptyList(), val tabDown: List<Offset> = emptyList(), val panel: Rect? = null,
)

object Plates {
    val Desk = Plate(
        name = "d", size = Size(2000f, 1440f),
        dial = Rect(758f, 387f, 1393f, 835f), tube = Rect(1535f, 365f, 1966f, 1016f),
        keys = listOf(Rect(659f, 871f, 940f, 992f), Rect(931f, 871f, 1213f, 992f), Rect(1210f, 871f, 1492f, 992f)),
        keyUp = listOf(Offset(798.5f, 932.6f), Offset(1072.5f, 932.6f), Offset(1352.6f, 932.6f)),
        keyDown = listOf(Offset(799.1f, 931.9f), Offset(1072.3f, 931.9f), Offset(1351.5f, 931.9f)),
        hub = Offset(1076.5f, 698.1f),
        dots = listOf(Offset(1285.3f, 645.4f), Offset(922.3f, 553.0f), Offset(1191.6f, 524.2f), Offset(875.8f, 616.0f), Offset(1038.6f, 494.9f)),
        names = listOf(Offset(1233.8f, 664.0f), Offset(1000.0f, 578.5f), Offset(1163.0f, 573.0f), Offset(945.7f, 665.2f), Offset(1088.5f, 585.8f)),
        needleAt = Offset(874f, 613f), hubAt = Offset(1054f, 675f),
        capAt = listOf(Offset(182f, 1110f), Offset(443f, 1130f), Offset(703f, 1152f), Offset(963f, 1125f), Offset(1223f, 1177f), Offset(1482f, 1184f), Offset(1743f, 1190f)),
        capHome = listOf(Offset(218.7f, 1136.4f), Offset(479.8f, 1156.5f), Offset(739.9f, 1178.7f), Offset(1000.0f, 1151.5f), Offset(1260.1f, 1203.9f), Offset(1520.2f, 1211.0f), Offset(1781.3f, 1217.0f)),
        full = listOf(Offset(218.7f, 1099.1f), Offset(479.8f, 1099.1f), Offset(739.9f, 1099.1f), Offset(1000.0f, 1099.1f), Offset(1260.1f, 1099.1f), Offset(1520.2f, 1099.1f), Offset(1781.3f, 1099.1f)),
        none = listOf(Offset(218.7f, 1234.1f), Offset(479.8f, 1234.1f), Offset(739.9f, 1234.1f), Offset(1000.0f, 1234.1f), Offset(1260.1f, 1234.1f), Offset(1520.2f, 1234.1f), Offset(1781.3f, 1234.1f)),
        slotTop = listOf(Offset(221.4f, 1083.7f), Offset(481.6f, 1083.7f), Offset(740.8f, 1083.7f), Offset(1000.0f, 1083.7f), Offset(1259.2f, 1083.7f), Offset(1518.4f, 1083.7f), Offset(1778.6f, 1083.7f)),
        slotBottom = listOf(Offset(221.4f, 1246.4f), Offset(481.6f, 1246.4f), Offset(740.8f, 1246.4f), Offset(1000.0f, 1246.4f), Offset(1259.2f, 1246.4f), Offset(1518.4f, 1246.4f), Offset(1778.6f, 1246.4f)),
        title = Offset(324.6f, 916.6f), titleSize = 58.6f, titleWidth = 409.3f,
        flask = Offset(1327.0f, 131.5f),
        visible = Rect(0f, 0f, 2000f, 1440f),
    )

    val Phone = Plate(
        name = "p", size = Size(1080f, 2400f),
        dial = Rect(181f, 373f, 899f, 879f), tube = Rect(631f, 1025f, 989f, 1565f),
        keys = listOf(Rect(72f, 1588f, 390f, 1725f), Rect(380f, 1588f, 698f, 1725f), Rect(695f, 1588f, 1013f, 1725f)),
        keyUp = listOf(Offset(228.9f, 1658.9f), Offset(538.9f, 1658.9f), Offset(855.7f, 1658.9f)),
        keyDown = listOf(Offset(230.0f, 1657.2f), Offset(538.9f, 1657.2f), Offset(854.5f, 1657.2f)),
        hub = Offset(541.4f, 724.2f),
        dots = listOf(Offset(777.4f, 664.7f), Offset(367.0f, 560.2f), Offset(671.5f, 527.7f), Offset(314.4f, 631.5f), Offset(498.5f, 494.5f)),
        names = listOf(Offset(719.3f, 687.2f), Offset(455.2f, 590.7f), Offset(639.3f, 584.5f), Offset(393.8f, 688.6f), Offset(555.2f, 598.9f)),
        needleAt = Offset(313f, 628f), hubAt = Offset(516f, 699f),
        capAt = listOf(Offset(136f, 1932f), Offset(374f, 1967f), Offset(612f, 2003f), Offset(849f, 1960f), Offset(136f, 1932f), Offset(374f, 1967f), Offset(612f, 2003f), Offset(849f, 1960f)),
        capHome = listOf(Offset(183.0f, 1965.4f), Offset(421.0f, 2000.6f), Offset(659.0f, 2036.9f), Offset(897.0f, 1993.6f), Offset(183.0f, 1965.4f), Offset(421.0f, 2000.6f), Offset(659.0f, 2036.9f), Offset(897.0f, 1993.6f)),
        full = listOf(Offset(183.0f, 1938.1f), Offset(421.0f, 1938.1f), Offset(659.0f, 1938.1f), Offset(897.0f, 1938.1f)),
        none = listOf(Offset(183.0f, 2107.5f), Offset(421.0f, 2107.5f), Offset(659.0f, 2107.5f), Offset(897.0f, 2107.5f)),
        slotTop = listOf(Offset(184.4f, 1918.3f), Offset(421.5f, 1918.3f), Offset(658.5f, 1918.3f), Offset(895.6f, 1918.3f)),
        slotBottom = listOf(Offset(184.4f, 2121.2f), Offset(421.5f, 2121.2f), Offset(658.5f, 2121.2f), Offset(895.6f, 2121.2f)),
        title = Offset(341.7f, 1482.0f), titleSize = 48.6f, titleWidth = 339.2f,
        flask = Offset(539.2f, 270.0f),
        tabs = listOf(Rect(78f, 1774f, 536f, 1873f), Rect(545f, 1774f, 1003f, 1873f)),
        tabUp = listOf(Offset(305.4f, 1826.2f), Offset(774.6f, 1826.2f)),
        tabDown = listOf(Offset(306.0f, 1824.5f), Offset(774.0f, 1824.5f)),
        panel = Rect(58f, 1885f, 1023f, 2271f),
        visible = Rect(0f, 66f, 1080f, 2360f),
    )
}
