package ntou.cs.secondhandbook.model;

import java.time.LocalDateTime;

// 帳號管理頁的一列（US08），不含密碼雜湊
public record AccountSummary(String id, String name, String email, boolean admin, LocalDateTime createdAt,
                             boolean disabled, String disabledReason, LocalDateTime disabledAt) {

    public static AccountSummary from(User user) {
        return new AccountSummary(user.getId(), user.getName(), user.getEmail(), user.isAdmin(), user.getCreatedAt(),
                user.isDisabled(), user.getDisabledReason(), user.getDisabledAt());
    }
}
