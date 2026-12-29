package ntou.cs.secondhandbook;

import ntou.cs.secondhandbook.model.Book;
import ntou.cs.secondhandbook.model.LoginUser;
import ntou.cs.secondhandbook.model.Order;
import ntou.cs.secondhandbook.model.OrderForm;
import ntou.cs.secondhandbook.service.AccountDetails;
import ntou.cs.secondhandbook.service.BookService;
import ntou.cs.secondhandbook.service.OrderService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// T13：US09 詳細頁、US10 下架、FR-BK-06 修改、照片存資料庫。從 API 到真的 MongoDB 整條走過。
// 用獨立的資料庫 secondhandbook_bookflowtest，測完整個刪掉，不會碰到平常用的 secondhandbook。
// 預設用本機 MongoDB、不開 Transaction。要在 replica set 上測 Transaction，就設 TX_TEST_MONGODB_URI 和 TX_TEST_TRANSACTIONS=true
@SpringBootTest(properties = {
        "spring.data.mongodb.uri=${TX_TEST_MONGODB_URI:mongodb://localhost:27017}",
        "spring.data.mongodb.database=secondhandbook_bookflowtest",
        "app.mongodb.transactions=${TX_TEST_TRANSACTIONS:false}"})
@AutoConfigureMockMvc
class BookFlowTest {

    private static final LoginUser SELLER = new LoginUser("uA", "阿明", "ua@mail.ntou.edu.tw", "IG 阿明");
    private static final LoginUser SELLER_B = new LoginUser("uB", "阿華", "ub@mail.ntou.edu.tw", "IG 阿華");
    private static final LoginUser SELLER_C = new LoginUser("uC", "阿芳", "uc@mail.ntou.edu.tw", "IG 阿芳");
    private static final LoginUser BUYER = new LoginUser("u1", "小美", "u1@mail.ntou.edu.tw", "IG 小美");
    private static final byte[] PHOTO = {1, 2, 3, 4};

    @TempDir
    static Path uploadDir;

