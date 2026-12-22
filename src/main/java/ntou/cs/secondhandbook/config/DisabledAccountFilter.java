package ntou.cs.secondhandbook.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import ntou.cs.secondhandbook.repository.UserRepository;
import ntou.cs.secondhandbook.service.AccountDetails;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

// US08：登入者資料存在 Session，停用後 Session 還在，所以每次呼叫 API 都向資料庫確認一次。
// 被停用就登出，這次請求當成沒登入：要登入的 API 回 401，公開的書籍列表照常。
// 只在 SecurityConfig 裡建立，不加 @Component，不然 Spring Boot 會在 Spring Security 外面再註冊一次。
class DisabledAccountFilter extends OncePerRequestFilter {

    // 告訴 SecurityConfig 這次的 401 是因為停用，不是沒登入
    static final String DISABLED_ATTRIBUTE = DisabledAccountFilter.class.getName() + ".disabled";

    // 比對解碼後的路徑，不能直接看網址字串，不然 /%61pi/... 可以繞過
    private static final RequestMatcher API = new AntPathRequestMatcher("/api/**");

    private final UserRepository userRepository;

    DisabledAccountFilter(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !API.matches(request); // 頁面和照片不看登入者，不用多查一次資料庫
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AccountDetails details
                && userRepository.existsByIdAndDisabledTrue(details.getLoginUser().id())) {
            HttpSession session = request.getSession(false);
            if (session != null) {
                session.invalidate();
            }
            SecurityContextHolder.clearContext();
            request.setAttribute(DISABLED_ATTRIBUTE, true);
        }
        chain.doFilter(request, response);
    }
}
