package ntou.cs.secondhandbook.controller;

import ntou.cs.secondhandbook.model.DeliveryMessage;
import ntou.cs.secondhandbook.model.DeliveryMessage.RefType;
import ntou.cs.secondhandbook.model.SendMessageRequest;
import ntou.cs.secondhandbook.service.DeliveryMessageService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/messages")
public class DeliveryMessageController {

    private final DeliveryMessageService service;

    public DeliveryMessageController(DeliveryMessageService service) {
        this.service = service;
    }

    /** 傳送訊息（發送後不可修改或刪除） */
    @PostMapping
    public ResponseEntity<DeliveryMessage> send(
            @RequestHeader("X-User-Id") String currentUserId,
            @RequestBody SendMessageRequest request) {
        DeliveryMessage saved = service.sendMessage(currentUserId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    /** 取得特定訂單或書籍刊登的對話紀錄 */
    @GetMapping
    public List<DeliveryMessage> list(
            @RequestParam RefType refType,
            @RequestParam String refId) {
        return service.getConversation(refType, refId);
    }

    /** 打開對話視窗時，將對方傳來的新訊息標記為已讀 */
    @PostMapping("/read")
    public Map<String, Object> markRead(
            @RequestHeader("X-User-Id") String currentUserId,
            @RequestParam RefType refType,
            @RequestParam String refId) {
        int updated = service.markConversationAsRead(refType, refId, currentUserId);
        return Map.of("markedReadCount", updated);
    }

    /** 頂端導覽列未讀數量查詢 */
    @GetMapping("/unread-count")
    public Map<String, Long> unreadCount(@RequestHeader("X-User-Id") String currentUserId) {
        return Map.of("unreadCount", service.getUnreadCount(currentUserId));
    }
}