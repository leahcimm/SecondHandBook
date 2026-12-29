package ntou.cs.secondhandbook;

import ntou.cs.secondhandbook.model.Book;
import ntou.cs.secondhandbook.model.LoginUser;
import ntou.cs.secondhandbook.model.Order;
import ntou.cs.secondhandbook.model.OrderForm;
import ntou.cs.secondhandbook.service.AccountDetails;
import ntou.cs.secondhandbook.service.OrderService;
import org.bson.Document;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.web.servlet.MockMvc;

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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

// T18：用真的 MongoDB replica set 測 Transaction。平常的 ./mvnw test 會跳過，
// 要先開一個臨時 replica set，再設環境變數 TX_TEST_MONGODB_URI（連線字串）才會跑。
// 每個測試都會清空 secondhandbook_txtest 資料庫，不會碰到平常用的 secondhandbook。
//
// 「中途失敗」用 MongoDB 的 collection validator 製造：讓資料庫真的拒絕某一步的寫入，不改程式也不用假物件。
@EnabledIfEnvironmentVariable(named = "TX_TEST_MONGODB_URI", matches = "mongodb.*")
@SpringBootTest(properties = {
        "spring.data.mongodb.uri=${TX_TEST_MONGODB_URI}",
        "spring.data.mongodb.database=secondhandbook_txtest",
        "app.mongodb.transactions=${TX_TEST_TRANSACTIONS:true}"})
@AutoConfigureMockMvc
class OrderTransactionTest {

    private static final LoginUser SELLER = new LoginUser("uA", "阿明", "ua@mail.ntou.edu.tw", "IG 阿明");
    private static final LoginUser BUYER = new LoginUser("u1", "小美", "u1@mail.ntou.edu.tw", "IG 小美");
    private static final LoginUser OTHER_BUYER = new LoginUser("u2", "小強", "u2@mail.ntou.edu.tw", "IG 小強");

    @Autowired
    private OrderService orderService;

    @Autowired
    private MongoTemplate mongo;

    @Autowired
    private MockMvc mockMvc;

    private String book1;
    private String book2;
    private String first;   // 小美訂兩本
    private String second;  // 小強只訂第一本

    @BeforeEach
    void setUp() {
        dropData();
        book1 = mongo.save(book("書一")).getId();
        book2 = mongo.save(book("書二")).getId();
        first = order(BUYER, book1, book2);
        second = order(OTHER_BUYER, book1);
    }

    @AfterEach
    void dropData() {
        mongo.dropCollection(Order.class);
        mongo.dropCollection(Book.class);
    }

    private static Book book(String title) {
        Book b = new Book();
        b.setTitle(title);
        b.setPrice(100);
        b.setSellerId(SELLER.id());
        b.setSellerName(SELLER.name());
        b.setStatus(Book.STATUS_ON_SALE);
        return b;
    }

    private String order(LoginUser buyer, String... bookIds) {
        OrderForm form = new OrderForm();
        form.setBookIds(List.of(bookIds));
        form.setBookVersions(Arrays.stream(bookIds).collect(Collectors.toMap(id -> id, id -> 0)));
        form.setDeliveryMethod(Order.DELIVERY_FACE_TO_FACE);
        return orderService.createOrder(buyer, form).getId();
    }

    // 從現在起，資料庫拒絕把這個 collection 的 status 寫成 status
    private void databaseRejects(String collection, String status) {
        mongo.getDb().runCommand(new Document("collMod", collection)
                .append("validator", new Document("status", new Document("$ne", status))));
    }

    private void assertStatuses(String b1, String b2, String o1, String o2) {
        assertEquals(List.of(b1, b2, o1, o2), List.of(
                mongo.findById(book1, Book.class).getStatus(), mongo.findById(book2, Book.class).getStatus(),
                mongo.findById(first, Order.class).getStatus(), mongo.findById(second, Order.class).getStatus()));
    }

    private void assertNothingChanged() {
        assertStatuses(Book.STATUS_ON_SALE, Book.STATUS_ON_SALE, Order.STATUS_WAITING_SELLER, Order.STATUS_WAITING_SELLER);
        assertNull(mongo.findById(first, Order.class).getItems().get(0).getBookStatusBefore());
        assertNull(mongo.findById(second, Order.class).getRejectReason());
    }