    @DynamicPropertySource
    static void uploadPath(DynamicPropertyRegistry registry) {
        registry.add("upload.path", () -> uploadDir.toString());
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MongoTemplate mongo;

    @Autowired
    private OrderService orderService;

    @Autowired
    private BookService bookService;

    @BeforeEach
    void clean() {
        mongo.remove(new org.springframework.data.mongodb.core.query.Query(), Order.class);
        mongo.remove(new org.springframework.data.mongodb.core.query.Query(), Book.class);
    }

    @AfterAll
    static void dropDatabase(@Autowired MongoTemplate mongo) {
        mongo.getDb().drop();
    }

    private Book stored(LoginUser seller, String title, String author, String edition, int price, String status) {
        Book b = new Book();
        b.setTitle(title);
        b.setAuthor(author);
        b.setEdition(edition);
        b.setSubject("資料結構");
        b.setConditionGrade("良好");
        b.setPrice(price);
        b.setImageUrl("/uploads/old.jpg");
        b.setSellerId(seller.id());
        b.setSellerName(seller.name());
        b.setSellerContact(seller.contact());
        b.setStatus(status);
        return mongo.save(b);
    }

    private Book stored(String status) {
        return stored(SELLER, "資料結構", "Horowitz", "第 2 版", 250, status);
    }

    private Order order(String... bookIds) {
        OrderForm form = new OrderForm();
        form.setBookIds(List.of(bookIds));
        form.setBookVersions(Arrays.stream(bookIds).collect(Collectors.toMap(id -> id, id -> book(id).getVersion())));
        form.setDeliveryMethod(Order.DELIVERY_FACE_TO_FACE);
        return orderService.createOrder(BUYER, form);
    }

    private Book book(String id) {
        return mongo.findById(id, Book.class);
    }

    private Order savedOrder(String id) {
        return mongo.findById(id, Order.class);
    }

    private ResultActions delist(LoginUser who, String id) throws Exception {
        return mockMvc.perform(post("/api/books/" + id + "/delist").with(user(new AccountDetails(who, null))));
    }

    private MockMultipartHttpServletRequestBuilder form(HttpMethod method, String url, LoginUser who, String price) {
        MockMultipartHttpServletRequestBuilder request = multipart(method, url);
        request.param("title", "資料結構").param("author", "Horowitz").param("edition", "第 3 版")
                .param("subject", "資料結構").param("conditionGrade", "普通").param("price", price)
                .with(user(new AccountDetails(who, null)));
        return request;
    }

    private ResultActions edit(LoginUser who, String id, String price) throws Exception {
        return mockMvc.perform(form(HttpMethod.PUT, "/api/books/" + id, who, price));
    }

    // ===== US09 =====

    @Test
    void 三位賣家賣同一本書_列出另外兩位_便宜的在前() throws Exception {
        Book mine = stored(SELLER, "Data Structures", "Horowitz", "2e", 250, "上架中");
        stored(SELLER_B, " data structures ", "HOROWITZ", "2E", 300, "上架中"); // 忽略大小寫和前後空白
        stored(SELLER_C, "Data Structures", "Horowitz", "2e", 200, "上架中");

        mockMvc.perform(get("/api/books/" + mine.getId() + "/similar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].price").value(200))
                .andExpect(jsonPath("$[0].sellerName").value("阿芳"))
                .andExpect(jsonPath("$[0].conditionGrade").value("良好"))
                .andExpect(jsonPath("$[1].price").value(300));
    }

    @Test
    void 版次或作者不同_沒填版次_不是上架中_自己的另一本_都不算() throws Exception {
        Book mine = stored("上架中");
        stored(SELLER_B, "資料結構", "Horowitz", "第 3 版", 200, "上架中");
        stored(SELLER_B, "資料結構", "Horowitz", null, 200, "上架中");
        stored(SELLER_B, "資料結構", "別人", "第 2 版", 200, "上架中");
        stored(SELLER_B, "資料結構習題", "Horowitz", "第 2 版", 200, "上架中");
        stored(SELLER_B, "資料結構", "Horowitz", "第 2 版", 200, "保留中");
        stored(SELLER, "資料結構", "Horowitz", "第 2 版", 200, "上架中");

        mockMvc.perform(get("/api/books/" + mine.getId() + "/similar"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void 都沒填版次_算同一本() throws Exception {
        Book mine = stored(SELLER, "資料結構", "Horowitz", null, 250, "上架中");
        stored(SELLER_B, "資料結構", "Horowitz", null, 200, "上架中");
        mockMvc.perform(get("/api/books/" + mine.getId() + "/similar")).andExpect(jsonPath("$.length()").value(1));
    }

    // ===== US10 =====

    @Test
    void 下架_列表找不到_別人看不到_賣家的刊登紀錄還在_待回覆訂單自動拒絕() throws Exception {
        Book book = stored("上架中");
        String orderId = order(book.getId()).getId();

        delist(SELLER, book.getId()).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("已下架"));

        mockMvc.perform(get("/api/books")).andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(get("/api/books/" + book.getId())).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/books/mine").with(user(new AccountDetails(SELLER, null))))
                .andExpect(jsonPath("$[0].status").value("已下架"));
        Order rejected = savedOrder(orderId);
        assertEquals("已拒絕", rejected.getStatus());
        assertEquals("賣家已下架：《資料結構》", rejected.getRejectReason());
    }

    @Test
    void 下架保留中的書_提示先處理訂單_書和訂單都不變() throws Exception {
        Book book = stored("上架中");
        String orderId = order(book.getId()).getId();
        orderService.accept(SELLER, orderId);

        delist(SELLER, book.getId()).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("處理訂單")));
        assertEquals("保留中", book(book.getId()).getStatus());
        assertEquals("待交付", savedOrder(orderId).getStatus());
    }

    @Test
    void 只有上架中的書能下架() throws Exception {
        for (String status : List.of("待審核", "已退回", "已售出", "已下架")) {
            Book book = stored(status);
            delist(SELLER, book.getId()).andExpect(status().isBadRequest());
            assertEquals(status, book(book.getId()).getStatus());
        }
    }

    @Test
    void 買家確認收到後_書變已售出_列表找不到() throws Exception {
        Book book = stored("上架中");
        String orderId = order(book.getId()).getId();
        orderService.accept(SELLER, orderId);
        orderService.confirmReceived(BUYER, orderId);
        assertEquals("已售出", book(book.getId()).getStatus());
        mockMvc.perform(get("/api/books")).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void 不是賣家本人_下架和修改都回403_書不變() throws Exception {
        Book book = stored("上架中");
        delist(BUYER, book.getId()).andExpect(status().isForbidden());
        edit(BUYER, book.getId(), "1").andExpect(status().isForbidden());
        assertEquals("上架中", book(book.getId()).getStatus());
        assertEquals(250, book(book.getId()).getPrice());
    }

    // ===== FR-BK-06 修改 =====

    @Test
    void 四種狀態可以修改_改完回待審核_退回原因清掉_沒選照片沿用原本的() throws Exception {
        for (String status : List.of("待審核", "上架中", "已退回", "已下架")) {
            Book book = stored(status);
            book.setRejectReason("書況描述不足");
            mongo.save(book);

            edit(SELLER, book.getId(), "180").andExpect(status().isOk());

            Book saved = book(book.getId());
            assertEquals("待審核", saved.getStatus(), status);
            assertEquals(180, saved.getPrice());
            assertEquals("第 3 版", saved.getEdition());
            assertNull(saved.getRejectReason());
            assertEquals("/uploads/old.jpg", saved.getImageUrl());
            assertEquals("uA", saved.getSellerId());
        }
    }

    @Test
    void 保留中和已售出不能修改() throws Exception {
        for (String status : List.of("保留中", "已售出")) {
            Book book = stored(status);
            edit(SELLER, book.getId(), "180").andExpect(status().isBadRequest());
            assertEquals(status, book(book.getId()).getStatus());
            assertEquals(250, book(book.getId()).getPrice());
        }
    }

    @Test
    void 修改上架中的書_待回覆訂單自動拒絕_資料有誤時都不變() throws Exception {
        Book book = stored("上架中");
        String orderId = order(book.getId()).getId();

        edit(SELLER, book.getId(), "-5").andExpect(status().isBadRequest());
        assertEquals("上架中", book(book.getId()).getStatus());
        assertEquals("待賣家回覆", savedOrder(orderId).getStatus());

        edit(SELLER, book.getId(), "180").andExpect(status().isOk());
        assertEquals("已拒絕", savedOrder(orderId).getStatus());
        assertTrue(savedOrder(orderId).getRejectReason().contains("《資料結構》"));
    }

    // ===== T32 版本編號：賣家改過內容，買家拿舊版本下單要擋下 =====

    // 直接讀資料庫裡的欄位，才分得出「沒有這個欄位」和「0」
    private Object rawVersion(String id) {
        return mongo.getCollection("books").find(new org.bson.Document("_id", new org.bson.types.ObjectId(id)))
                .first().get("version");
    }

    // T32 以前刊登的書沒有版本欄位
    private Book storedBeforeT32() {
        Book book = stored("上架中");
        mongo.getCollection("books").updateOne(new org.bson.Document("_id", new org.bson.types.ObjectId(book.getId())),
                new org.bson.Document("$unset", new org.bson.Document("version", "")));
        assertNull(rawVersion(book.getId()));
        return book;
    }

    // versions 是 JSON 物件裡的內容，例如 "\"id\":0"；null 代表整個欄位不送
    private ResultActions buy(String bookIds, String versions) throws Exception {
        String json = "{\"bookIds\":[" + bookIds + "],\"deliveryMethod\":\"面交\""
                + (versions == null ? "" : ",\"bookVersions\":{" + versions + "}") + "}";
        return mockMvc.perform(post("/api/orders").with(user(new AccountDetails(BUYER, null)))
                .contentType("application/json").content(json));
    }

    private ResultActions buy(Book book, int version) throws Exception {
        return buy(quoted(book), quoted(book) + ":" + version);
    }

    private static String quoted(Book book) {
        return "\"" + book.getId() + "\"";
    }

    private void approve(String id) {
        assertEquals("待審核", book(id).getStatus());
        bookService.approve(id);
    }

    private void assertRejectedAsChanged(ResultActions result) throws Exception {
        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("《資料結構》的資料已經更新")));
        assertEquals(0, mongo.findAll(Order.class).size());
    }

