package ntou.cs.secondhandbook.model;

// 傳送訊息時送來的 JSON：{"content": "約明早 10 點圖書館面交"}（US06）
public record MessageForm(String content) {
}
