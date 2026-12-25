package in.agrichain;

import org.springframework.context.annotation.*;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
class SecurityConfig {
    @Bean
    PasswordEncoder passwords() { return new BCryptPasswordEncoder(11); }

    @Bean
    UserDetailsService identities(Accounts accounts) {
        return email -> {
            Account a = accounts.findByEmail(AccountService.normalize(email))
                    .orElseThrow(() -> new UsernameNotFoundException("Unknown account"));
            return User.withUsername(a.email).password(a.passwordHash)
                    .disabled(!a.enabled).roles(a.role.name()).build();
        };
    }

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http.authorizeHttpRequests(auth -> auth
                .requestMatchers("/", "/login", "/register", "/scan", "/error", "/assets/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/trace", "/trace/**").permitAll()
                .requestMatchers("/batches/new", "/batches").hasRole("FARMER")
                .requestMatchers("/batches/*/events").hasAnyRole("FARMER", "DISTRIBUTOR", "RETAILER")
                .anyRequest().authenticated())
            .formLogin(form -> form.loginPage("/login").usernameParameter("email")
                .defaultSuccessUrl("/dashboard", true).failureUrl("/login?error").permitAll())
            .logout(logout -> logout.logoutSuccessUrl("/"))
            .headers(headers -> headers.contentSecurityPolicy(csp -> csp.policyDirectives(
                "default-src 'self'; object-src 'none'; frame-ancestors 'none'; base-uri 'self'; form-action 'self'")));
        return http.build();
    }
}
