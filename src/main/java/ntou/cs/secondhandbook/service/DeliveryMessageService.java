package ntou.cs.secondhandbook.service;

import ntou.cs.secondhandbook.model.DeliveryMessage;
import ntou.cs.secondhandbook.model.DeliveryMessage.RefType;
import ntou.cs.secondhandbook.model.SendMessageRequest;
import ntou.cs.secondhandbook.repository.DeliveryMessageRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class DeliveryMessageService {

    private final DeliveryMessageRepository repository;

    public DeliveryMessageService(DeliveryMessageRepository repository) {
        this.repository = repository;
    }

    public DeliveryMessage sendMessage(String senderId, SendMessageRequest req) {
        if (senderId == null || senderId.isBlank()) {
            throw new IllegalArgumentException("必須指定發送者");
        }
        if (req == null) {
            throw new IllegalArgumentException("訊息資料不可為空");
        }
        if (req.getRefType() == null) {
            throw new IllegalArgumentException("必須指定綁定類型（ORDER 或 LISTING）");
        }
        if (req.getRefId() == null || req.getRefId().isBlank()) {
            throw new IllegalArgumentException("必須指定訂單或書籍刊登 ID");
        }
        if (req.getReceiverId() == null || req.getReceiverId().isBlank()) {
            throw new IllegalArgumentException("必須指定接收者");
        }
        if (req.getContent() == null || req.getContent().trim().isEmpty()) {
            throw new IllegalArgumentException("訊息內容不可為空");
        }

        String trimmed = req.getContent().trim();
        if (trimmed.length() > 500) {
            throw new IllegalArgumentException("訊息長度不可超過 500 字");
        }
        if (senderId.equals(req.getReceiverId())) {
            throw new IllegalArgumentException("不可傳送訊息給自己");
        }

        DeliveryMessage msg = new DeliveryMessage();
        msg.setRefType(req.getRefType());
        msg.setRefId(req.getRefId().trim());
        msg.setSenderId(senderId.trim());
        msg.setReceiverId(req.getReceiverId().trim());
        msg.setContent(trimmed);
        msg.setRead(false);
        return repository.save(msg);
    }

    public List<DeliveryMessage> getConversation(RefType refType, String refId) {
        if (refType == null || refId == null || refId.isBlank()) {
            throw new IllegalArgumentException("必須指定綁定類型與 ID");
        }
        return repository.findByRefTypeAndRefIdOrderByCreatedAtAsc(refType, refId.trim());
    }

    public int markConversationAsRead(RefType refType, String refId, String currentUserId) {
        if (currentUserId == null || currentUserId.isBlank()) {
            throw new IllegalArgumentException("必須指定目前使用者");
        }
        if (refType == null || refId == null || refId.isBlank()) {
            throw new IllegalArgumentException("必須指定綁定類型與 ID");
        }
        List<DeliveryMessage> unread = repository
                .findByRefTypeAndRefIdAndReceiverIdAndReadFalse(refType, refId.trim(), currentUserId.trim());
        unread.forEach(m -> m.setRead(true));
        repository.saveAll(unread);
        return unread.size();
    }

    public long getUnreadCount(String currentUserId) {
        if (currentUserId == null || currentUserId.isBlank()) {
            throw new IllegalArgumentException("必須指定目前使用者");
        }
        return repository.countByReceiverIdAndReadFalse(currentUserId.trim());
    }
}