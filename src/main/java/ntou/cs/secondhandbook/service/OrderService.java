package ntou.cs.secondhandbook.service;

import ntou.cs.secondhandbook.exception.ForbiddenOperationException;
import ntou.cs.secondhandbook.exception.InvalidOrderException;
import ntou.cs.secondhandbook.exception.OrderNotFoundException;
import ntou.cs.secondhandbook.exception.ResourceNotFoundException;
import ntou.cs.secondhandbook.model.Book;
import ntou.cs.secondhandbook.model.LoginUser;
import ntou.cs.secondhandbook.model.Order;
import ntou.cs.secondhandbook.model.OrderForm;
import ntou.cs.secondhandbook.model.OrderItem;
import ntou.cs.secondhandbook.repository.BookRepository;
import ntou.cs.secondhandbook.repository.OrderRepository;
import ntou.cs.secondhandbook.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Stream;

// 訂單流程：US04 送出訂單、US05 處理訂單、US11 確認收書與取消（FR-OD-02～05）
// 訂單狀態和書籍狀態要一起變，見需求文件第 6 章。
// 注意：「待賣家回覆」時書籍狀態還沒變，只有賣家接受才把書改成「保留中」。
// 所以拒絕、取消待賣家回覆的訂單都不動書；只有取消「待交付」的訂單才把書還原。
// 誰是買家、賣家用使用者編號判斷（T05），姓名只拿來顯示。
//
// 一致性（T14、T18）分兩層：
// 1. 條件更新：書和訂單的狀態都用「還是原本的狀態才改」寫入，兩個人同時按只有一個會成功。永遠有效。
// 2. Transaction：@Transactional 的方法中途失敗時全部復原。只有 app.mongodb.transactions=true
//    （config/MongoTransactionConfig）時有效；關閉時 @Transactional 不起作用，accept 改用補償把書還原。
@Service
public class OrderService {

    // 可以下單的書籍狀態：只有管理員核准過的「上架中」（T06 收緊；T03 時暫時也允許「待審核」）
    static final Set<String> ORDERABLE_BOOK_STATUSES = Set.of(Book.STATUS_ON_SALE);

    // 讀到狀態之後、寫入之前，狀態被別人改掉時的訊息
    static final String ORDER_CHANGED_MESSAGE = "這筆訂單的狀態剛剛被更新，請重新整理後再試一次";

    // 「待交付」超過這麼多天，就在訂單頁提醒買賣雙方（T23）
    static final int OVERDUE_DAYS = 7;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private BookRepository bookRepository;

    @Autowired
    private UserRepository userRepository;

    // ===== US04 送出訂單 =====

    public Order createOrder(LoginUser buyer, OrderForm form) {
        List<String> bookIds = form.getBookIds() == null ? List.of()
                : form.getBookIds().stream().filter(Objects::nonNull).distinct().toList();
        if (bookIds.isEmpty()) {
            throw new InvalidOrderException("購物車沒有書籍，請先加入書籍");
        }
        String delivery = form.getDeliveryMethod();
        if (!Order.DELIVERY_FACE_TO_FACE.equals(delivery) && !Order.DELIVERY_SHIPPING.equals(delivery)) {
            throw new InvalidOrderException("請選擇交付方式（面交或寄送）");
        }

        List<Book> books = bookIds.stream().map(this::findBook).toList();

        Set<String> sellers = new LinkedHashSet<>();
        for (Book book : books) {
            if (Book.STATUS_PENDING.equals(book.getStatus()) || Book.STATUS_REJECTED.equals(book.getStatus())) {
                throw new InvalidOrderException("《" + book.getTitle() + "》還沒通過審核，不能下單");
            }
            if (Book.STATUS_DELISTED.equals(book.getStatus())) {
                throw new InvalidOrderException("《" + book.getTitle() + "》已被賣家下架，不能下單");
            }
            if (!ORDERABLE_BOOK_STATUSES.contains(book.getStatus())) {
                throw new InvalidOrderException("《" + book.getTitle() + "》已被保留或售出，不能下單");
            }
            if (isBlank(book.getSellerId())) {
                throw new InvalidOrderException("《" + book.getTitle() + "》沒有賣家資料，不能下單");
            }
            sellers.add(book.getSellerId());
        }
        if (sellers.size() > 1) {
            throw new InvalidOrderException("一筆訂單只能包含同一位賣家的書，請分開送出");
        }
        String sellerId = sellers.iterator().next();
        if (sellerId.equals(buyer.id())) {
            throw new InvalidOrderException("不能購買自己刊登的書");
        }
        requireAccountsActive(buyer.id(), sellerId);

        // 寄送：每本都要可寄送；同一位賣家的書裝成一包，運費只收一次，取最高的那本（2026-11-17 Michael 決定）
        int shippingFee = 0;
        if (Order.DELIVERY_SHIPPING.equals(delivery)) {
            for (Book book : books) {
                if (!book.isShippable() || book.getShippingFee() == null) {
                    throw new InvalidOrderException("《" + book.getTitle() + "》不提供寄送，請改選面交");
                }
                shippingFee = Math.max(shippingFee, book.getShippingFee());
            }
        }
        requireConfirmedVersions(books, form.getBookVersions());
        int bookTotal = books.stream().mapToInt(Book::getPrice).sum();

        Order order = new Order();
        order.setBuyerId(buyer.id());
        order.setBuyerName(buyer.name());
        order.setSellerId(sellerId);
        order.setSellerName(books.get(0).getSellerName());
        order.setItems(new ArrayList<>(books.stream().map(OrderItem::new).toList()));
        order.setDeliveryMethod(delivery);
        order.setShippingFee(shippingFee);
        order.setTotalAmount(bookTotal + shippingFee);
        order.setStatus(Order.STATUS_WAITING_SELLER);
        LocalDateTime now = LocalDateTime.now();
        order.setCreatedAt(now);
        order.setUpdatedAt(now);
        Order saved = orderRepository.save(order);
        // 存好後再確認一次：剛才檢查完、存檔前帳號可能剛被停用。
        // 停用是先改帳號、再找訂單取消，所以不是那邊找到這筆訂單，就是這裡看到已停用，不會漏掉
        try {
            requireAccountsActive(buyer.id(), sellerId);
        } catch (InvalidOrderException e) {
            orderRepository.changeStatusIf(saved.getId(), Order.STATUS_WAITING_SELLER, Order.STATUS_CANCELLED,
                    LocalDateTime.now());
            throw e;
        }
        return saved;
    }

