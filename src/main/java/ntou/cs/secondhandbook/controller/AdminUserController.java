package ntou.cs.secondhandbook.controller;

import ntou.cs.secondhandbook.model.AccountSummary;
import ntou.cs.secondhandbook.model.DisableForm;
import ntou.cs.secondhandbook.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

// US08 帳號管理（FR-AD-02）。只有管理員能用：沒登入回 401、不是管理員回 403（SecurityConfig）。
//   GET  /api/admin/users                所有帳號，新註冊的在前
//   POST /api/admin/users/{id}/disable   JSON {"reason":"..."}，停用；原因留白、已停用、對象是管理員都回 400
//   POST /api/admin/users/{id}/enable    恢復；沒被停用回 400
// 找不到帳號回 404。
@RestController
@RequestMapping("/api/admin/users")
public class AdminUserController {

    @Autowired
    private UserService userService;

    @GetMapping
    public List<AccountSummary> getAccounts() {
        return userService.findAccounts();
    }

    @PostMapping("/{id}/disable")
    public AccountSummary disable(@PathVariable String id, @RequestBody(required = false) DisableForm form) {
        return userService.disable(id, form == null ? null : form.reason());
    }

    @PostMapping("/{id}/enable")
    public AccountSummary enable(@PathVariable String id) {
        return userService.enable(id);
    }
}
