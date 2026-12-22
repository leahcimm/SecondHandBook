package ntou.cs.secondhandbook.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;

// 使用者帳號（US01、FR-AC-01）。Email 就是登入帳號，只收 @mail.ntou.edu.tw（PLAN 技術決定）。
// 密碼只存 BCrypt 雜湊（NFR-03）。這個類別不直接回給前端，回給前端用 LoginUser（不含密碼）。
@Document(collection = "users")
public class User {

    @Id
    private String id;
    private String name;          // 姓名，刊登書籍時當作賣家名稱
    @Indexed(unique = true)
    private String email;         // 學校 Email，存小寫
    private String passwordHash;  // BCrypt 雜湊，資料庫裡不會有明碼
    private String contact;       // 聯絡方式，刊登書籍時當作賣家聯絡方式
    private String role;          // 角色（T06）："ADMIN" 是管理員；一般使用者是 null。只在後端設定，註冊不能指定
    private LocalDateTime createdAt;
    // 停用（US08）。只用 UserRepository 的 disableIf、enableIf 改，舊帳號沒有這些欄位，等於沒停用
    private boolean disabled;
    private String disabledReason;   // 停用原因，登入時顯示給本人；恢復後清掉
    private LocalDateTime disabledAt;

    public static final String ROLE_ADMIN = "ADMIN";

    public boolean isAdmin() {
        return ROLE_ADMIN.equals(role);
    }

    public boolean isDisabled() {
        return disabled;
    }

    public void setDisabled(boolean disabled) {
        this.disabled = disabled;
    }

    public String getDisabledReason() {
        return disabledReason;
    }

    public void setDisabledReason(String disabledReason) {
        this.disabledReason = disabledReason;
    }

    public LocalDateTime getDisabledAt() {
        return disabledAt;
    }

    public void setDisabledAt(LocalDateTime disabledAt) {
        this.disabledAt = disabledAt;
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public String getContact() {
        return contact;
    }

    public void setContact(String contact) {
        this.contact = contact;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
