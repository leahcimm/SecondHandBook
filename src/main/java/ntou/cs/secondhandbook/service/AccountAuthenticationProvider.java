package ntou.cs.secondhandbook.service;

import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

// 登入時檢查帳號有沒有被停用（US08）。
// 不用 UserDetails.isEnabled()：Spring Security 在比對密碼之前就檢查它，隨便打密碼也看得出帳號被停用。
// 這裡放在比對密碼之後，只有密碼正確的人看得到停用原因。
@Component
public class AccountAuthenticationProvider extends DaoAuthenticationProvider {

    public AccountAuthenticationProvider(AccountDetailsService accountDetailsService, PasswordEncoder passwordEncoder) {
        super(passwordEncoder);
        setUserDetailsService(accountDetailsService);
        setPostAuthenticationChecks(user -> {
            if (user instanceof AccountDetails details && details.getDisabledReason() != null) {
                throw new DisabledException("帳號已停用，原因：" + details.getDisabledReason());
            }
        });
    }
}
