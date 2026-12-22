package ntou.cs.secondhandbook.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Document(collection = "deliveryMessages")
@CompoundIndex(name = "idx_ref_created", def = "{'refType': 1, 'refId': 1, 'createdAt': 1}")
public class DeliveryMessage {

    public enum RefType {
        ORDER,
        LISTING
    }

    @Id
    private String id;

    private RefType refType;      // ORDER 或 LISTING
    private String refId;         // 對應的 orderId 或 listingId

    private String senderId;      // 發送者使用者 ID
    private String receiverId;    // 接收者使用者 ID

    private String content;       // 必填，建立後不可修改
    private boolean read = false; // 接收者是否已讀
    private Instant createdAt = Instant.now();

    public DeliveryMessage() {}

    // Getters & Setters（若專案有用 Lombok 可改用 @Data）
    public String getId() { return id; }
    public RefType getRefType() { return refType; }
    public void setRefType(RefType refType) { this.refType = refType; }
    public String getRefId() { return refId; }
    public void setRefId(String refId) { this.refId = refId; }
    public String getSenderId() { return senderId; }
    public void setSenderId(String senderId) { this.senderId = senderId; }
    public String getReceiverId() { return receiverId; }
    public void setReceiverId(String receiverId) { this.receiverId = receiverId; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
    public boolean isRead() { return read; }
    public void setRead(boolean read) { this.read = read; }
    public Instant getCreatedAt() { return createdAt; }
}