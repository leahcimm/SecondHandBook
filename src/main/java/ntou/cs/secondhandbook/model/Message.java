package ntou.cs.secondhandbook.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;

// 訂單的買家和賣家互傳的一則訊息（US06、FR-MS-01）。送出後不能修改或刪除，只有「是否已讀」會變
@Document(collection = "messages")
@CompoundIndex(name = "order_time", def = "{'orderId': 1, 'createdAt': 1}")
@CompoundIndex(name = "receiver_unread", def = "{'receiverId': 1, 'read': 1}")
public class Message {

    public static final int MAX_LENGTH = 500;

    @Id
    private String id;
    private String orderId;
    private String senderId;
    private String senderName;      // 傳送者姓名，只拿來顯示
    private String receiverId;      // 訂單的另一方，用來算未讀數
    private String content;
    private LocalDateTime createdAt;
    private boolean read;           // 收訊者打開對話後變 true

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getOrderId() {
        return orderId;
    }

    public void setOrderId(String orderId) {
        this.orderId = orderId;
    }

    public String getSenderId() {
        return senderId;
    }

    public void setSenderId(String senderId) {
        this.senderId = senderId;
    }

    public String getSenderName() {
        return senderName;
    }

    public void setSenderName(String senderName) {
        this.senderName = senderName;
    }

    public String getReceiverId() {
        return receiverId;
    }

    public void setReceiverId(String receiverId) {
        this.receiverId = receiverId;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public boolean isRead() {
        return read;
    }

    public void setRead(boolean read) {
        this.read = read;
    }
}
