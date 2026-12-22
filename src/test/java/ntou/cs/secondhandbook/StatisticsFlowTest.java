package ntou.cs.secondhandbook;

import ntou.cs.secondhandbook.model.Book;
import ntou.cs.secondhandbook.model.LoginUser;
import ntou.cs.secondhandbook.model.Order;
import ntou.cs.secondhandbook.model.OrderItem;
import ntou.cs.secondhandbook.model.User;
import ntou.cs.secondhandbook.service.AccountDetails;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.LocalDateTime;
import java.util.Arrays;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// T29：統計和熱門推薦。從 API 到真的 MongoDB 整條走過。
// 用獨立的資料庫 secondhandbook_statisticsflowtest，測完整個刪掉。
@SpringBootTest(properties = {
        "spring.data.mongodb.uri=mongodb://localhost:27017",
        "spring.data.mongodb.database=secondhandbook_statisticsflowtest",
        "app.mongodb.transactions=false"})
@AutoConfigureMockMvc
class StatisticsFlowTest {

    private static final String WAITING = Order.STATUS_WAITING_SELLER;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MongoTemplate mongo;

    @BeforeEach
    void clean() {
        mongo.remove(new Query(), Order.class);
        mongo.remove(new Query(), Book.class);
        mongo.remove(new Query(), User.class);
    }

    @AfterAll
    static void dropDatabase(@Autowired MongoTemplate mongo) {
        mongo.getDb().drop();
    }

    private String account(String name, String role, boolean disabled) {
        User user = new User();
        user.setName(name);
        user.setEmail(name + "@mail.ntou.edu.tw");
        user.setRole(role);
        user.setDisabled(disabled);
        return mongo.save(user).getId();
    }

    private Book book(String title, int price, String status, String sellerId) {
        Book book = new Book();
        book.setTitle(title);
        book.setAuthor("作者");
        book.setPrice(price);
        book.setStatus(status);
        book.setSellerId(sellerId);
        book.setSellerContact("賣家的聯絡方式");
        return mongo.save(book);
    }

    private Book onSale(String title, int price) {
        return book(title, price, Book.STATUS_ON_SALE, "seller");
    }

    private void order(String status, LocalDateTime createdAt, int totalAmount, Book... books) {
        Order order = new Order();
        order.setBuyerId("buyer-id");
        order.setBuyerName("買家小美");
        order.setSellerId("seller");
        order.setItems(Arrays.stream(books).map(OrderItem::new).toList());
        order.setStatus(status);
        order.setTotalAmount(totalAmount);
        order.setCreatedAt(createdAt);
        mongo.save(order);
    }

    private void ordered(Book book, int times) {
        for (int i = 0; i < times; i++) {
            order(WAITING, LocalDateTime.now().minusDays(1), 100, book);
        }
    }

    private ResultActions popular() throws Exception {
        return mockMvc.perform(get("/api/books/popular")).andExpect(status().isOk());
    }

    private ResultActions statistics(LoginUser who) throws Exception {
        var request = get("/api/admin/statistics");
        return mockMvc.perform(who == null ? request : request.with(user(new AccountDetails(who, null))));
    }

    private static LoginUser login(boolean admin) {
        return new LoginUser("me", "我", "me@mail.ntou.edu.tw", "IG", admin);
    }

    // ===== 統計 =====

    @Test
    void 統計數字和資料一致() throws Exception {
        account("admin", User.ROLE_ADMIN, false);
        account("a", null, false);
        account("b", null, true);
        onSale("甲", 100);
        onSale("乙", 100);
        book("丙", 100, Book.STATUS_PENDING, "seller");
        book("丁", 100, Book.STATUS_SOLD, "seller");
        LocalDateTime now = LocalDateTime.now();
        order(Order.STATUS_COMPLETED, now, 250);
        order(Order.STATUS_COMPLETED, now.minusDays(90), 360);
        order(Order.STATUS_CANCELLED, now, 999);
        order(WAITING, now, 500);

        statistics(login(true)).andExpect(status().isOk())
                .andExpect(jsonPath("$.books[*].status", contains("待審核", "上架中", "保留中", "已售出", "已退回", "已下架")))
                .andExpect(jsonPath("$.books[*].count", contains(1, 2, 0, 1, 0, 0)))
                .andExpect(jsonPath("$.orders[*].status", contains("待賣家回覆", "待交付", "已完成", "已拒絕", "已取消")))
                .andExpect(jsonPath("$.orders[*].count", contains(1, 0, 2, 0, 1)))
                .andExpect(jsonPath("$.completedOrders").value(2))
                .andExpect(jsonPath("$.completedAmount").value(610))
                .andExpect(jsonPath("$.userCount").value(2));
    }

