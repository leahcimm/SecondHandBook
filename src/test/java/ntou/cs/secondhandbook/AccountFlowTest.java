package ntou.cs.secondhandbook;

import com.fasterxml.jackson.databind.ObjectMapper;
import ntou.cs.secondhandbook.model.Book;
import ntou.cs.secondhandbook.model.LoginUser;
import ntou.cs.secondhandbook.model.Order;
import ntou.cs.secondhandbook.model.OrderForm;
import ntou.cs.secondhandbook.model.User;
import ntou.cs.secondhandbook.service.OrderService;
import ntou.cs.secondhandbook.service.UserService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// T22：US08 停用帳號。真的登入拿 Session，從 API 到真的 MongoDB 整條走過。
// 用獨立的資料庫 secondhandbook_accountflowtest，測完整個刪掉。
@SpringBootTest(properties = {
        "spring.data.mongodb.uri=mongodb://localhost:27017",
        "spring.data.mongodb.database=secondhandbook_accountflowtest",
        "app.mongodb.transactions=false"})
@AutoConfigureMockMvc
class AccountFlowTest {

    private static final String PASSWORD = "secret123";
    private static final String REASON = "刊登與課程無關的商品";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MongoTemplate mongo;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private UserService userService;

    @Autowired
    private OrderService orderService;

    private User admin;
    private User seller;
    private User buyer;

    @BeforeEach
    void accounts() {
        mongo.remove(new Query(), Order.class);
        mongo.remove(new Query(), Book.class);
        mongo.remove(new Query(), User.class);
        admin = account("管理員", "boss", User.ROLE_ADMIN);
        seller = account("阿明", "seller", null);
        buyer = account("小美", "buyer", null);
    }

    @AfterAll
    static void dropDatabase(@Autowired MongoTemplate mongo) {
        mongo.getDb().drop();
    }

    private User account(String name, String mail, String role) {
        User u = new User();
        u.setName(name);
        u.setEmail(mail + "@mail.ntou.edu.tw");
        u.setPasswordHash(passwordEncoder.encode(PASSWORD));
        u.setContact("IG " + name);
        u.setRole(role);
        u.setCreatedAt(LocalDateTime.now());
        return mongo.save(u);
    }

    private Book book(User owner, String status) {
        Book b = new Book();
        b.setTitle("資料結構");
        b.setAuthor("Horowitz");
        b.setSubject("資料結構");
        b.setConditionGrade("良好");
        b.setPrice(250);
        b.setSellerId(owner.getId());
        b.setSellerName(owner.getName());
        b.setStatus(status);
        return mongo.save(b);
    }

    private Order order(User from, User to, String status) {
        Order o = new Order();
        o.setBuyerId(from.getId());
        o.setSellerId(to.getId());
        o.setItems(List.of());
        o.setStatus(status);
        return mongo.save(o);
    }

