package ntou.cs.secondhandbook.model;

// 送出評價時送來的 JSON：{"rating": 5, "conditionMatched": true, "comment": "選填"}（T23）
// 用 Integer、Boolean 才分得出「沒填」
public record ReviewForm(Integer rating, Boolean conditionMatched, String comment) {
}