    @Test
    void 接受成功_三步都寫入_取消後書還原() {
        orderService.accept(SELLER, first);
        assertStatuses(Book.STATUS_RESERVED, Book.STATUS_RESERVED, Order.STATUS_TO_DELIVER, Order.STATUS_REJECTED);
        Order saved = mongo.findById(first, Order.class);
        assertEquals(List.of(Book.STATUS_ON_SALE, Book.STATUS_ON_SALE),
                saved.getItems().stream().map(i -> i.getBookStatusBefore()).toList());
        assertTrue(saved.getUpdatedAt().isAfter(saved.getCreatedAt()));
        assertEquals("賣家已接受其他買家的訂單：《書一》", mongo.findById(second, Order.class).getRejectReason());

        orderService.cancel(BUYER, first);
        assertStatuses(Book.STATUS_ON_SALE, Book.STATUS_ON_SALE, Order.STATUS_CANCELLED, Order.STATUS_REJECTED);
    }

    @Test
    void 接受的第2步失敗_訂單改待交付時出錯_書和訂單都回到原狀() {
        databaseRejects("orders", Order.STATUS_TO_DELIVER);
        assertThrows(RuntimeException.class, () -> orderService.accept(SELLER, first));
        assertNothingChanged();
    }

    @Test
    void 接受的第3步失敗_拒絕其他訂單時出錯_書和訂單都回到原狀() {
        databaseRejects("orders", Order.STATUS_REJECTED);
        assertThrows(RuntimeException.class, () -> orderService.accept(SELLER, first));
        assertNothingChanged();
    }

    @Test
    void 確認收到時書寫入失敗_訂單回到待交付() {
        orderService.accept(SELLER, first);
        databaseRejects("books", Book.STATUS_SOLD);
        assertThrows(RuntimeException.class, () -> orderService.confirmReceived(BUYER, first));
        assertStatuses(Book.STATUS_RESERVED, Book.STATUS_RESERVED, Order.STATUS_TO_DELIVER, Order.STATUS_REJECTED);
    }

    @Test
    void 取消時書還原失敗_訂單回到待交付() {
        orderService.accept(SELLER, first);
        databaseRejects("books", Book.STATUS_ON_SALE);
        assertThrows(RuntimeException.class, () -> orderService.cancel(BUYER, first));
        assertStatuses(Book.STATUS_RESERVED, Book.STATUS_RESERVED, Order.STATUS_TO_DELIVER, Order.STATUS_REJECTED);
    }

    @RepeatedTest(20)
    void 兩筆訂單同時接受_一筆200一筆400_沒有500() throws Exception {
        List<Integer> codes = together(call(SELLER, first, "accept"), call(SELLER, second, "accept"));

        assertEquals(List.of(200, 400), codes.stream().sorted().toList());
        assertEquals(1, countOrders(Order.STATUS_TO_DELIVER));
        assertEquals(Book.STATUS_RESERVED, mongo.findById(book1, Book.class).getStatus());
        // 書二只有在小美的訂單成交時才會被保留
        boolean firstWon = Order.STATUS_TO_DELIVER.equals(mongo.findById(first, Order.class).getStatus());
        assertEquals(firstWon ? Book.STATUS_RESERVED : Book.STATUS_ON_SALE,
                mongo.findById(book2, Book.class).getStatus());
    }

    @RepeatedTest(20)
    void 賣家接受的同時買家取消_書和訂單的狀態一致_沒有500() throws Exception {
        List<Integer> codes = together(call(SELLER, first, "accept"), call(BUYER, first, "cancel"));

        assertTrue(codes.stream().allMatch(c -> c == 200 || c == 400), codes.toString());
        assertTrue(codes.contains(200), codes.toString());
        boolean cancelled = Order.STATUS_CANCELLED.equals(mongo.findById(first, Order.class).getStatus());
        assertEquals(cancelled ? Book.STATUS_ON_SALE : Book.STATUS_RESERVED,
                mongo.findById(book1, Book.class).getStatus());
    }

    private long countOrders(String status) {
        return mongo.findAll(Order.class).stream().filter(o -> status.equals(o.getStatus())).count();
    }

    private Callable<Integer> call(LoginUser who, String orderId, String action) {
        return () -> mockMvc.perform(post("/api/orders/" + orderId + "/" + action)
                .with(user(new AccountDetails(who, null)))).andReturn().getResponse().getStatus();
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
}
