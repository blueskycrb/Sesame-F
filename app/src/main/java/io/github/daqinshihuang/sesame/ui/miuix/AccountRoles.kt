package io.github.daqinshihuang.sesame.ui.miuix

/** 旧版本没有独立开关，升级时沿用原来的显示状态。 */
internal data class AccountRoles(val primaryUid: String?, val visible: Boolean?) {
    val enabled: Boolean get() = visible ?: !primaryUid.isNullOrBlank()
    val visiblePrimaryUid: String? get() = primaryUid.takeIf { enabled }
}
