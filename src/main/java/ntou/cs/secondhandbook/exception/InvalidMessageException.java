package ntou.cs.secondhandbook.exception;

// 訊息內容不對，或訂單已結束不能再傳訊息時丟出（回 400），訊息會直接顯示給使用者
public class InvalidMessageException extends RuntimeException {
    public InvalidMessageException(String message) {
        super(message);
    }
}
