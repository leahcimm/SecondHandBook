package ntou.cs.secondhandbook.exception;

// 找不到帳號（回 404）
public class UserNotFoundException extends RuntimeException {
    public UserNotFoundException(String message) {
        super(message);
    }
}
