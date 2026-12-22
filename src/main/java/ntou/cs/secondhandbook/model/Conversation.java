package ntou.cs.secondhandbook.model;

import java.util.List;

// 一筆訂單的對話（US06）。canSend 是 false 時只能看舊訊息，不能再傳
public record Conversation(String orderStatus, boolean canSend, List<Message> messages) {
}