    @Test
    void 沒有資料時統計都是0() throws Exception {
        statistics(login(true)).andExpect(status().isOk())
                .andExpect(jsonPath("$.books[*].count", everyItem(is(0))))
                .andExpect(jsonPath("$.orders[*].count", everyItem(is(0))))
                .andExpect(jsonPath("$.completedOrders").value(0))
                .andExpect(jsonPath("$.completedAmount").value(0))
                .andExpect(jsonPath("$.userCount").value(0));
    }

    @Test
    void 一般使用者看統計403_沒登入401() throws Exception {
        statistics(login(false)).andExpect(status().isForbidden());
        statistics(null).andExpect(status().isUnauthorized());
    }

    // ===== 熱門推薦 =====

    @Test
    void 依下單次數排序_次數相同便宜的在前_最多4本() throws Exception {
        ordered(onSale("一次", 10), 1);
        ordered(onSale("兩次貴", 300), 2);
        ordered(onSale("兩次便宜", 200), 2);
        ordered(onSale("四次", 900), 4);
        ordered(onSale("三次", 500), 3);
        onSale("沒人下單", 1);

        popular().andExpect(jsonPath("$[*].title", contains("四次", "三次", "兩次便宜", "兩次貴")));
    }

    @Test
    void 不推薦非上架中的書和停用賣家的書() throws Exception {
        String disabled = account("bad", null, true);
        for (String status : new String[]{"待審核", "保留中", "已售出", "已退回", "已下架"}) {
            ordered(book(status, 100, status, "seller"), 3);
        }
        ordered(book("停用賣家", 100, Book.STATUS_ON_SALE, disabled), 3);
        ordered(onSale("正常", 100), 1);

        popular().andExpect(jsonPath("$[*].title", contains("正常")));
    }

    @Test
    void 不計31天前和已取消的訂單_29天前和已拒絕的要計() throws Exception {
        LocalDateTime now = LocalDateTime.now();
        order(WAITING, now.minusDays(31), 100, onSale("31天前", 100));
        order(Order.STATUS_CANCELLED, now, 100, onSale("已取消", 100));
        order(WAITING, now.minusDays(29), 100, onSale("29天前", 100));
        order(Order.STATUS_REJECTED, now, 100, onSale("已拒絕", 200));

        popular().andExpect(jsonPath("$[*].title", contains("29天前", "已拒絕")));
    }

    @Test
    void 同一本書合併計算_已售出的也計_顯示最便宜的賣家() throws Exception {
        ordered(book("資料結構", 100, Book.STATUS_SOLD, "s1"), 2);
        ordered(book(" 資料結構 ", 300, Book.STATUS_ON_SALE, "s2"), 1);
        Book cheapest = book("資料結構", 200, Book.STATUS_ON_SALE, "s3");
        ordered(onSale("演算法", 50), 2);
        // 版次不同就是另一本書，沒人下單過
        Book otherEdition = onSale("資料結構", 10);
        otherEdition.setEdition("第 2 版");
        mongo.save(otherEdition);

        popular().andExpect(jsonPath("$[*].title", contains("資料結構", "演算法")))
                .andExpect(jsonPath("$[0].id").value(cheapest.getId()));
    }

    @Test
    void 一筆訂單有兩本相同的書只算一次() throws Exception {
        order(WAITING, LocalDateTime.now(), 100, onSale("同一筆", 10), onSale("同一筆", 20));
        ordered(onSale("兩筆", 500), 2);

        popular().andExpect(jsonPath("$[*].title", contains("兩筆", "同一筆")));
    }

    @Test
    void 沒有訂單或書已不存在_回空陣列() throws Exception {
        Book gone = onSale("不見了", 100);
        popular().andExpect(content().json("[]", true));

        ordered(gone, 1);
        mongo.remove(gone);
        popular().andExpect(content().json("[]", true));
    }

    @Test
    void 熱門推薦不含買家資料_沒登入看不到賣家聯絡方式() throws Exception {
        ordered(onSale("資料結構", 100), 1);
        popular().andExpect(jsonPath("$.length()").value(1))
                .andExpect(content().string(not(containsString("buyer"))))
                .andExpect(content().string(not(containsString("買家小美"))))
                .andExpect(content().string(not(containsString("賣家的聯絡方式"))));
    }
}
