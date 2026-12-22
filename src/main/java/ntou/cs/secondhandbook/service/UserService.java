package ntou.cs.secondhandbook.service;

import ntou.cs.secondhandbook.exception.InvalidUserException;
import ntou.cs.secondhandbook.exception.UserNotFoundException;
import ntou.cs.secondhandbook.model.AccountSummary;
import ntou.cs.secondhandbook.model.LoginUser;
import ntou.cs.secondhandbook.model.RegisterForm;
import ntou.cs.secondhandbook.model.User;
import ntou.cs.secondhandbook.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

// US01 註冊帳號（FR-AC-01）、US08 停用帳號（FR-AD-02）。登入由 Spring Security 處理，見 config/SecurityConfig。
@Service
public class UserService {

    // 只收海大學生信箱（2026-11-17 Michael 決定）
    public static final String SCHOOL_EMAIL_DOMAIN = "@mail.ntou.edu.tw";

    static final int MIN_PASSWORD_LENGTH = 8;
    // BCrypt 只看前 72 個位元組，超過的部分會被忽略，所以直接擋下
    static final int MAX_PASSWORD_BYTES = 72;

    static final int MAX_DISABLE_REASON_LENGTH = 200;

    // 一般的 Email 格式：名稱@網域.後綴，不能有空白
    private static final Pattern EMAIL_FORMAT = Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private OrderService orderService;

    public LoginUser register(RegisterForm form) {
        if (isBlank(form.getName())) {
            throw new InvalidUserException("請填寫姓名");
        }
        if (isBlank(form.getEmail())) {
            throw new InvalidUserException("請填寫 Email");
        }
        String email = normalizeEmail(form.getEmail());
        if (!EMAIL_FORMAT.matcher(email).matches()) {
            throw new InvalidUserException("Email 格式不正確");
        }
        if (!email.endsWith(SCHOOL_EMAIL_DOMAIN)) {
            throw new InvalidUserException("請使用學校 Email（" + SCHOOL_EMAIL_DOMAIN + "）註冊");
        }
        String password = form.getPassword() == null ? "" : form.getPassword();
        if (password.length() < MIN_PASSWORD_LENGTH) {
            throw new InvalidUserException("密碼至少要 " + MIN_PASSWORD_LENGTH + " 個字元");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw new InvalidUserException("密碼太長，請在 " + MAX_PASSWORD_BYTES + " 個英數字元以內");
        }
        if (isBlank(form.getContact())) {
            throw new InvalidUserException("請填寫聯絡方式");
        }
        if (userRepository.existsByEmail(email)) {
            throw new InvalidUserException("這個 Email 已經註冊過");
        }

        User user = new User();
        user.setName(form.getName().trim());
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(password));
        user.setContact(form.getContact().trim());
        user.setCreatedAt(LocalDateTime.now());
        try {
            return LoginUser.from(userRepository.save(user));
        } catch (DuplicateKeyException e) {
            // 兩個人幾乎同時用同一個 Email 註冊：資料庫的唯一索引會擋下第二個
            throw new InvalidUserException("這個 Email 已經註冊過");
        }
    }

    // T06：程式啟動時確保有一個管理員帳號（2026-11-17 Michael 決定，帳號密碼在 application.properties）。
    // 沒有這個 Email 就建一個；已經有（例如有人先用這個 Email 註冊）就改成管理員，密碼也改成設定檔的，
    // 這樣登入頁顯示的帳號密碼一定能登入。回傳 true 代表這次新建了帳號。
    public boolean ensureAdmin(String email, String password, String name, String contact) {
        String normalized = normalizeEmail(email);
        User user = userRepository.findByEmail(normalized).orElse(null);
        boolean created = user == null;
        if (created) {
            user = new User();
            user.setEmail(normalized);
            user.setCreatedAt(LocalDateTime.now());
        }
        user.setName(name);
        user.setContact(contact);
        user.setRole(User.ROLE_ADMIN);
        // 這個 Email 如果原本是被停用的一般帳號，不恢復的話管理員會登不進來
        user.setDisabled(false);
        user.setDisabledReason(null);
        user.setDisabledAt(null);
        user.setPasswordHash(passwordEncoder.encode(password));
        userRepository.save(user);
        return created;
    }

    // ===== US08 停用帳號（只有管理員能呼叫，權限在 SecurityConfig 的 /api/admin/** 檢查） =====

    // 所有帳號，新註冊的在前
    public List<AccountSummary> findAccounts() {
        return userRepository.findAll().stream()
                .sorted(Comparator.comparing(User::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .map(AccountSummary::from)
                .toList();
    }

    // 停用：不能登入、已登入的立刻失效（SecurityConfig）、上架中的書不公開（BookService），
    // 「待賣家回覆」的訂單自動取消。「待交付」的訂單不動，由對方確認或取消。
    // 一定先停用、再取消訂單，而且不包成 Transaction：停用要馬上讓別人看到，
    // 同時送出的訂單才會在 OrderService.createOrder 的第二次檢查被擋下。
    public AccountSummary disable(String id, String reason) {
        if (isBlank(reason)) {
            throw new InvalidUserException("請填寫停用原因");
        }
        String trimmed = reason.trim();
        if (trimmed.length() > MAX_DISABLE_REASON_LENGTH) {
            throw new InvalidUserException("停用原因不可超過 " + MAX_DISABLE_REASON_LENGTH + " 字");
        }
        if (findUser(id).isAdmin()) {
            throw new InvalidUserException("不能停用管理員帳號");
        }
        if (userRepository.disableIf(id, trimmed, LocalDateTime.now()) == 0) {
            throw new InvalidUserException("這個帳號已經停用");
        }
        orderService.cancelWaitingOrdersOf(id);
        return AccountSummary.from(findUser(id));
    }

    // 恢復：可以再登入，上架中的書重新出現。停用時取消的訂單不會復原
    public AccountSummary enable(String id) {
        findUser(id);
        if (userRepository.enableIf(id) == 0) {
            throw new InvalidUserException("這個帳號沒有被停用");
        }
        return AccountSummary.from(findUser(id));
    }

    private User findUser(String id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new UserNotFoundException("User not found with id " + id));
    }

    // Email 不分大小寫，前後空白也去掉；登入時也用同樣的方式比對
    public static String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
