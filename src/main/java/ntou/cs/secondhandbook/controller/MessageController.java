package ntou.cs.secondhandbook.controller;

import ntou.cs.secondhandbook.model.Conversation;
import ntou.cs.secondhandbook.model.Message;
import ntou.cs.secondhandbook.model.MessageForm;
import ntou.cs.secondhandbook.model.ReadForm;
import ntou.cs.secondhandbook.model.UnreadCount;
import ntou.cs.secondhandbook.service.MessageService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

// 訂單訊息 API（US06）。都要登入（SecurityConfig 的 /api/**）。
// 錯誤：400 內容不對或訂單已結束、401 沒登入、403 不是該訂單的買家／賣家、404 找不到訂單
@RestController
@RequestMapping("/api")
public class MessageController {

    @Autowired
    private MessageService messageService;

    @Autowired
    private CurrentUser currentUser;

    @GetMapping("/orders/{orderId}/messages")
    public Conversation getConversation(@PathVariable String orderId) {
        return messageService.getConversation(currentUser.get(), orderId);
    }

    @PostMapping("/orders/{orderId}/messages")
    public ResponseEntity<Message> send(@PathVariable String orderId, @RequestBody MessageForm form) {
        Message message = messageService.send(currentUser.get(), orderId, form.content());
        return ResponseEntity.status(HttpStatus.CREATED).body(message);
    }

    // 標成已讀，回傳更新後的未讀數
    @PostMapping("/orders/{orderId}/messages/read")
    public UnreadCount markRead(@PathVariable String orderId, @RequestBody ReadForm form) {
        return messageService.markRead(currentUser.get(), orderId, form.messageIds());
    }

    @GetMapping("/messages/unread")
    public UnreadCount countUnread() {
        return messageService.countUnread(currentUser.get());
    }
}
