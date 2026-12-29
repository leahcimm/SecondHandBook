package ntou.cs.secondhandbook.service;

import ntou.cs.secondhandbook.exception.ForbiddenOperationException;
import ntou.cs.secondhandbook.exception.InvalidBookException;
import ntou.cs.secondhandbook.exception.ResourceNotFoundException;
import ntou.cs.secondhandbook.model.Book;
import ntou.cs.secondhandbook.model.BookForm;
import ntou.cs.secondhandbook.model.LoginUser;
import ntou.cs.secondhandbook.model.Order;
import ntou.cs.secondhandbook.model.OrderItem;
import ntou.cs.secondhandbook.model.User;
import ntou.cs.secondhandbook.repository.BookRepository;
import ntou.cs.secondhandbook.repository.OrderRepository;
import ntou.cs.secondhandbook.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class BookService {

    static final String IMAGE_URL_PREFIX = "/uploads/";

    // 可以修改的狀態（FR-BK-06）。保留中、已售出的書已經有成交的訂單，不能改
    private static final Set<String> EDITABLE_STATUSES = Set.of(
            Book.STATUS_PENDING, Book.STATUS_ON_SALE, Book.STATUS_REJECTED, Book.STATUS_DELISTED);

    // 下架、修改時自動拒絕訂單的原因，後面接書名
    static final String DELIST_REJECT_REASON_PREFIX = "賣家已下架：";
    static final String EDIT_REJECT_REASON_PREFIX = "賣家已修改書籍資料，請等重新審核後再下單：";

    // 讀到狀態之後、寫入之前，狀態被別人改掉時的訊息
    static final String BOOK_CHANGED_MESSAGE = "這本書的狀態剛剛被更新，請重新整理後再試一次";

    // 列表排序方式（GET /api/books?sort=...），沒給或給錯就用 price
    public static final String SORT_PRICE = "price";         // 價格由低到高（預設，方便比較同一本書）
    public static final String SORT_NEWEST = "newest";       // 最新刊登的在前
    public static final String SORT_CONDITION = "condition"; // 書況由新到舊，同等級再比價格

    // 熱門推薦（T29）：看最近幾天的訂單、最多推薦幾本
    static final int POPULAR_DAYS = 30;
    static final int POPULAR_LIMIT = 4;

    private static final Comparator<Book> NEWEST_FIRST =
            Comparator.comparing(Book::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder()));

    private static final Comparator<Book> CHEAPEST_FIRST =
            Comparator.comparingInt(Book::getPrice).thenComparing(NEWEST_FIRST);

    // 沒有書況等級的舊資料排最後
    private static final Comparator<Book> BEST_CONDITION_FIRST =
            Comparator.comparingInt((Book b) -> gradeRank(b.getConditionGrade())).thenComparing(CHEAPEST_FIRST);

    @Autowired
    private BookRepository repository;

    @Autowired
    private FileStorageService fileStorageService;

    @Autowired
    private OrderService orderService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private OrderRepository orderRepository;

    // US03：瀏覽書籍列表，可用書名關鍵字、科目、書況等級篩選（都可以不填），再依 sort 排序。
    // T06：只顯示「上架中」的書；待審核、已退回、保留中、已售出都不出現在列表。
    // US08：賣家被停用的書也不出現。書的狀態不變，恢復帳號後就會再出現
    public List<Book> findBooks(String keyword, String subject, String conditionGrade, String sort) {
        boolean hasKeyword = !isBlank(keyword);
        boolean hasSubject = !isBlank(subject);
        String status = Book.STATUS_ON_SALE;

        List<Book> books;
        if (hasKeyword && hasSubject) {
            books = repository.findByStatusAndTitleContainingIgnoreCaseAndSubject(status, keyword.trim(), subject);
        } else if (hasKeyword) {
            books = repository.findByStatusAndTitleContainingIgnoreCase(status, keyword.trim());
        } else if (hasSubject) {
            books = repository.findByStatusAndSubject(status, subject);
        } else {
            books = repository.findByStatus(status);
        }

        Set<String> disabledSellers = disabledSellerIds();
        return books.stream()
                .filter(b -> !isSellerIn(disabledSellers, b))
                .filter(b -> isBlank(conditionGrade) || conditionGrade.equals(b.getConditionGrade()))
                .sorted(comparatorFor(sort))
                .toList();
    }

    // 看一本書。待審核、已退回的書還沒公開（US07）、已下架的書不再公開（US10），只有賣家本人和管理員看得到，其他人當作找不到。
    // 賣家被停用時，「上架中」的書也一樣（US08）。保留中、已售出的書不受影響，買家還要看得到。
    // viewer 是 null 代表沒登入
    public Book getBookById(String id, LoginUser viewer) {
        Book book = findBook(id);
        if (!canSeeHidden(book, viewer) && (isHidden(book) || isOnSaleByDisabledSeller(book))) {
            throw new ResourceNotFoundException("Book not found with id " + id);
        }
        return book;
    }

    // US09：其他賣家正在賣的同一本書，便宜的在前。看不到這本書的人也查不到
    public List<Book> findSimilarBooks(String id, LoginUser viewer) {
        Book book = getBookById(id, viewer);
        Set<String> disabledSellers = disabledSellerIds();
        // 先讓資料庫用書名縮小範圍，再逐本比對書名、作者、版次
        return repository.findByStatusAndTitleContainingIgnoreCase(Book.STATUS_ON_SALE, book.getTitle().trim()).stream()
                .filter(other -> !other.getId().equals(book.getId()))
                .filter(other -> other.getSellerId() == null || !other.getSellerId().equals(book.getSellerId()))
                .filter(other -> !isSellerIn(disabledSellers, other))
                .filter(other -> isSameBook(book, other))
                .sorted(CHEAPEST_FIRST)
                .toList();
    }

    // 同一本書＝書名、作者、版次都相同，忽略前後空白和大小寫；沒填版次的只和同樣沒填的算同一本（2026-12-22 Michael 決定）
    static boolean isSameBook(Book a, Book b) {
        return BookKey.of(a).equals(BookKey.of(b));
    }

    // 判斷同一本書用的鍵，也用來分組計算熱門次數（T29）
    private record BookKey(String title, String author, String edition) {
        static BookKey of(Book book) {
            return new BookKey(normalize(book.getTitle()), normalize(book.getAuthor()), normalize(book.getEdition()));
        }
    }

    // 熱門推薦（T29）：最近 30 天被下單最多次的書，「已取消」的訂單不算，次數相同時便宜的在前。
    // 同一本書不管跟哪位賣家買都合併計算，只推薦目前「上架中」、賣家沒被停用的，多位賣家時取最便宜的那本。
    public List<Book> findPopularBooks() {
        List<Set<String>> orders = orderRepository
                .findOrderedBookIdsSince(LocalDateTime.now().minusDays(POPULAR_DAYS), Order.STATUS_CANCELLED).stream()
                .map(order -> order.getItems().stream()
                        .map(OrderItem::getBookId).filter(Objects::nonNull).collect(Collectors.toSet()))
                .toList();
        // 訂單沒有存作者，所以用書籍編號查出書再比對。被下單的書可能已售出，仍要算進次數
        Set<String> orderedIds = orders.stream().flatMap(Set::stream).collect(Collectors.toSet());
        if (orderedIds.isEmpty()) {
            return List.of();
        }
        Map<String, BookKey> keyById = repository.findAllById(orderedIds).stream()
                .collect(Collectors.toMap(Book::getId, BookKey::of));

        // 一筆訂單裡同一本書有兩份也只算一次
        Map<BookKey, Long> timesOrdered = orders.stream()
                .flatMap(ids -> ids.stream().map(keyById::get).filter(Objects::nonNull).distinct())
                .collect(Collectors.groupingBy(key -> key, Collectors.counting()));

        Set<String> disabledSellers = disabledSellerIds();
        Map<BookKey, Book> cheapest = new HashMap<>();
        repository.findByStatus(Book.STATUS_ON_SALE).stream()
                .filter(book -> !isSellerIn(disabledSellers, book))
                .filter(book -> timesOrdered.containsKey(BookKey.of(book)))
                .sorted(CHEAPEST_FIRST)
                .forEach(book -> cheapest.putIfAbsent(BookKey.of(book), book));

        return cheapest.values().stream()
                .sorted(Comparator.comparingLong((Book book) -> timesOrdered.get(BookKey.of(book))).reversed()
                        .thenComparing(CHEAPEST_FIRST))
                .limit(POPULAR_LIMIT)
                .toList();
    }

    private static String normalize(String s) {
        return s == null ? "" : s.trim().toLowerCase(Locale.ROOT);
    }

    // 我的刊登（T06）：賣家自己所有狀態的書，最新刊登的在前；已退回的書帶著退回原因（US07）
    public List<Book> findMyBooks(LoginUser seller) {
        return repository.findBySellerId(seller.id()).stream()
                .sorted(NEWEST_FIRST)
                .toList();
    }

    // ===== US07 審核書籍（只有管理員能呼叫，權限在 SecurityConfig 的 /api/admin/** 檢查） =====

    // 待審核清單，先刊登的先審
    public List<Book> findPendingBooks() {
        return repository.findByStatus(Book.STATUS_PENDING).stream()
                .sorted(NEWEST_FIRST.reversed())
                .toList();
    }

    // 核准：待審核 → 上架中，買家就能在列表找到
    public Book approve(String id) {
        Book book = findPendingBook(id, "只有「待審核」的書可以核准");
        return review(book, Book.STATUS_ON_SALE, null);
    }

    // 退回：待審核 → 已退回，一定要填原因（賣家在「我的刊登」看得到）；原因留白就擋下，狀態不變
    public Book reject(String id, String reason) {
        if (isBlank(reason)) {
            throw new InvalidBookException("請填寫退回原因");
        }
        Book book = findPendingBook(id, "只有「待審核」的書可以退回");
        return review(book, Book.STATUS_REJECTED, reason.trim());
    }

    // 條件更新，只寫審核結果：賣家可能正在修改同一本書（T13），整份存回去會蓋掉他改的內容
    private Book review(Book book, String next, String rejectReason) {
        LocalDateTime now = LocalDateTime.now();
        if (repository.reviewIf(book.getId(), Book.STATUS_PENDING, next, rejectReason, now) == 0) {
            throw new InvalidBookException(BOOK_CHANGED_MESSAGE);
        }
        book.setStatus(next);
        book.setRejectReason(rejectReason);
        book.setReviewedAt(now);
        return book;
    }

    private Book findPendingBook(String id, String wrongStatusMessage) {
        Book book = findBook(id);
        if (!Book.STATUS_PENDING.equals(book.getStatus())) {
            throw new InvalidBookException(wrongStatusMessage + "（這本書目前是「" + book.getStatus() + "」）");
        }
        return book;
    }

    private static boolean isHidden(Book book) {
        return Book.STATUS_PENDING.equals(book.getStatus()) || Book.STATUS_REJECTED.equals(book.getStatus())
                || Book.STATUS_DELISTED.equals(book.getStatus());
    }

    private boolean isOnSaleByDisabledSeller(Book book) {
        return Book.STATUS_ON_SALE.equals(book.getStatus()) && book.getSellerId() != null
                && userRepository.existsByIdAndDisabledTrue(book.getSellerId());
    }

    private Set<String> disabledSellerIds() {
        return userRepository.findByDisabledTrue().stream().map(User::getId).collect(Collectors.toSet());
    }

    // 很舊的書可能沒有賣家編號
    private static boolean isSellerIn(Set<String> sellerIds, Book book) {
        return book.getSellerId() != null && sellerIds.contains(book.getSellerId());
    }

    private static boolean canSeeHidden(Book book, LoginUser viewer) {
        return viewer != null && (viewer.admin() || viewer.id().equals(book.getSellerId()));
    }

    private Book findBook(String id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Book not found with id " + id));
    }

    // US02：刊登書籍。先檢查資料，全部通過才存照片與資料。賣家就是登入者（T05）
    public Book addBook(BookForm form, LoginUser seller) throws IOException {
        Book book = new Book();
        applyForm(book, form);
        if (!hasImage(form)) {
            throw new InvalidBookException("請上傳書籍照片");
        }
        checkImageType(form.getImage());

        book.setImageUrl(IMAGE_URL_PREFIX + fileStorageService.storeFile(form.getImage()));
        book.setSellerId(seller.id());
        book.setSellerName(seller.name());
        book.setSellerContact(seller.contact());
        book.setStatus(Book.STATUS_PENDING);
        book.setCreatedAt(LocalDateTime.now());

        return repository.save(book);
    }

    // ===== US10 下架、FR-BK-06 修改（T13，只有賣家本人） =====
    // 賣家可能在另一個分頁接受訂單，所以都用條件更新：書的狀態還和讀到的一樣才寫入，搶輸就回 400。
    // 一定先改書、再拒絕訂單：書不是「上架中」之後，這些訂單就不可能再被接受。
    // 下架參考楊孟芸 55144bc 的 delistBook。

    // 下架：上架中 → 已下架。含這本書的「待賣家回覆」訂單自動拒絕
    @Transactional
    public Book delistBook(String id, LoginUser user) {
        Book book = findOwnBook(id, user, "只有這本書的賣家可以下架");
        if (Book.STATUS_RESERVED.equals(book.getStatus())) {
            throw new InvalidBookException("這本書正在「保留中」，請先到「我的訂單」處理訂單，取消後才能下架");
        }
        if (!Book.STATUS_ON_SALE.equals(book.getStatus())) {
            throw new InvalidBookException("只有「上架中」的書可以下架（這本書目前是「" + book.getStatus() + "」）");
        }
        if (repository.changeStatusIf(id, Book.STATUS_ON_SALE, Book.STATUS_DELISTED) == 0) {
            throw new InvalidBookException(BOOK_CHANGED_MESSAGE);
        }
        book.setStatus(Book.STATUS_DELISTED);
        orderService.rejectWaitingOrdersForBook(id, DELIST_REJECT_REASON_PREFIX);
        return book;
    }

    // 修改：改完一律回到「待審核」，重新審核後才上架。原本「上架中」時，含這本書的待回覆訂單自動拒絕，避免價格對不上
    @Transactional
    public Book updateBook(String id, BookForm form, LoginUser user) throws IOException {
        Book book = findOwnBook(id, user, "只有這本書的賣家可以修改");
        String before = book.getStatus();
        if (!EDITABLE_STATUSES.contains(before)) {
            throw new InvalidBookException("「" + before + "」的書不能修改");
        }
        applyForm(book, form);
        String newImage = null;
        if (hasImage(form)) {
            checkImageType(form.getImage());
            newImage = fileStorageService.storeFile(form.getImage());
            book.setImageUrl(IMAGE_URL_PREFIX + newImage);
        }
        book.setStatus(Book.STATUS_PENDING);
        book.setRejectReason(null);
        book.setReviewedAt(null);

        try {
            Book updated = repository.updateContentIf(book, before);
            if (updated == null) {
                throw new InvalidBookException(BOOK_CHANGED_MESSAGE);
            }
            if (Book.STATUS_ON_SALE.equals(before)) {
                orderService.rejectWaitingOrdersForBook(id, EDIT_REJECT_REASON_PREFIX);
            }
            return updated;
        } catch (InvalidBookException e) {
            if (newImage != null) {
                fileStorageService.deleteFile(newImage); // 書沒改成，剛存的照片用不到
            }
            throw e;
        }
    }

    private Book findOwnBook(String id, LoginUser user, String forbiddenMessage) {
        Book book = findBook(id);
        if (!user.id().equals(book.getSellerId())) {
            throw new ForbiddenOperationException(forbiddenMessage);
        }
        return book;
    }

    // 刊登和修改共用：檢查表單文字欄位，全部通過才寫進 book
    private void applyForm(Book book, BookForm form) {
        if (isBlank(form.getTitle())) {
            throw new InvalidBookException("請填寫書名");
        }
        if (isBlank(form.getAuthor())) {
            throw new InvalidBookException("請填寫作者");
        }
        if (isBlank(form.getSubject())) {
            throw new InvalidBookException("請選擇科目");
        }
        if (isBlank(form.getConditionGrade()) || !Book.CONDITION_GRADES.contains(form.getConditionGrade())) {
            throw new InvalidBookException("請選擇書況");
        }
        int price = parsePrice(form.getPrice());
        // 校內面交一律可以；勾選可寄送時才需要運費
        Integer shippingFee = form.isShippable() ? parseShippingFee(form.getShippingFee()) : null;

        book.setTitle(form.getTitle().trim());
        book.setAuthor(form.getAuthor().trim());
        book.setEdition(trimToNull(form.getEdition()));
        book.setSubject(form.getSubject().trim());
        book.setConditionGrade(form.getConditionGrade());
        book.setCondition(trimToNull(form.getCondition()));
        book.setPrice(price);
        book.setShippable(form.isShippable());
        book.setShippingFee(shippingFee);
    }

    private static boolean hasImage(BookForm form) {
        return form.getImage() != null && !form.getImage().isEmpty();
    }

    private static void checkImageType(MultipartFile image) {
        String type = image.getContentType();
        if (type == null || !FileStorageService.IMAGE_EXTENSIONS.containsKey(type)) {
            throw new InvalidBookException("照片格式只接受 JPG、PNG、WEBP");
        }
    }

    // 售價必須是正整數（例如 250），-50、0、abc、12.5 都不行
    private int parsePrice(String price) {
        if (isBlank(price)) {
            throw new InvalidBookException("請填寫售價");
        }
        try {
            int value = Integer.parseInt(price.trim());
            if (value <= 0) {
                throw new InvalidBookException("售價必須為正整數");
            }
            return value;
        } catch (NumberFormatException e) {
            throw new InvalidBookException("售價必須為正整數");
        }
    }

    // 運費必須是 0 以上的整數（0 代表賣家吸收運費），-1、abc、12.5 都不行
    private int parseShippingFee(String shippingFee) {
        if (isBlank(shippingFee)) {
            throw new InvalidBookException("勾選寄送時請填寫運費");
        }
        try {
            int value = Integer.parseInt(shippingFee.trim());
            if (value < 0) {
                throw new InvalidBookException("運費必須為 0 以上的整數");
            }
            return value;
        } catch (NumberFormatException e) {
            throw new InvalidBookException("運費必須為 0 以上的整數");
        }
    }

    private static Comparator<Book> comparatorFor(String sort) {
        if (SORT_NEWEST.equals(sort)) {
            return NEWEST_FIRST;
        }
        if (SORT_CONDITION.equals(sort)) {
            return BEST_CONDITION_FIRST;
        }
        return CHEAPEST_FIRST;
    }

    private static int gradeRank(String grade) {
        // List.of 做的清單不能用 null 查詢，要先擋掉
        int index = grade == null ? -1 : Book.CONDITION_GRADES.indexOf(grade);
        return index >= 0 ? index : Book.CONDITION_GRADES.size();
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private static String trimToNull(String s) {
        return isBlank(s) ? null : s.trim();
    }
}
