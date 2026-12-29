package ntou.cs.secondhandbook.model;

import java.util.List;
import java.util.Map;

// 送出訂單時前端送來的 JSON：{"bookIds": ["a", "b"], "bookVersions": {"a": 0, "b": 2}, "deliveryMethod": "面交"}
// bookVersions 是買家確認過的那一版（Book.version），每本書都要送（T32）
// 買家是誰由 CurrentUser 決定，金額由後端依資料庫裡的書價計算，前端不用送
public class OrderForm {

    private List<String> bookIds;
    private Map<String, Integer> bookVersions;
    private String deliveryMethod;

    public List<String> getBookIds() {
        return bookIds;
    }

    public void setBookIds(List<String> bookIds) {
        this.bookIds = bookIds;
    }

    public Map<String, Integer> getBookVersions() {
        return bookVersions;
    }

    public void setBookVersions(Map<String, Integer> bookVersions) {
        this.bookVersions = bookVersions;
    }

    public String getDeliveryMethod() {
        return deliveryMethod;
    }

    public void setDeliveryMethod(String deliveryMethod) {
        this.deliveryMethod = deliveryMethod;
    }
}
