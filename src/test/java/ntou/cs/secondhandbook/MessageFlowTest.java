package ntou.cs.secondhandbook;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jayway.jsonpath.JsonPath;
import ntou.cs.secondhandbook.model.LoginUser;
import ntou.cs.secondhandbook.model.Message;
import ntou.cs.secondhandbook.model.Order;
import ntou.cs.secondhandbook.service.AccountDetails;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// T21：US06 買賣雙方訊息。從 API 到真的 MongoDB 整條走過。
// 用獨立的資料庫 secondhandbook_messageflowtest，測完整個刪掉。
@SpringBootTest(properties = {
        "spring.data.mongodb.uri=mongodb://localhost:27017",
        "spring.data.mongodb.database=secondhandbook_messageflowtest",
        "app.mongodb.transactions=false"})
@AutoConfigureMockMvc
class MessageFlowTest {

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
        mongo.remove(new Query(), Message.class);
    }

    @AfterAll
    static void dropDatabase(@Autowired MongoTemplate mongo) {
        mongo.getDb().drop();
    }

    private String order(String status) {
        Order order = new Order();
        order.setBuyerId(BUYER.id());
        order.setBuyerName(BUYER.name());
        order.setSellerId(SELLER.id());
        order.setSellerName(SELLER.name());
        order.setStatus(status);
        return mongo.save(order).getId();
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

    private ResultActions send(LoginUser who, String orderId, String content) throws Exception {
        return call(HttpMethod.POST, who, "/api/orders/" + orderId + "/messages", Map.of("content", content));
    }

    private ResultActions read(LoginUser who, String orderId) throws Exception {
        return call(HttpMethod.GET, who, "/api/orders/" + orderId + "/messages", null);
    }

    private ResultActions markRead(LoginUser who, String orderId, String... ids) throws Exception {
        return call(HttpMethod.POST, who, "/api/orders/" + orderId + "/messages/read",
                Map.of("messageIds", List.of(ids)));
    }

    private ResultActions unread(LoginUser who) throws Exception {
        return call(HttpMethod.GET, who, "/api/messages/unread", null);
    }

    private String sentId(LoginUser who, String orderId, String content) throws Exception {
        return JsonPath.read(send(who, orderId, content).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.id");
    }

    private long messageCount() {
        return mongo.count(new Query(), Message.class);
    }

    // ===== US06 測試方法 =====

    @Test
    void 買家傳訊息_賣家看得到_未讀加一_買家自己沒有未讀() throws Exception {
        String id = order("待交付");
        send(BUYER, id, "  約明早 10 點圖書館面交\n").andExpect(status().isCreated())
                .andExpect(jsonPath("$.content").value("約明早 10 點圖書館面交"));

        unread(SELLER).andExpect(jsonPath("$.total").value(1)).andExpect(jsonPath("$.orders['" + id + "']").value(1));
        unread(BUYER).andExpect(jsonPath("$.total").value(0));
        read(SELLER, id).andExpect(status().isOk())
                .andExpect(jsonPath("$.canSend").value(true))
                .andExpect(jsonPath("$.messages.length()").value(1))
                .andExpect(jsonPath("$.messages[0].senderName").value("小美"))
                .andExpect(jsonPath("$.messages[0].senderId").value("u1"))
                .andExpect(jsonPath("$.messages[0].content").value("約明早 10 點圖書館面交"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", " \n\t　"})
    void 空白訊息_提示內容不可為空白_不建立訊息(String content) throws Exception {
        send(BUYER, order("待交付"), content).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("內容不可為空白"));
        assertEquals(0, messageCount());
    }

    @Test
    void 沒有content欄位_也是內容不可為空白() throws Exception {
        call(HttpMethod.POST, BUYER, "/api/orders/" + order("待交付") + "/messages", Map.of())
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("內容不可為空白"));
    }

    // ===== 內容 =====

    @Test
    void 去掉前後空白後500字可以_501字不行() throws Exception {
        String id = order("待交付");
        send(BUYER, id, " " + "字".repeat(500) + " ").andExpect(status().isCreated());
        send(BUYER, id, "字".repeat(501)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("訊息不可超過 500 字"));
        assertEquals(1, messageCount());
    }

    @Test
    void script原樣存成文字_由前端跳脫() throws Exception {
        String id = order("待交付");
        send(BUYER, id, "<script>alert(1)</script>").andExpect(status().isCreated());
        read(SELLER, id).andExpect(jsonPath("$.messages[0].content").value("<script>alert(1)</script>"));
    }

    @Test
    void 雙方互傳_照時間排序() throws Exception {
        String id = order("待賣家回覆");
        send(BUYER, id, "一").andExpect(status().isCreated());
        send(SELLER, id, "二").andExpect(status().isCreated());
        send(BUYER, id, "三").andExpect(status().isCreated());
        read(BUYER, id).andExpect(jsonPath("$.messages[*].content")
                .value(org.hamcrest.Matchers.contains("一", "二", "三")));
    }

    // ===== 權限 =====

    @Test
    void 不是買賣雙方_讀寫和標已讀都回403() throws Exception {
        String id = order("待交付");
        String messageId = sentId(BUYER, id, "你好");
        read(OTHER, id).andExpect(status().isForbidden());
        send(OTHER, id, "插話").andExpect(status().isForbidden());
        markRead(OTHER, id, messageId).andExpect(status().isForbidden());
        assertEquals(1, messageCount());
        unread(SELLER).andExpect(jsonPath("$.total").value(1));
    }

    @Test
    void 沒登入_全部回401() throws Exception {
        String id = order("待交付");
        read(null, id).andExpect(status().isUnauthorized());
        send(null, id, "你好").andExpect(status().isUnauthorized());
        markRead(null, id, "x").andExpect(status().isUnauthorized());
        unread(null).andExpect(status().isUnauthorized());
        assertEquals(0, messageCount());
    }

    @Test
    void 訂單不存在_回404() throws Exception {
        read(BUYER, "nope").andExpect(status().isNotFound());
        send(BUYER, "nope", "你好").andExpect(status().isNotFound());
    }

    @Test
    void 沒有修改和刪除訊息的API() throws Exception {
        String id = order("待交付");
        String messageId = sentId(BUYER, id, "原文");
        for (HttpMethod method : List.of(HttpMethod.PUT, HttpMethod.PATCH, HttpMethod.DELETE)) {
            int status = call(method, BUYER, "/api/orders/" + id + "/messages/" + messageId, Map.of("content", "改掉"))
                    .andReturn().getResponse().getStatus();
            assertTrue(status >= 400, method + " 回了 " + status);
        }
        assertEquals("原文", mongo.findById(messageId, Message.class).getContent());
    }

    // ===== 訂單狀態 =====

    @ParameterizedTest
    @ValueSource(strings = {"已完成", "已拒絕", "已取消"})
    void 訂單結束後_看得到舊訊息_不能再傳(String finished) throws Exception {
        String id = order("待交付");
        send(BUYER, id, "舊訊息").andExpect(status().isCreated());
        Order order = mongo.findById(id, Order.class);
        order.setStatus(finished);
        mongo.save(order);

        for (LoginUser who : List.of(BUYER, SELLER)) {
            read(who, id).andExpect(status().isOk())
                    .andExpect(jsonPath("$.canSend").value(false))
                    .andExpect(jsonPath("$.messages[0].content").value("舊訊息"));
            send(who, id, "新訊息").andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("訂單" + finished + "，不能再傳訊息"));
        }
        assertEquals(1, messageCount());
    }

    // ===== 未讀 =====

    @Test
    void 標已讀_只動自己收到的_而且只動這筆訂單指定的訊息() throws Exception {
        String first = order("待交付");
        String second = order("待交付");
        String m1 = sentId(BUYER, first, "一");
        sentId(BUYER, first, "還沒顯示的");
        String m3 = sentId(BUYER, second, "別筆訂單");
        String reply = sentId(SELLER, first, "賣家傳的");

        // 夾帶別筆訂單和自己傳出去的訊息，都不會被標
        markRead(SELLER, first, m1, m3, reply).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.orders['" + first + "']").value(1))
                .andExpect(jsonPath("$.orders['" + second + "']").value(1));
        unread(BUYER).andExpect(jsonPath("$.total").value(1));
    }

    @Test
    void 只讀取對話不會標成已讀() throws Exception {
        String id = order("待交付");
        send(BUYER, id, "你好").andExpect(status().isCreated());
        read(SELLER, id).andExpect(status().isOk());
        unread(SELLER).andExpect(jsonPath("$.total").value(1));
    }
}
