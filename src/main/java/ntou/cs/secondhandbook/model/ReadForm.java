package ntou.cs.secondhandbook.model;

import java.util.List;

// 標成已讀時送來的 JSON：{"messageIds": [...]}（US06）。只標畫面上真的顯示過的訊息
public record ReadForm(List<String> messageIds) {
}