    private ResultActions login(User who, String password) throws Exception {
        return mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .param("email", who.getEmail()).param("password", password));
    }

    private MockHttpSession session(User who) throws Exception {
        return (MockHttpSession) login(who, PASSWORD).andExpect(status().isOk()).andReturn().getRequest().getSession();
    }

    private ResultActions call(HttpMethod method, MockHttpSession session, String url, Object body) throws Exception {
        var request = request(method, url);
        if (session != null) {
            request.session(session);
        }
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        return mockMvc.perform(request);
    }

    private ResultActions disable(MockHttpSession who, User target, String reason) throws Exception {
        return call(HttpMethod.POST, who, "/api/admin/users/" + target.getId() + "/disable", Map.of("reason", reason));
    }

    private ResultActions enable(MockHttpSession who, User target) throws Exception {
        return call(HttpMethod.POST, who, "/api/admin/users/" + target.getId() + "/enable", null);
    }

    private User stored(User u) {
        return mongo.findById(u.getId(), User.class);
    }

    private String statusOf(Order o) {
        return mongo.findById(o.getId(), Order.class).getStatus();
    }

    private Map<String, Object> orderBody(Book b) {
        return Map.of("bookIds", List.of(b.getId()), "bookVersions", Map.of(b.getId(), b.getVersion()), "deliveryMethod", "面交");
    }

    // ===== 登入 =====

    @Test
    void 停用後_密碼正確才顯示已停用和原因_密碼錯誤的訊息和平常一樣() throws Exception {
        disable(session(admin), seller, "  " + REASON + " ").andExpect(status().isOk())
                .andExpect(jsonPath("$.disabled").value(true))
                .andExpect(jsonPath("$.disabledReason").value(REASON));

        login(seller, PASSWORD).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("帳號已停用，原因：" + REASON));
        login(seller, "wrong-password").andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Email 或密碼錯誤"));

        enable(session(admin), seller).andExpect(status().isOk()).andExpect(jsonPath("$.disabled").value(false));
        login(seller, PASSWORD).andExpect(status().isOk());
        assertNull(stored(seller).getDisabledReason());
    }

    @Test
    void 已登入的人被停用_下一次刊登下單都被擋_狀態失效() throws Exception {
        Book target = book(seller, Book.STATUS_ON_SALE);
        MockHttpSession buyerSession = session(buyer);
        MockHttpSession second = session(buyer);
        call(HttpMethod.GET, buyerSession, "/api/auth/me", null).andExpect(status().isOk());
        disable(session(admin), buyer, REASON).andExpect(status().isOk());

        call(HttpMethod.POST, buyerSession, "/api/orders", orderBody(target)).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("帳號已停用"));
        assertTrue(buyerSession.isInvalid());
        assertEquals(0, mongo.count(new Query(), Order.class));

        mockMvc.perform(multipart("/api/books")
                        .file(new MockMultipartFile("image", "c.jpg", "image/jpeg", new byte[]{1}))
                        .param("title", "微積分").param("author", "Stewart").param("subject", "微積分")
                        .param("conditionGrade", "良好").param("price", "100").session(second))
                .andExpect(status().isUnauthorized());
        assertEquals(1, mongo.count(new Query(), Book.class));
    }

    @Test
    void 停用時還帶著登入狀態看公開列表_當成沒登入_看不到賣家聯絡方式() throws Exception {
        Book b = book(seller, Book.STATUS_ON_SALE);
        b.setSellerContact("IG 阿明");
        mongo.save(b);
        MockHttpSession buyerSession = session(buyer);
        disable(session(admin), buyer, REASON).andExpect(status().isOk());
        call(HttpMethod.GET, buyerSession, "/api/books", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].sellerContact").isEmpty());
    }

    // ===== 停用 API =====

    @ParameterizedTest
    @ValueSource(strings = {"", "  ", "\n\t"})
    void 原因留白_要求補填_帳號狀態不變(String reason) throws Exception {
        disable(session(admin), seller, reason).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("請填寫停用原因"));
        assertFalse(stored(seller).isDisabled());
    }

    @Test
    void 沒有內容或原因超過200字_回400() throws Exception {
        MockHttpSession s = session(admin);
        call(HttpMethod.POST, s, "/api/admin/users/" + seller.getId() + "/disable", null)
                .andExpect(status().isBadRequest());
        disable(s, seller, "字".repeat(201)).andExpect(status().isBadRequest());
        assertFalse(stored(seller).isDisabled());
    }

    @Test
    void 一般使用者回403_沒登入回401_帳號狀態不變() throws Exception {
        MockHttpSession s = session(buyer);
        disable(s, seller, REASON).andExpect(status().isForbidden());
        enable(s, seller).andExpect(status().isForbidden());
        call(HttpMethod.GET, s, "/api/admin/users", null).andExpect(status().isForbidden());
        disable(null, seller, REASON).andExpect(status().isUnauthorized());
        assertFalse(stored(seller).isDisabled());
    }

    @Test
    void 不能停用管理員_包括自己() throws Exception {
        User other = account("管理員二", "boss2", User.ROLE_ADMIN);
        MockHttpSession s = session(admin);
        for (User target : List.of(admin, other)) {
            disable(s, target, REASON).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("不能停用管理員帳號"));
            assertFalse(stored(target).isDisabled());
        }
    }

    @Test
    void 重複停用不會蓋掉原因_沒停用不能恢復_找不到帳號404() throws Exception {
        MockHttpSession s = session(admin);
        disable(s, seller, REASON).andExpect(status().isOk());
        disable(s, seller, "別的原因").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("這個帳號已經停用"));
        assertEquals(REASON, stored(seller).getDisabledReason());
        enable(s, buyer).andExpect(status().isBadRequest());
        call(HttpMethod.POST, s, "/api/admin/users/nobody/enable", null).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("找不到這個帳號"));
    }

    @Test
    void 帳號清單不含密碼雜湊() throws Exception {
        call(HttpMethod.GET, session(admin), "/api/admin/users", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(content().string(not(containsString("$2"))))
                .andExpect(content().string(not(containsString("password"))));
    }

    @Test
    void 被停用的Email變成管理員時_啟動會恢復() {
        userService.disable(seller.getId(), REASON);
        userService.ensureAdmin(seller.getEmail(), PASSWORD, "管理員", "平台");
        assertFalse(stored(seller).isDisabled());
    }

    // ===== 書 =====

    @Test
    void 停用賣家後_列表_同書比較_詳細頁都看不到_也不能下單_恢復後照舊() throws Exception {
        User sellerB = account("阿華", "sellerb", null);
        Book hidden = book(seller, Book.STATUS_ON_SALE);
        Book reserved = book(seller, Book.STATUS_RESERVED);
        Book visible = book(sellerB, Book.STATUS_ON_SALE);
        MockHttpSession a = session(admin);
        MockHttpSession b = session(buyer);

        disable(a, seller, REASON).andExpect(status().isOk());
        for (String query : List.of("", "?keyword=資料", "?subject=資料結構", "?keyword=資料&subject=資料結構")) {
            call(HttpMethod.GET, null, "/api/books" + query, null).andExpect(jsonPath("$.length()").value(1))
                    .andExpect(jsonPath("$[0].id").value(visible.getId()));
        }
        call(HttpMethod.GET, null, "/api/books/" + visible.getId() + "/similar", null)
                .andExpect(jsonPath("$.length()").value(0));
        call(HttpMethod.GET, b, "/api/books/" + hidden.getId(), null).andExpect(status().isNotFound());
        call(HttpMethod.GET, a, "/api/books/" + hidden.getId(), null).andExpect(status().isOk());
        call(HttpMethod.GET, b, "/api/books/" + reserved.getId(), null).andExpect(status().isOk());
        call(HttpMethod.POST, b, "/api/orders", orderBody(hidden)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("這位賣家目前無法交易，不能下單"));
        assertEquals(Book.STATUS_ON_SALE, mongo.findById(hidden.getId(), Book.class).getStatus());

        enable(a, seller).andExpect(status().isOk());
        call(HttpMethod.GET, null, "/api/books", null).andExpect(jsonPath("$.length()").value(2));
        call(HttpMethod.GET, null, "/api/books/" + visible.getId() + "/similar", null)
                .andExpect(jsonPath("$.length()").value(1));
        call(HttpMethod.POST, b, "/api/orders", orderBody(hidden)).andExpect(status().isCreated());
    }

    // ===== 訂單 =====

    @Test
    void 停用時_買的和賣的待回覆訂單都取消_其他狀態和別人的訂單不動() throws Exception {
        User other = account("路人", "other", null);
        Order asSeller = order(buyer, seller, Order.STATUS_WAITING_SELLER);
        Order asBuyer = order(seller, other, Order.STATUS_WAITING_SELLER);
        Order toDeliver = order(buyer, seller, Order.STATUS_TO_DELIVER);
        Order completed = order(buyer, seller, Order.STATUS_COMPLETED);
        Order unrelated = order(buyer, other, Order.STATUS_WAITING_SELLER);

        disable(session(admin), seller, REASON).andExpect(status().isOk());

        assertEquals(Order.STATUS_CANCELLED, statusOf(asSeller));
        assertEquals(Order.STATUS_CANCELLED, statusOf(asBuyer));
        assertEquals(Order.STATUS_TO_DELIVER, statusOf(toDeliver));
        assertEquals(Order.STATUS_COMPLETED, statusOf(completed));
        assertEquals(Order.STATUS_WAITING_SELLER, statusOf(unrelated));

        // 待交付的訂單，對方還能自己確認收到
        call(HttpMethod.POST, session(buyer), "/api/orders/" + toDeliver.getId() + "/confirm", null)
                .andExpect(status().isOk());
    }

    // 下單和停用同時發生：不管誰先，最後都不能留下「待賣家回覆」的訂單
    @RepeatedTest(20)
    void 停用賣家的同時有人下單_不會留下待回覆的訂單() throws Exception {
        Book b = book(seller, Book.STATUS_ON_SALE);
        OrderForm form = new OrderForm();
        form.setBookIds(List.of(b.getId()));
        form.setBookVersions(Map.of(b.getId(), b.getVersion()));
        form.setDeliveryMethod(Order.DELIVERY_FACE_TO_FACE);
        CyclicBarrier start = new CyclicBarrier(2);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<?> disabling = pool.submit(() -> {
                start.await();
                return userService.disable(seller.getId(), REASON);
            });
            Future<?> ordering = pool.submit(() -> {
                start.await();
                return orderService.createOrder(LoginUser.from(buyer), form);
            });
            disabling.get();
            try {
                ordering.get();
            } catch (java.util.concurrent.ExecutionException e) {
                assertInstanceOf(ntou.cs.secondhandbook.exception.InvalidOrderException.class, e.getCause());
            }
        } finally {
            pool.shutdownNow();
        }
        assertTrue(mongo.findAll(Order.class).stream()
                .allMatch(o -> Order.STATUS_CANCELLED.equals(o.getStatus())));
    }
}
