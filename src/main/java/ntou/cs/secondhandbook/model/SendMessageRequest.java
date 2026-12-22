package ntou.cs.secondhandbook.model;

public class SendMessageRequest {

    private DeliveryMessage.RefType refType;
    private String refId;
    private String receiverId;
    private String content;

    public SendMessageRequest() {}

    public DeliveryMessage.RefType getRefType() { return refType; }
    public void setRefType(DeliveryMessage.RefType refType) { this.refType = refType; }

    public String getRefId() { return refId; }
    public void setRefId(String refId) { this.refId = refId; }

    public String getReceiverId() { return receiverId; }
    public void setReceiverId(String receiverId) { this.receiverId = receiverId; }

    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
}