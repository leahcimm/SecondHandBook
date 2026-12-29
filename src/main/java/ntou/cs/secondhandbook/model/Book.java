package ntou.cs.secondhandbook.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;
import java.util.List;

@Document(collection = "books") //每本刊登的書有哪些欄位
public class Book {

    // 書籍狀態，見需求文件第 6 章「書籍狀態」
    public static final String STATUS_PENDING = "待審核";
    public static final String STATUS_ON_SALE = "上架中";
    public static final String STATUS_RESERVED = "保留中"; // 賣家接受訂單後，其他人不能下單
    public static final String STATUS_SOLD = "已售出";     // 買家確認收到後
    public static final String STATUS_REJECTED = "已退回"; // 管理員退回（US07），買家看不到，賣家看得到原因
    public static final String STATUS_DELISTED = "已下架"; // 賣家自己下架（US10），買家看不到，修改後可重新送審

    // 書況五級（由新到舊），刊登時必選一個；排序「依書況」也照這個順序
    public static final List<String> CONDITION_GRADES = List.of("全新", "近全新", "良好", "普通", "有缺損");

    @Id
    private String id;
    private String title;        // 書名（必填）
    private String author;       // 作者（必填；T13 以前刊登的書可能是 null）
    private String edition;      // 版次（選填，例如「第 4 版」），沒填是 null
    private String subject;      // 科目（必填）
    private String conditionGrade; // 書況等級（必選，CONDITION_GRADES 其中一個）
    private String condition;    // 書況描述（選填，補充等級以外的細節）
    private int price;           // 售價，正整數（必填）
    private boolean shippable;   // 是否可寄送；校內面交一律可以，不用另外存
    private Integer shippingFee; // 運費，0 以上的整數；不可寄送時為 null
    private String imageUrl;     // 照片網址（必填）
    private String sellerId;     // 賣家的使用者編號（T05），用來判斷誰是賣家；不放 Email，因為列表不用登入就看得到
    private String sellerName;   // 賣家姓名，刊登時從帳號帶入（T05），只拿來顯示
    private String sellerContact;// 賣家聯絡方式，刊登時從帳號帶入（T05）
    private String status;       // 刊登狀態，預設「待審核」，管理員核准後「上架中」、退回後「已退回」（US07）
    private String rejectReason; // 退回原因（US07），只有「已退回」的書有
    private LocalDateTime reviewedAt; // 管理員核准或退回的時間
    private LocalDateTime createdAt;
    // 內容的版本（T32）：賣家每修改一次加 1，審核、保留、下架等狀態改變不加。買家下單時用來確認看到的是最新內容。
    // 只由 BookRepositoryCustomImpl 的 $inc 增加；T32 以前的書在資料庫沒有這個欄位，讀出來是 0
    private int version;

    // Getters and setters for all fields

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getAuthor() {
        return author;
    }

    public void setAuthor(String author) {
        this.author = author;
    }

    public String getEdition() {
        return edition;
    }

    public void setEdition(String edition) {
        this.edition = edition;
    }

    public String getSubject() {
        return subject;
    }

    public void setSubject(String subject) {
        this.subject = subject;
    }

    public String getConditionGrade() {
        return conditionGrade;
    }

    public void setConditionGrade(String conditionGrade) {
        this.conditionGrade = conditionGrade;
    }

    public String getCondition() {
        return condition;
    }

    public void setCondition(String condition) {
        this.condition = condition;
    }

    public int getPrice() {
        return price;
    }

    public void setPrice(int price) {
        this.price = price;
    }

    public boolean isShippable() {
        return shippable;
    }

    public void setShippable(boolean shippable) {
        this.shippable = shippable;
    }

    public Integer getShippingFee() {
        return shippingFee;
    }

    public void setShippingFee(Integer shippingFee) {
        this.shippingFee = shippingFee;
    }

    public String getImageUrl() {
        return imageUrl;
    }

    public void setImageUrl(String imageUrl) {
        this.imageUrl = imageUrl;
    }

    public String getSellerId() {
        return sellerId;
    }

    public void setSellerId(String sellerId) {
        this.sellerId = sellerId;
    }

    public String getSellerName() {
        return sellerName;
    }

    public void setSellerName(String sellerName) {
        this.sellerName = sellerName;
    }

    public String getSellerContact() {
        return sellerContact;
    }

    public void setSellerContact(String sellerContact) {
        this.sellerContact = sellerContact;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getRejectReason() {
        return rejectReason;
    }

    public void setRejectReason(String rejectReason) {
        this.rejectReason = rejectReason;
    }

    public LocalDateTime getReviewedAt() {
        return reviewedAt;
    }

    public void setReviewedAt(LocalDateTime reviewedAt) {
        this.reviewedAt = reviewedAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public int getVersion() {
        return version;
    }

    public void setVersion(int version) {
        this.version = version;
    }
}
