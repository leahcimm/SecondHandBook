package ntou.cs.secondhandbook.model;

import java.time.LocalDateTime;

// 買家對一筆已完成訂單的評價（T23），存在 Order.review 裡：一筆訂單最多一個，送出後不能改
public record Review(int rating, boolean conditionMatched, String comment, LocalDateTime createdAt) {

    public static final int MIN_RATING = 1;
    public static final int MAX_RATING = 5;
    public static final int MAX_COMMENT_LENGTH = 200;
}
