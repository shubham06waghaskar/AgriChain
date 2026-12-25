package in.agrichain;

import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import java.security.Principal;

@Controller
class AccountController {
    private final AccountService accounts;
    AccountController(AccountService accounts) { this.accounts = accounts; }

    @GetMapping("/login")
    String signIn(Principal principal) {
        return principal == null ? "login" : "redirect:/dashboard";
    }

    @GetMapping("/register")
    String registration(Principal principal, Model model) {
        model.addAttribute("signup", new Forms.Signup("", "", "", "", Role.FARMER, ""));
        return principal == null ? "register" : "redirect:/dashboard";
    }

    @PostMapping("/register")
    String register(@Valid @ModelAttribute("signup") Forms.Signup signup, BindingResult errors, Model model) {
        if (errors.hasErrors()) return "register";
        try {
            accounts.register(signup);
            return "redirect:/login?created";
        } catch (IllegalArgumentException ex) {
            model.addAttribute("warning", ex.getMessage());
            return "register";
        }
    }
}
