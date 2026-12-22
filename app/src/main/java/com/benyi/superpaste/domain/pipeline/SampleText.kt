package com.benyi.superpaste.domain.pipeline

/** 内置的示例文本：空状态时一键载入，也是规则编辑页预览的默认样例 */
object SampleText {

    val TEXT: String = listOf(
        "收件信息\u0009从表格复制",
        "张三\u200B　 138 1234 5678\u00A0 北京市朝阳区幸福路 1 号",
        "'3833204452999954661'\u0009已发货",
        "",
        "李四  +86 139-1234-5678   订单  20261221   下单时间 2026-12-21 18:30",
        "   ",
        "邮箱：zhang.san@example.com   官网：https://example.com/shop?id=12345。",
        "王五（昵称里带零宽字符）\u2060上海市浦东新区张江路 8 号",
        "138 1234 5678",
        "付款 12345 元，运费 12 元，合计 2026 年 12 月 21 日付",
        "138 1234 5678",
    ).joinToString("\r\n")

    /** 每个字符串都是独立的一行，供测试和界面说明用 */
    val LINE_COUNT: Int = 11
}