    // T32：買家確認過的版本要和目前的一樣，才不會用沒看過的書況或價格成立訂單。沒送版本也擋下
    private static void requireConfirmedVersions(List<Book> books, Map<String, Integer> versions) {
        for (Book book : books) {
            Integer confirmed = versions == null ? null : versions.get(book.getId());
            if (confirmed == null || confirmed != book.getVersion()) {
                throw new InvalidOrderException("《" + book.getTitle() + "》的資料已經更新，請重新打開購物車，確認後再送出");
            }
        }
    }

    // US08：買家或賣家被停用就不能下單
    private void requireAccountsActive(String buyerId, String sellerId) {
        if (userRepository.existsByIdAndDisabledTrue(buyerId)) {
            throw new InvalidOrderException("帳號已停用，不能下單");
        }
        if (userRepository.existsByIdAndDisabledTrue(sellerId)) {
            throw new InvalidOrderException("這位賣家目前無法交易，不能下單");
        }
    }

    // US08：帳號停用後，把他買的和賣的「待賣家回覆」訂單取消。這時書還沒保留，不用動書。
    // 要先停用帳號再呼叫。改到 0 筆代表剛好被接受、拒絕或取消，就維持那個結果
    void cancelWaitingOrdersOf(String userId) {
        LocalDateTime now = LocalDateTime.now();
        Stream.concat(
                orderRepository.findByStatusAndBuyerId(Order.STATUS_WAITING_SELLER, userId).stream(),
                orderRepository.findByStatusAndSellerId(Order.STATUS_WAITING_SELLER, userId).stream())
                .forEach(order -> orderRepository.changeStatusIf(order.getId(),
                        Order.STATUS_WAITING_SELLER, Order.STATUS_CANCELLED, now));
    }

    // ===== 查詢 =====

    public List<Order> findOrdersAsBuyer(LoginUser user) {
        return markOverdue(orderRepository.findByBuyerIdOrderByCreatedAtDesc(user.id()));
    }

    public List<Order> findOrdersAsSeller(LoginUser user) {
        return markOverdue(orderRepository.findBySellerIdOrderByCreatedAtDesc(user.id()));
    }

    private static List<Order> markOverdue(List<Order> orders) {
        LocalDateTime now = LocalDateTime.now();
        orders.forEach(order -> order.setOverdue(isOverdue(order, now)));
        return orders;
    }

    // 從賣家接受起算，剛好滿 7 天還不算。舊訂單沒有接受時間，不提醒
    public static boolean isOverdue(Order order, LocalDateTime now) {
        return Order.STATUS_TO_DELIVER.equals(order.getStatus()) && order.getAcceptedAt() != null
                && order.getAcceptedAt().plusDays(OVERDUE_DAYS).isBefore(now);
    }