    @Test
    void 賣家每修改一次_版本加1_和內容一起寫入_查詢和修改的回應都看得到() throws Exception {
        Book book = stored("上架中");
        edit(SELLER, book.getId(), "180").andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));
        edit(SELLER, book.getId(), "170").andExpect(status().isOk()).andExpect(jsonPath("$.version").value(2));
        assertEquals(2, rawVersion(book.getId()));
        assertEquals(170, book(book.getId()).getPrice());

        approve(book.getId());
        mockMvc.perform(get("/api/books/" + book.getId())).andExpect(jsonPath("$.version").value(2));
        mockMvc.perform(get("/api/books")).andExpect(jsonPath("$[0].version").value(2));
    }

    @Test
    void 修改失敗_版本不變() throws Exception {
        Book book = stored("上架中");
        edit(SELLER, book.getId(), "180").andExpect(jsonPath("$.version").value(1));
        edit(SELLER, book.getId(), "-5").andExpect(status().isBadRequest());
        edit(BUYER, book.getId(), "1").andExpect(status().isForbidden());
        assertEquals(1, rawVersion(book.getId()));
    }

    @Test
    void 審核_退回_下架_接受_取消_確認收到_都不會改版本() throws Exception {
        Book book = stored("上架中");
        String id = book.getId();
        edit(SELLER, id, "180").andExpect(jsonPath("$.version").value(1));
        bookService.reject(id, "照片不清楚");
        assertEquals(1, rawVersion(id));
        edit(SELLER, id, "180").andExpect(jsonPath("$.version").value(2));
        approve(id);
        delist(SELLER, id).andExpect(status().isOk());
        assertEquals(2, rawVersion(id));
        edit(SELLER, id, "180").andExpect(jsonPath("$.version").value(3));
        approve(id);

        String cancelled = order(id).getId();
        orderService.accept(SELLER, cancelled);
        orderService.cancel(BUYER, cancelled);
        String completed = order(id).getId();
        orderService.accept(SELLER, completed);
        orderService.confirmReceived(BUYER, completed);
        assertEquals("已售出", book(id).getStatus());
        assertEquals(3, rawVersion(id));
    }

    @Test
    void 沒有版本欄位的舊書_當成0可以下單_修改後變成1() throws Exception {
        Book book = storedBeforeT32();
        mockMvc.perform(get("/api/books/" + book.getId())).andExpect(jsonPath("$.version").value(0));
        buy(book, 0).andExpect(status().isCreated());

        edit(SELLER, book.getId(), "180").andExpect(status().isOk());
        assertEquals(1, rawVersion(book.getId()));
        approve(book.getId());
        buy(book, 1).andExpect(status().isCreated());
    }

    @Test
    void 買家看到舊價格_賣家改價並通過審核_下單回400且沒有訂單_用新版本才成立() throws Exception {
        Book book = stored("上架中");
        edit(SELLER, book.getId(), "300").andExpect(status().isOk());
        approve(book.getId());

        assertRejectedAsChanged(buy(book, 0));
        buy(book, 1).andExpect(status().isCreated()).andExpect(jsonPath("$.totalAmount").value(300));
    }

    @Test
    void 沒有送版本_或只送了別本書的版本_回400且沒有訂單() throws Exception {
        Book book = stored("上架中");
        assertRejectedAsChanged(buy(quoted(book), null));
        assertRejectedAsChanged(buy(quoted(book), ""));
        assertRejectedAsChanged(buy(quoted(book), quoted(book) + ":null"));
        assertRejectedAsChanged(buy(quoted(book), "\"other\":0"));
    }

    @Test
    void 兩本書其中一本改過_整筆訂單不成立_訊息指出是哪一本() throws Exception {
        Book same = stored(SELLER, "離散數學", "Rosen", null, 100, "上架中");
        Book changed = stored("上架中");
        edit(SELLER, changed.getId(), "300").andExpect(status().isOk());
        approve(changed.getId());
        String ids = quoted(same) + "," + quoted(changed);

        assertRejectedAsChanged(buy(ids, quoted(same) + ":0," + quoted(changed) + ":0"));
        buy(ids, quoted(same) + ":0," + quoted(changed) + ":1").andExpect(status().isCreated());
    }

    @Test
    void 改過但還在審核的書_仍然顯示原本的審核訊息() throws Exception {
        Book book = stored("上架中");
        edit(SELLER, book.getId(), "300").andExpect(status().isOk());
        buy(book, 0).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("還沒通過審核")));
    }

    // ===== 競爭：接受訂單的同時下架或修改 =====

    @RepeatedTest(20)
    void 接受的同時下架_只有一個成功() throws Exception {
        Book book = stored("上架中");
        String orderId = order(book.getId()).getId();
        List<Integer> codes = together(() -> accept(orderId),
                () -> delist(SELLER, book.getId()).andReturn().getResponse().getStatus());
        assertOneWinner(codes, book.getId(), orderId, "已下架");
    }

    @RepeatedTest(20)
    void 接受的同時修改_只有一個成功_保留中的書不會被蓋掉() throws Exception {
        Book book = stored("上架中");
        String orderId = order(book.getId()).getId();
        List<Integer> codes = together(() -> accept(orderId),
                () -> edit(SELLER, book.getId(), "999").andReturn().getResponse().getStatus());
        assertOneWinner(codes, book.getId(), orderId, "待審核");
        assertEquals("保留中".equals(book(book.getId()).getStatus()) ? 250 : 999, book(book.getId()).getPrice());
    }

    private void assertOneWinner(List<Integer> codes, String bookId, String orderId, String otherStatus) {
        assertEquals(List.of(200, 400), codes.stream().sorted().toList());
        boolean accepted = codes.get(0) == 200;
        assertEquals(accepted ? "保留中" : otherStatus, book(bookId).getStatus());
        assertEquals(accepted ? "待交付" : "已拒絕", savedOrder(orderId).getStatus());
    }

    private int accept(String orderId) throws Exception {
        return mockMvc.perform(post("/api/orders/" + orderId + "/accept")
                .with(user(new AccountDetails(SELLER, null)))).andReturn().getResponse().getStatus();
    }

    private static List<Integer> together(Callable<Integer> a, Callable<Integer> b) throws Exception {
        CyclicBarrier start = new CyclicBarrier(2);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Integer> fa = pool.submit(() -> { start.await(); return a.call(); });
            Future<Integer> fb = pool.submit(() -> { start.await(); return b.call(); });
            return List.of(fa.get(), fb.get());
        } finally {
            pool.shutdownNow();
        }
    }

    // ===== 照片 =====

    @Test
    void 刊登的照片存在資料庫_本機資料夾沒有檔案_不用登入也讀得到() throws Exception {
        mockMvc.perform(form(HttpMethod.POST, "/api/books", SELLER, "250")
                .file(new MockMultipartFile("image", "封面 #1.png", "image/png", PHOTO))).andExpect(status().isCreated());

        String url = mongo.findAll(Book.class).get(0).getImageUrl();
        assertFalse(Files.exists(uploadDir.resolve(url.substring("/uploads/".length()))));
        mockMvc.perform(get(url)).andExpect(status().isOk())
                .andExpect(content().contentType("image/png")).andExpect(content().bytes(PHOTO));
    }

    @Test
    void 修改時換照片_網址換成新的() throws Exception {
        Book book = stored("上架中");
        mockMvc.perform(form(HttpMethod.PUT, "/api/books/" + book.getId(), SELLER, "250")
                .file(new MockMultipartFile("image", "new.jpg", "image/jpeg", PHOTO))).andExpect(status().isOk());
        String url = book(book.getId()).getImageUrl();
        assertNotEquals("/uploads/old.jpg", url);
        mockMvc.perform(get(url)).andExpect(content().contentType("image/jpeg")).andExpect(content().bytes(PHOTO));
    }

    @Test
    void 本機的舊照片還看得到_中文檔名也可以_找不到回404() throws Exception {
        Files.write(uploadDir.resolve("abc_資料結構.png"), PHOTO);
        mockMvc.perform(get("/uploads/{name}", "abc_資料結構.png")).andExpect(status().isOk())
                .andExpect(content().contentType("image/png")).andExpect(content().bytes(PHOTO));
        mockMvc.perform(get("/uploads/nope.png")).andExpect(status().isNotFound());
    }

    @Test
    void 不能用上層路徑讀到其他檔案() throws Exception {
        Path secret = Files.write(uploadDir.resolveSibling("secret-t13.txt"), PHOTO);
        try {
            int code = mockMvc.perform(get(java.net.URI.create("/uploads/..%2Fsecret-t13.txt")))
                    .andReturn().getResponse().getStatus();
            assertTrue(code == 400 || code == 404, "狀態碼 " + code);
        } finally {
            Files.delete(secret);
        }
    }
}
