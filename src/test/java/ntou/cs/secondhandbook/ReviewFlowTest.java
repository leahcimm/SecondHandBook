package ntou.cs.secondhandbook;

import com.fasterxml.jackson.databind.ObjectMapper;
import ntou.cs.secondhandbook.model.Book;
import ntou.cs.secondhandbook.model.LoginUser;
import ntou.cs.secondhandbook.model.Order;
import ntou.cs.secondhandbook.model.OrderItem;
import ntou.cs.secondhandbook.service.AccountDetails;
import ntou.cs.secondhandbook.service.OrderService;
import org.bson.Document;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// T23：評價和 7 天提醒。從 API 到真的 MongoDB 整條走過。
// 用獨立的資料庫 secondhandbook_reviewflowtest，測完整個刪掉。
@SpringBootTest(properties = {
        "spring.data.mongodb.uri=mongodb://localhost:27017",
        "spring.data.mongodb.database=secondhandbook_reviewflowtest",
        "app.mongodb.transactions=false"})
@AutoConfigureMockMvc
class ReviewFlowTest {

    private static final LoginUser SELLER = new LoginUser("uA", "阿明", "ua@mail.ntou.edu.tw", "IG 阿明");
    private static final LoginUser BUYER = new LoginUser("u1", "小美", "u1@mail.ntou.edu.tw", "IG 小美");
    private static final LoginUser OTHER = new LoginUser("u2", "路人", "u2@mail.ntou.edu.tw", "IG 路人");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MongoTemplate mongo;

    @Autowired
    private ObjectMapper json;

    @BeforeEach
    void clean() {
        mongo.remove(new Query(), Order.class);
        mongo.remove(new Query(), Book.class);
    }

    @AfterAll
    static void dropDatabase(@Autowired MongoTemplate mongo) {
        mongo.getDb().drop();
    }

    private Order newOrder(String status) {
        Order order = new Order();
        order.setBuyerId(BUYER.id());
        order.setBuyerName(BUYER.name());
        order.setSellerId(SELLER.id());
        order.setSellerName(SELLER.name());
        order.setStatus(status);
        return order;
    }

    private String order(String status) {
        return mongo.save(newOrder(status)).getId();
    }

    private String toDeliver(LocalDateTime acceptedAt) {
        Order order = newOrder(Order.STATUS_TO_DELIVER);
        order.setAcceptedAt(acceptedAt);
        return mongo.save(order).getId();
    }

    private Book book(String sellerId, String status) {
        Book book = new Book();
        book.setTitle("資料結構");
        book.setPrice(250);
        book.setSellerId(sellerId);
        book.setStatus(status);
        return mongo.save(book);
    }

    private Order saved(String id) {
        return mongo.findById(id, Order.class);
    }

    private ResultActions call(HttpMethod method, LoginUser who, String url, Object body) throws Exception {
        var request = request(method, url);
        if (who != null) {
            request.with(user(new AccountDetails(who, null)));
        }
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        return mockMvc.perform(request);
    }

