package ntou.cs.secondhandbook.model;

// 管理員停用帳號時送來的 JSON：{"reason": "刊登與課程無關的商品"}（US08）
public record DisableForm(String reason) {
}
