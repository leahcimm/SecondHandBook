package ntou.cs.secondhandbook.model;

import java.util.List;

// 管理後台的統計（T29）。只有數字，不含任何人的資料。
// books、orders 依流程順序列出所有狀態，沒有資料的狀態是 0。
// completedAmount 是已完成訂單的 totalAmount 合計（含運費）；userCount 不含管理員，含已停用的帳號
public record Statistics(List<StatusCount> books, List<StatusCount> orders,
                         long completedOrders, long completedAmount, long userCount) {
}
