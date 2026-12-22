package ntou.cs.secondhandbook.model;

// 書籍詳細頁顯示的賣家評價統計（T23）。只有統計數字，不含買家資料和留言。
// average 是 1～5 分的平均（四捨五入到小數一位），conditionMatchedPercent 是書況相符的百分比；沒有評價時兩個都是 null
public record SellerRating(long count, Double average, Integer conditionMatchedPercent) {
}
