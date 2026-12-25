package in.agrichain;

import jakarta.validation.Valid;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.Locale;

@Service
@Validated
public class AccountService {
    private final Accounts accounts;
    private final PasswordEncoder encoder;
    AccountService(Accounts accounts, PasswordEncoder encoder) {
        this.accounts = accounts;
        this.encoder = encoder;
    }

    static String normalize(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    Account current(Principal principal) {
        return principal == null ? null : accounts.findByEmail(normalize(principal.getName())).orElseThrow();
    }

    public Account register(@Valid Forms.Signup form) {
        if (form.role() == Role.ADMIN) throw new IllegalArgumentException("Select a member role.");
        if (form.name().strip().length() < 2) throw new IllegalArgumentException("Enter a public name.");
        if (form.password().getBytes(StandardCharsets.UTF_8).length > 72)
            throw new IllegalArgumentException("The encoded password length must be at most 72 bytes.");
        String email = normalize(form.email());
        var user = new Account(email, form.name().strip(), form.address(), form.mobile(),
                encoder.encode(form.password()), form.role(), true);
        try {
            return accounts.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            throw new IllegalArgumentException("That email is already registered. Try signing in.");
        }
    }
}
