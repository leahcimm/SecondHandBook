package ntou.cs.secondhandbook.exception;

import com.mongodb.MongoException;
import org.springframework.dao.DataAccessException;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.TransactionException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.util.Map;

// 全局異常處理器：把錯誤轉成 {"message": "..."}，前端直接顯示
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final int WRITE_CONFLICT_CODE = 112; // MongoDB 錯誤碼 WriteConflict

    // 刊登資料有誤：回 400 和中文錯誤訊息
    @ExceptionHandler(InvalidBookException.class)
    public ResponseEntity<Map<String, String>> handleInvalidBook(InvalidBookException ex) {
        return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
    }

    // 照片超過 10MB（在進到 Controller 之前就會被擋下，所以要放在這裡處理）
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<Map<String, String>> handleTooLarge(MaxUploadSizeExceededException ex) {
        return ResponseEntity.badRequest().body(Map.of("message", "照片不可超過 10MB"));
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<Map<String, String>> handleNotFound(ResourceNotFoundException ex) {
        return ResponseEntity.status(404).body(Map.of("message", "找不到這本書"));
    }

    // ===== 訂單 =====

    @ExceptionHandler(InvalidOrderException.class)
    public ResponseEntity<Map<String, String>> handleInvalidOrder(InvalidOrderException ex) {
        return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
    }

    @ExceptionHandler(OrderNotFoundException.class)
    public ResponseEntity<Map<String, String>> handleOrderNotFound(OrderNotFoundException ex) {
        return ResponseEntity.status(404).body(Map.of("message", "找不到這筆訂單"));
    }

    @ExceptionHandler(ForbiddenOperationException.class)
    public ResponseEntity<Map<String, String>> handleForbidden(ForbiddenOperationException ex) {
        return ResponseEntity.status(403).body(Map.of("message", ex.getMessage()));
    }

    // T18：兩個 Transaction 同時改同一筆資料時，MongoDB 會讓其中一個失敗（WriteConflict）並復原。
    // 這不是系統壞掉，回 400 請使用者重新整理。其他資料庫錯誤原樣丟出，仍是 500
    @ExceptionHandler({DataAccessException.class, TransactionException.class, MongoException.class})
    public ResponseEntity<Map<String, String>> handleDatabaseError(RuntimeException ex) {
        if (!isWriteConflict(ex)) {
            throw ex;
        }
        return ResponseEntity.badRequest().body(Map.of("message", "剛剛有其他人同時更新這筆資料，請重新整理後再試一次"));
    }

    private static boolean isWriteConflict(Throwable ex) {
        for (Throwable t = ex; t != null; t = t.getCause()) {
            if (t instanceof MongoException mongo && mongo.getCode() == WRITE_CONFLICT_CODE) {
                return true;
            }
        }
        return false;
    }

    // ===== 訊息 =====

    @ExceptionHandler(InvalidMessageException.class)
    public ResponseEntity<Map<String, String>> handleInvalidMessage(InvalidMessageException ex) {
        return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
    }

    // ===== 帳號 =====

    @ExceptionHandler(InvalidUserException.class)
    public ResponseEntity<Map<String, String>> handleInvalidUser(InvalidUserException ex) {
        return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
    }

    @ExceptionHandler(UserNotFoundException.class)
    public ResponseEntity<Map<String, String>> handleUserNotFound(UserNotFoundException ex) {
        return ResponseEntity.status(404).body(Map.of("message", "找不到這個帳號"));
    }

    @ExceptionHandler(MissingUserException.class)
    public ResponseEntity<Map<String, String>> handleMissingUser(MissingUserException ex) {
        return ResponseEntity.status(401).body(Map.of("message", ex.getMessage()));
    }
}