    // 只有這筆訂單的買家或賣家看得到
    public Order getOrder(LoginUser user, String orderId) {
        Order order = findOrder(orderId);
        if (!isBuyer(order, user) && !isSeller(order, user)) {
            throw new ForbiddenOperationException("你不是這筆訂單的買家或賣家");
        }
        order.setOverdue(isOverdue(order, LocalDateTime.now()));
        return order;
    }

    // ===== US05 處理訂單（賣家） =====

    // 接受：訂單 → 待交付，書 → 保留中。接受前再確認一次書還能賣（可能已經接受了別人的訂單）
    // 接受後，含有同一本書的其他「待賣家回覆」訂單自動拒絕（T11，2026-11-17 Michael 決定）
    @Transactional
    public Order accept(LoginUser user, String orderId) {
        Order order = findOrder(orderId);
        requireSeller(order, user, "只有這筆訂單的賣家可以接受訂單");
        requireStatus(order, Order.STATUS_WAITING_SELLER, "只有「待賣家回覆」的訂單可以接受");

        List<Book> books = order.getItems().stream().map(item -> findBook(item.getBookId())).toList();
        for (Book book : books) {
            if (!ORDERABLE_BOOK_STATUSES.contains(book.getStatus())) {
                throw new InvalidOrderException("《" + book.getTitle() + "》已被保留或售出，無法接受這筆訂單");
            }
        }

        List<Book> reserved = new ArrayList<>();
        try {
            for (Book book : books) {
                if (bookRepository.changeStatusIf(book.getId(), Book.STATUS_ON_SALE, Book.STATUS_RESERVED) == 0) {
                    throw new InvalidOrderException("《" + book.getTitle() + "》已被保留或售出，無法接受這筆訂單");
                }
                reserved.add(book);
            }
            LocalDateTime now = LocalDateTime.now();
            if (orderRepository.acceptIf(order.getId(), Order.STATUS_WAITING_SELLER, Order.STATUS_TO_DELIVER,
                    Book.STATUS_ON_SALE, now) == 0) {
                throw new InvalidOrderException(ORDER_CHANGED_MESSAGE); // 例如買家剛好按了取消
            }
            order.getItems().forEach(item -> item.setBookStatusBefore(Book.STATUS_ON_SALE));
            order.setStatus(Order.STATUS_TO_DELIVER);
            order.setAcceptedAt(now);
            order.setUpdatedAt(now);
        } catch (RuntimeException e) {
            releaseBooks(reserved, e);
            throw e;
        }
        rejectOtherOrdersForBooks(order, books);
        return order;
    }