    private ResultActions review(LoginUser who, String id, Integer rating, Boolean matched, String comment)
            throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("rating", rating);
        body.put("conditionMatched", matched);
        body.put("comment", comment);
        return call(HttpMethod.POST, who, "/api/orders/" + id + "/review", body);
    }

    private ResultActions rating(LoginUser who, String bookId) throws Exception {
        return call(HttpMethod.GET, who, "/api/books/" + bookId + "/seller-rating", null);
    }

    // ===== 評價 =====

    @Test
    void 買家評價已完成的訂單_買賣雙方的訂單都看得到() throws Exception {
        String id = order("已完成");
        review(BUYER, id, 4, true, "  書很乾淨\n謝謝 ").andExpect(status().isOk())
                .andExpect(jsonPath("$.review.rating").value(4));

        for (String[] view : new String[][]{{"buyer"}, {"seller"}}) {
            LoginUser who = view[0].equals("buyer") ? BUYER : SELLER;
            call(HttpMethod.GET, who, "/api/orders?role=" + view[0], null).andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].review.rating").value(4))
                    .andExpect(jsonPath("$[0].review.conditionMatched").value(true))
                    .andExpect(jsonPath("$[0].review.comment").value("書很乾淨\n謝謝"))
                    .andExpect(jsonPath("$[0].review.createdAt").isNotEmpty());
        }
        assertEquals("已完成", saved(id).getStatus());
    }

    @ParameterizedTest
    @ValueSource(strings = {"待賣家回覆", "待交付", "已拒絕", "已取消"})
    void 未完成的訂單不能評價(String status) throws Exception {
        String id = order(status);
        review(BUYER, id, 5, true, null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("只有「已完成」的訂單可以評價"));
        assertNull(saved(id).getReview());
    }

    @Test
    void 同一筆不能評價兩次_第一次的內容不變() throws Exception {
        String id = order("已完成");
        review(BUYER, id, 5, true, "第一次").andExpect(status().isOk());
        review(BUYER, id, 1, false, "第二次").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("這筆訂單已經評價過了，送出後不能修改"));
        assertEquals(5, saved(id).getReview().rating());
        assertEquals("第一次", saved(id).getReview().comment());
    }

    @RepeatedTest(10)
    void 兩個分頁同時送出_只有一次成功_內容是成功的那次() throws Exception {
        String id = order("已完成");
        CyclicBarrier barrier = new CyclicBarrier(2);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> five = () -> {
                barrier.await();
                return review(BUYER, id, 5, true, null).andReturn().getResponse().getStatus();
            };
            Callable<Integer> one = () -> {
                barrier.await();
                return review(BUYER, id, 1, false, null).andReturn().getResponse().getStatus();
            };
            List<Future<Integer>> results = List.of(pool.submit(five), pool.submit(one));
            int fiveStatus = results.get(0).get();
            int oneStatus = results.get(1).get();
            assertEquals(600, fiveStatus + oneStatus, "應該一個 200、一個 400");
            assertEquals(fiveStatus == 200 ? 5 : 1, saved(id).getReview().rating());
            assertEquals(fiveStatus == 200, saved(id).getReview().conditionMatched());
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void 賣家不能評價自己_路人403_沒登入401_訂單不存在404() throws Exception {
        String id = order("已完成");
        review(SELLER, id, 5, true, null).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("賣家不能評價自己，只有買家可以評價"));
        review(OTHER, id, 1, false, null).andExpect(status().isForbidden());
        review(null, id, 1, false, null).andExpect(status().isUnauthorized());
        review(BUYER, "nope", 5, true, null).andExpect(status().isNotFound());
        assertNull(saved(id).getReview());
    }

    @ParameterizedTest
    @CsvSource(value = {
            "null, true, 請選擇 1～5 分",
            "0, true, 請選擇 1～5 分",
            "6, true, 請選擇 1～5 分",
            "3, null, 請選擇書況是否與描述相符"}, nullValues = "null")
    void 分數或書況沒選好_擋下並說明(Integer rating, Boolean matched, String message) throws Exception {
        String id = order("已完成");
        review(BUYER, id, rating, matched, null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(message));
        assertNull(saved(id).getReview());
    }

    @Test
    void 留言200字可以_201字不行_空白當成沒填() throws Exception {
        String id = order("已完成");
        review(BUYER, id, 5, true, "字".repeat(201)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("留言不可超過 200 字"));
        review(BUYER, id, 5, true, " " + "字".repeat(200) + " ").andExpect(status().isOk());

        String blank = order("已完成");
        review(BUYER, blank, 5, true, "  ").andExpect(status().isOk());
        assertNull(saved(blank).getReview().comment());
    }

    // ===== 賣家的評價統計 =====

    @Test
    void 詳細頁統計_平均分數_評價數_書況相符比例_沒登入也看得到_不含留言和買家() throws Exception {
        String bookId = book(SELLER.id(), "上架中").getId();
        review(BUYER, order("已完成"), 5, true, "祕密留言").andExpect(status().isOk());
        review(BUYER, order("已完成"), 4, true, null).andExpect(status().isOk());
        review(BUYER, order("已完成"), 4, false, null).andExpect(status().isOk());
        order("已完成"); // 還沒評價的不算
        Order otherSeller = newOrder("已完成");
        otherSeller.setSellerId("uB");
        review(BUYER, mongo.save(otherSeller).getId(), 1, false, null).andExpect(status().isOk());

        String body = rating(null, bookId).andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(3))
                .andExpect(jsonPath("$.average").value(4.3))
                .andExpect(jsonPath("$.conditionMatchedPercent").value(67))
                .andReturn().getResponse().getContentAsString();
        assertEquals(3, json.readTree(body).size(), "只回三個統計數字");
    }

    @Test
    void 沒有評價_評價數是0_舊書沒有賣家編號也一樣() throws Exception {
        for (String sellerId : new String[]{SELLER.id(), null}) {
            rating(null, book(sellerId, "上架中").getId()).andExpect(status().isOk())
                    .andExpect(jsonPath("$.count").value(0))
                    .andExpect(jsonPath("$.average").value(nullValue()));
        }
    }

    @Test
    void 還沒公開的書查不到賣家評價() throws Exception {
        String id = book(SELLER.id(), "待審核").getId();
        rating(OTHER, id).andExpect(status().isNotFound());
        rating(SELLER, id).andExpect(status().isOk());
    }

    // ===== 7 天提醒 =====

    @Test
    void 接受後第6天不提醒_剛好7天不提醒_超過7天提醒() {
        LocalDateTime accepted = LocalDateTime.of(2026, 12, 1, 10, 0);
        Order order = newOrder("待交付");
        order.setAcceptedAt(accepted);
        assertFalse(OrderService.isOverdue(order, accepted.plusDays(6)));
        assertFalse(OrderService.isOverdue(order, accepted.plusDays(7)));
        assertTrue(OrderService.isOverdue(order, accepted.plusDays(7).plusSeconds(1)));
    }

    @Test
    void 超過7天_買賣雙方的訂單都標示提醒_第6天和舊訂單沒有() throws Exception {
        String late = toDeliver(LocalDateTime.now().minusDays(8));
        String day6 = toDeliver(LocalDateTime.now().minusDays(6));
        String old = toDeliver(null);
        for (String role : List.of("buyer", "seller")) {
            LoginUser who = role.equals("buyer") ? BUYER : SELLER;
            call(HttpMethod.GET, who, "/api/orders?role=" + role, null).andExpect(status().isOk())
                    .andExpect(jsonPath("$[?(@.id=='" + late + "')].overdue").value(true))
                    .andExpect(jsonPath("$[?(@.id=='" + day6 + "')].overdue").value(false))
                    .andExpect(jsonPath("$[?(@.id=='" + old + "')].overdue").value(false));
        }
        call(HttpMethod.GET, BUYER, "/api/orders/" + late, null).andExpect(jsonPath("$.overdue").value(true));
        // 完成後就不再提醒
        call(HttpMethod.POST, BUYER, "/api/orders/" + late + "/confirm", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.overdue").value(false));
        call(HttpMethod.GET, BUYER, "/api/orders/" + late, null).andExpect(jsonPath("$.overdue").value(false));
    }

    @Test
    void 賣家接受時記下接受時間_提醒不存進資料庫() throws Exception {
        Order order = newOrder("待賣家回覆");
        order.getItems().add(new OrderItem(book(SELLER.id(), "上架中")));
        order.setOverdue(true);
        String id = mongo.save(order).getId();
        LocalDateTime before = LocalDateTime.now().minusSeconds(1);

        call(HttpMethod.POST, SELLER, "/api/orders/" + id + "/accept", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.acceptedAt").isNotEmpty());

        assertTrue(saved(id).getAcceptedAt().isAfter(before));
        Document raw = mongo.getCollection("orders").find().first();
        assertFalse(raw.containsKey("overdue"));
        assertFalse(raw.containsKey("review"));
    }
}
