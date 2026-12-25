package io.github.daqinshihuang.sesame.ui.miuix

/** 仅按已知计价信息筛选，不改变兑换策略。 */
internal fun benefitCategory(point: String, yuan: String, strategy: String): String {
    val points = point.trim().toBigDecimalOrNull()?.signum()
    val cash = yuan.trim().toBigDecimalOrNull()?.signum()
    return when {
        cash == -1 || points == -1 || (yuan.isNotBlank() && cash == null) -> "待确认"
        cash == 1 && points == 1 -> "积分加钱"
        cash == 1 && (point.isBlank() || points == 0) -> "现金兑"
        strategy.equals("POINT_CASH_PAY", true) -> "待确认"
        cash == 0 || (yuan.isBlank() && points == 1 && strategy.equals("POINT_PAY", true)) -> "0元兑"
        else -> "待确认"
    }
}