    // 沒有 Transaction 時的補償：接受到一半失敗，把這次已經保留的書改回「上架中」。
    // 有 Transaction 時資料庫會自己復原，而且失敗的 Transaction 不能再寫入，所以跳過。
    private void releaseBooks(List<Book> reserved, RuntimeException cause) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            return;
        }
        for (Book book : reserved) {
            try {
                bookRepository.changeStatusIf(book.getId(), Book.STATUS_RESERVED, Book.STATUS_ON_SALE);
            } catch (RuntimeException e) {
                cause.addSuppressed(e); // 繼續還原其他書，並保留最初的錯誤
            }
        }
    }

    // 把含有這些書、還在「待賣家回覆」的其他訂單改成已拒絕，並寫上原因，買家才看得出不是賣家手動拒絕。
    // 一筆訂單不拆開：只要有一本書被保留，整筆拒絕。書的狀態不用再動。
    private void rejectOtherOrdersForBooks(Order accepted, List<Book> reservedBooks) {
        List<String> bookIds = reservedBooks.stream().map(Book::getId).toList();
        List<Order> others = orderRepository.findByStatusAndItemsBookIdIn(Order.STATUS_WAITING_SELLER, bookIds);
        for (Order other : others) {
            if (other.getId() == null || other.getId().equals(accepted.getId())) {
                continue;
            }
            autoReject(other, bookIds, Order.AUTO_REJECT_REASON_PREFIX);
        }
    }

    // 賣家下架或修改書籍時（T13）：含有這本書、還在「待賣家回覆」的訂單自動拒絕。
    // 要先把書改成不是「上架中」再呼叫，這樣賣家不可能同時又接受這些訂單
    void rejectWaitingOrdersForBook(String bookId, String reasonPrefix) {
        List<String> bookIds = List.of(bookId);
        orderRepository.findByStatusAndItemsBookIdIn(Order.STATUS_WAITING_SELLER, bookIds)
                .forEach(order -> autoReject(order, bookIds, reasonPrefix));
    }

    // 拒絕原因＝reasonPrefix＋這筆訂單裡屬於 bookIds 的書名
    private void autoReject(Order order, List<String> bookIds, String reasonPrefix) {
        String titles = order.getItems().stream()
                .filter(item -> bookIds.contains(item.getBookId()))
                .map(item -> "《" + item.getTitle() + "》")
                .distinct()
                .reduce((a, b) -> a + "、" + b)
                .orElse("");
        // 改到 0 筆代表買家剛好取消了，不用再拒絕
        orderRepository.rejectIf(order.getId(), Order.STATUS_WAITING_SELLER, Order.STATUS_REJECTED,
                reasonPrefix + titles, LocalDateTime.now());
    }

    // 拒絕：訂單 → 已拒絕。書在待賣家回覆時沒被保留，所以不用動
    public Order reject(LoginUser user, String orderId) {
        Order order = findOrder(orderId);
        requireSeller(order, user, "只有這筆訂單的賣家可以拒絕訂單");
        requireStatus(order, Order.STATUS_WAITING_SELLER, "只有「待賣家回覆」的訂單可以拒絕");
        return changeStatus(order, Order.STATUS_REJECTED);
    }

    // ===== US11 確認收書、取消訂單 =====

    // 確認收到（只有買家）：訂單 → 已完成，書 → 已售出。先改訂單：同時有人按取消時，搶到訂單的那一方才能動書
    @Transactional
    public Order confirmReceived(LoginUser user, String orderId) {
        Order order = findOrder(orderId);
        if (!isBuyer(order, user)) {
            throw new ForbiddenOperationException("只有這筆訂單的買家可以確認收到");
        }
        requireStatus(order, Order.STATUS_TO_DELIVER, "只有「待交付」的訂單可以確認收到");
        changeStatus(order, Order.STATUS_COMPLETED);
        updateReservedBooks(order, item -> Book.STATUS_SOLD);
        return order;
    }

    // 取消（買家或賣家，交付前）：訂單 → 已取消。
    // 待交付的訂單書已被保留，要還原成接受前的狀態（原本待審核就回待審核，不會跳過審核）
    @Transactional
    public Order cancel(LoginUser user, String orderId) {
        Order order = findOrder(orderId);
        if (!isBuyer(order, user) && !isSeller(order, user)) {
            throw new ForbiddenOperationException("只有這筆訂單的買家或賣家可以取消訂單");
        }
        boolean booksReserved = Order.STATUS_TO_DELIVER.equals(order.getStatus());
        if (!booksReserved && !Order.STATUS_WAITING_SELLER.equals(order.getStatus())) {
            throw new InvalidOrderException("只有「待賣家回覆」或「待交付」的訂單可以取消");
        }
        changeStatus(order, Order.STATUS_CANCELLED);
        if (booksReserved) {
            updateReservedBooks(order, item -> item.getBookStatusBefore() != null
                    ? item.getBookStatusBefore() : Book.STATUS_ON_SALE);
        }
        return order;
    }

    // ===== 共用 =====

    private Order findOrder(String orderId) {
        return orderRepository.findById(orderId)
                .orElseThrow(() -> new OrderNotFoundException("Order not found with id " + orderId));
    }

    private Book findBook(String bookId) {
        return bookRepository.findById(bookId)
                .orElseThrow(() -> new ResourceNotFoundException("Book not found with id " + bookId));
    }

    private static boolean isBuyer(Order order, LoginUser user) {
        return user.id().equals(order.getBuyerId());
    }

    private static boolean isSeller(Order order, LoginUser user) {
        return user.id().equals(order.getSellerId());
    }

    private static void requireSeller(Order order, LoginUser user, String message) {
        if (!isSeller(order, user)) {
            throw new ForbiddenOperationException(message);
        }
    }

    private static void requireStatus(Order order, String expected, String message) {
        if (!expected.equals(order.getStatus())) {
            throw new InvalidOrderException(message);
        }
    }

    // 把這筆訂單保留的書改成 newStatus 算出來的狀態；書已經被刪掉或不是「保留中」就不動
    private void updateReservedBooks(Order order, Function<OrderItem, String> newStatus) {
        for (OrderItem item : order.getItems()) {
            bookRepository.changeStatusIf(item.getBookId(), Book.STATUS_RESERVED, newStatus.apply(item));
        }
    }

    // 訂單狀態還和剛才讀到的一樣才改；已經被別人改掉就回 400
    private Order changeStatus(Order order, String next) {
        LocalDateTime now = LocalDateTime.now();
        if (orderRepository.changeStatusIf(order.getId(), order.getStatus(), next, now) == 0) {
            throw new InvalidOrderException(ORDER_CHANGED_MESSAGE);
        }
        order.setStatus(next);
        order.setUpdatedAt(now);
        return order;
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
