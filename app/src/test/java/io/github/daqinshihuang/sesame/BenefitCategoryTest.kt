package io.github.daqinshihuang.sesame

import io.github.daqinshihuang.sesame.ui.miuix.benefitCategory
import org.junit.Assert.*
import org.junit.Test

class BenefitCategoryTest {
    @Test fun categoryUsesCashAndStrategy() {
        assertEquals("0元兑", benefitCategory("100", "0.00", "POINT_PAY"))
        assertEquals("0元兑", benefitCategory("100", "", "POINT_PAY"))
        assertEquals("积分加钱", benefitCategory("100", "0.01", "POINT_CASH_PAY"))
        assertEquals("现金兑", benefitCategory("0", "9", ""))
        assertEquals("待确认", benefitCategory("", "", ""))
        assertEquals("待确认", benefitCategory("100", "", "POINT_CASH_PAY"))
        assertEquals("待确认", benefitCategory("100", "?", ""))
    }
}
