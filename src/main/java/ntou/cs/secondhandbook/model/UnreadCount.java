package ntou.cs.secondhandbook.model;

import java.util.Map;

// 未讀訊息數（US06）：total 給導覽列，orders 是「訂單編號 → 未讀數」，沒有未讀的訂單不列
public record UnreadCount(long total, Map<String, Long> orders) {
}
